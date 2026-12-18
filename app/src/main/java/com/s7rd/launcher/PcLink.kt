package com.s7rd.launcher

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Pairing details parsed from the PC's QR code: s7rd://pair?v=1&h=ips&p=port&c=code&n=name&id=pcId */
data class PairOffer(val ips: List<String>, val port: Int, val code: String?, val name: String, val pcId: String?)

data class ScreenShare(val control: Boolean, val path: String, val w: Int, val h: Int)

data class FoundPc(val name: String, val id: String, val port: Int, val ips: List<String>)

data class PcState(
    val accent: String? = null, val wallpaper: String? = null, val liveMode: String = "off", val liveScene: String? = null,
    val paused: Boolean = false, val pcBattery: Int? = null,
)

enum class LinkStatus { Unpaired, Connecting, Connected, Offline }

/**
 * Phone side of S7R-d Link (spec: /mnt/project-files/s7rd-link/PROTOCOL.md, owned by the PC app).
 * Local Wi-Fi only. The PC app is the server on TCP 47823 / UDP 47824.
 */
@SuppressLint("StaticFieldLeak")
object PcLink {
    const val PORT = 47823
    const val DISCOVERY_PORT = 47824

    private lateinit var app: Context
    private val prefs by lazy { app.getSharedPreferences("pclink", Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS).build()
    private val main = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow(LinkStatus.Unpaired)
    val status: StateFlow<LinkStatus> = _status.asStateFlow()
    private val _pcName = MutableStateFlow<String?>(null)
    val pcName: StateFlow<String?> = _pcName.asStateFlow()
    private val _state = MutableStateFlow(PcState())
    val state: StateFlow<PcState> = _state.asStateFlow()
    /** True while the PC is ringing this phone ("find my phone"). */
    private val _ringing = MutableStateFlow(false)
    val ringing: StateFlow<Boolean> = _ringing.asStateFlow()
    /** Last clipboard text received from the PC. */
    /** PC screen shared to this phone (null = not sharing). */
    private val _screen = MutableStateFlow<ScreenShare?>(null)
    val screen: StateFlow<ScreenShare?> = _screen.asStateFlow()
    fun screenClosed() { _screen.value = null; send(JSONObject().put("t", "screenStop")) }
    fun pcInput(kind: String, vararg f: Pair<String, Any>) = send(JSONObject().put("t", "pcInput").put("kind", kind).apply { f.forEach { (k, v) -> put(k, v) } })

    /** Opens the MJPEG stream; calls [onFrame] with each decoded JPEG until cancelled or the PC stops. */
    fun streamScreen(path: String, fps: Int, width: Int, onFrame: (android.graphics.Bitmap) -> Unit): Boolean {
        val tok = token ?: return false
        val ip = lastIp ?: return false
        val url = HttpUrl.Builder().scheme("http").host(ip).port(port).encodedPath(path)
            .addQueryParameter("id", deviceId).addQueryParameter("token", tok)
            .addQueryParameter("fps", fps.toString()).addQueryParameter("w", width.toString()).addQueryParameter("q", "65").build()
        val call = http.newBuilder().readTimeout(15, TimeUnit.SECONDS).build().newCall(Request.Builder().url(url).build())
        streamCall = call
        return runCatching {
            call.execute().use { r ->
                if (!r.isSuccessful) return false
                val src = r.body!!.source()
                var len = -1
                while (!call.isCanceled()) {
                    val line = src.readUtf8Line() ?: break
                    if (line.startsWith("Content-Length", ignoreCase = true)) len = line.substringAfter(':').trim().toIntOrNull() ?: -1
                    else if (line.isEmpty() && len > 0) {
                        val bytes = src.readByteArray(len.toLong()); len = -1
                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let(onFrame)
                    }
                }
            }
            true
        }.getOrDefault(false)
    }
    private var streamCall: Call? = null
    fun stopStream() { streamCall?.cancel(); streamCall = null }

    private val _lastClip = MutableStateFlow<String?>(null)
    val lastClip: StateFlow<String?> = _lastClip.asStateFlow()
    /** Follow the PC's accent colour (theme sync). */
    var onAccentFromPc: ((String) -> Unit)? = null

    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var attempt = 0
    private var ringPlayer: MediaPlayer? = null
    private var lastBattery: Pair<Int, Boolean>? = null

    val deviceId: String by lazy {
        prefs.getString("deviceId", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("deviceId", it).apply() }
    }
    private val deviceName get() = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    private val token get() = prefs.getString("token", null)
    private val lastIp get() = prefs.getString("lastIp", null)
    private val pcId get() = prefs.getString("pcId", null)
    private val port get() = prefs.getInt("port", PORT)
    val isPaired get() = token != null

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        _pcName.value = prefs.getString("pcName", null)
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val b = DeviceCare.battery(c)
                if (lastBattery != b.percent to b.charging) {
                    lastBattery = b.percent to b.charging
                    send(JSONObject().put("t", "battery").put("level", b.percent).put("charging", b.charging))
                }
            }
        }, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (isPaired) connect()
    }

    // ------------------------------------------------------------------ Pairing

    fun parseQr(raw: String): PairOffer? = runCatching {
        val u = Uri.parse(raw.trim())
        if (u.scheme != "s7rd" || u.host != "pair") return null
        PairOffer(
            ips = u.getQueryParameter("h").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
            port = u.getQueryParameter("p")?.toIntOrNull() ?: PORT,
            code = u.getQueryParameter("c"),
            name = u.getQueryParameter("n") ?: "PC",
            pcId = u.getQueryParameter("id"),
        )
    }.getOrNull()

    /** Tries each IP of the PC in turn. Returns null on success, or an error message. */
    suspend fun pair(ips: List<String>, port: Int, code: String): String? {
        var lastErr = "Couldn't reach the PC. Check both are on the same Wi-Fi."
        for (ip in ips) {
            val r = pairOnce(ip, port, code)
            if (r == null) return null
            lastErr = r
            if (r.startsWith("Wrong code") || r.startsWith("Too many")) return r
        }
        return lastErr
    }

    private suspend fun pairOnce(ip: String, port: Int, code: String): String? = withTimeoutOrNull(8000) {
        suspendCancellableCoroutine { cont ->
            val req = Request.Builder().url("ws://$ip:$port/pair").build()
            val ws = http.newWebSocket(req, object : WebSocketListener() {
                var done = false
                fun finish(v: String?) { if (!done) { done = true; cont.resume(v) } }
                override fun onOpen(ws: WebSocket, response: Response) {
                    ws.send(JSONObject().put("t", "pair").put("code", code).put("deviceId", deviceId)
                        .put("device", deviceName).put("app", "s7rd-launcher").put("v", 1).toString())
                }
                override fun onMessage(ws: WebSocket, text: String) {
                    val j = runCatching { JSONObject(text) }.getOrNull() ?: return
                    when (j.optString("t")) {
                        "paired" -> {
                            prefs.edit().putString("token", j.getString("token")).putString("pcId", j.optString("pcId"))
                                .putString("pcName", j.optString("pcName", "PC")).putString("lastIp", ip).putInt("port", port).apply()
                            _pcName.value = j.optString("pcName", "PC")
                            ws.close(1000, null); finish(null); connect()
                        }
                        "error" -> { ws.close(1000, null); finish(if (j.optString("error") == "bad_code") "Wrong code. Check the 6 digits on your PC." else "Too many tries or pairing locked. Wait a minute and try again.") }
                    }
                }
                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) = finish("Couldn't reach $ip:$port")
            })
            cont.invokeOnCancellation { ws.cancel() }
        }
    } ?: "The PC didn't answer in time."

    /** Broadcasts S7RD? on the Wi-Fi and collects PCs that reply within [ms]. */
    suspend fun discover(ms: Int = 2500): List<FoundPc> = withContext(Dispatchers.IO) {
        val wifi = app.getSystemService(WifiManager::class.java)
        val lock = wifi?.createMulticastLock("s7rd")?.apply { setReferenceCounted(false); acquire() }
        val found = linkedMapOf<String, FoundPc>()
        runCatching {
            DatagramSocket().use { sock ->
                sock.broadcast = true
                sock.soTimeout = 400
                val msg = "S7RD?".toByteArray()
                val targets = listOf("255.255.255.255") + subnetBroadcast()
                val end = System.currentTimeMillis() + ms
                var lastSend = 0L
                while (System.currentTimeMillis() < end) {
                    if (System.currentTimeMillis() - lastSend > 800) {
                        targets.distinct().forEach { t -> runCatching { sock.send(DatagramPacket(msg, msg.size, InetAddress.getByName(t), DISCOVERY_PORT)) } }
                        lastSend = System.currentTimeMillis()
                    }
                    val buf = ByteArray(2048); val pkt = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(pkt)
                        val j = JSONObject(String(pkt.data, 0, pkt.length))
                        if (j.optString("app") == "s7rd") {
                            val ips = j.optJSONArray("ips")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                            val sender = pkt.address.hostAddress ?: ""
                            val id = j.optString("id")
                            found[id] = FoundPc(j.optString("name", "PC"), id, j.optInt("port", PORT), (listOf(sender) + ips).distinct())
                        }
                    } catch (_: java.net.SocketTimeoutException) {} catch (_: Exception) {}
                }
            }
        }
        lock?.release()
        found.values.toList()
    }

    @Suppress("DEPRECATION")
    private fun subnetBroadcast(): List<String> = runCatching {
        val d = app.getSystemService(WifiManager::class.java).dhcpInfo ?: return emptyList()
        if (d.ipAddress == 0) return emptyList()
        val b = (d.ipAddress and d.netmask) or d.netmask.inv()
        listOf((0..3).joinToString(".") { ((b shr (it * 8)) and 0xFF).toString() })
    }.getOrDefault(emptyList())

    fun unpair() {
        socket?.close(1000, "unpaired"); socket = null
        reconnectJob?.cancel()
        prefs.edit().remove("token").remove("pcId").remove("pcName").remove("lastIp").apply()
        _pcName.value = null; _status.value = LinkStatus.Unpaired; _state.value = PcState()
    }

    // ------------------------------------------------------------------ Session

    fun connect() {
        val tok = token ?: return
        val ip = lastIp ?: return
        socket?.cancel()
        _status.value = LinkStatus.Connecting
        val req = Request.Builder().url("ws://$ip:$port/link?id=$deviceId&token=$tok").build()
        socket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                attempt = 0
                _status.value = LinkStatus.Connected
                val b = DeviceCare.battery(app)
                ws.send(JSONObject().put("t", "hello").put("device", deviceName).put("battery", b.percent).put("charging", b.charging).toString())
                Hub.onConnected(app)
            }
            override fun onMessage(ws: WebSocket, text: String) = handle(ws, text)
            override fun onClosed(ws: WebSocket, code: Int, reason: String) { if (ws == socket) scheduleReconnect() }
            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (response?.code == 401) { main.post { toast("PC forgot this phone. Pair again.") }; unpair(); return }
                if (ws == socket) scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!isPaired) return
        _status.value = LinkStatus.Offline
        reconnectJob?.cancel()
        val delays = longArrayOf(2_000, 5_000, 15_000, 30_000)
        val wait = delays[attempt.coerceAtMost(delays.size - 1)]
        attempt++
        reconnectJob = scope.launch {
            delay(wait)
            // If the PC's IP changed, find it again by id.
            if (attempt >= 2) discover(1500).firstOrNull { it.id == pcId }?.let { pc ->
                prefs.edit().putString("lastIp", pc.ips.first()).putInt("port", pc.port).apply()
            }
            connect()
        }
    }

    /** Called when the launcher comes to the front: reconnect right away instead of waiting. */
    fun nudge() { if (isPaired && _status.value == LinkStatus.Offline) { attempt = 0; connect() } }

    private fun handle(ws: WebSocket, text: String) {
        val j = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (j.optString("t")) {
            "ping" -> ws.send("""{"t":"pong"}""")
            "state" -> {
                _state.value = PcState(
                    accent = j.optString("accent").ifEmpty { null }, wallpaper = j.optString("wallpaper").ifEmpty { null },
                    liveMode = j.optString("liveMode", "off"), liveScene = j.optString("liveScene").ifEmpty { null }, paused = j.optBoolean("paused"),
                    pcBattery = if (j.has("pcBattery")) j.optInt("pcBattery") else null,
                )
                j.optString("pcName").takeIf { it.isNotEmpty() }?.let { _pcName.value = it; prefs.edit().putString("pcName", it).apply() }
                _state.value.accent?.let { a -> main.post { onAccentFromPc?.invoke(a) } }
                // Mirror the PC's animated scene on the phone's S7R-d live wallpaper (only if that wallpaper is in use).
                val sc = _state.value.liveScene?.let { id -> runCatching { Scene.valueOf(id) }.getOrNull() }
                if (_state.value.liveMode == "scene" && sc != null && Scenes.active(app) && Scenes.current(app) != sc) Scenes.set(app, sc)
            }
            "ring" -> main.post { startRing(j.optString("tone")) }
            "clipboard" -> main.post {
                val t = j.optString("text")
                app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("From PC", t))
                _lastClip.value = t
                if (!j.optBoolean("auto")) toast("Copied from PC")
            }
            "toast" -> main.post { toast(listOf(j.optString("title"), j.optString("text")).filter { it.isNotBlank() }.joinToString(": ")) }
            "screen" -> {
                _screen.value = if (j.optBoolean("on")) ScreenShare(j.optBoolean("control"), j.optString("path", "/screen.mjpg"), j.optInt("w", 1920), j.optInt("h", 1080)) else null
            }
            else -> Hub.handle(app, j, text)
        }
    }

    fun io(block: suspend () -> Unit) { scope.launch { runCatching { block() } } }
    fun notifyUser(msg: String) = main.post { toast(msg) }

    /** POST /upload with dest=photos|files. Streams the file so large files don't need RAM. */
    fun uploadTo(uri: Uri, dest: String, name: String): Boolean {
        val tok = token ?: return false
        val ip = lastIp ?: return false
        return runCatching {
            val type = app.contentResolver.getType(uri) ?: "application/octet-stream"
            val body = object : RequestBody() {
                override fun contentType() = type.toMediaType()
                override fun writeTo(sink: okio.BufferedSink) { app.contentResolver.openInputStream(uri)!!.use { sink.outputStream().let { o -> it.copyTo(o) } } }
            }
            val url = HttpUrl.Builder().scheme("http").host(ip).port(port).addPathSegment("upload")
                .addQueryParameter("id", deviceId).addQueryParameter("token", tok)
                .addQueryParameter("dest", dest).addQueryParameter("name", name).build()
            http.newBuilder().writeTimeout(10, TimeUnit.MINUTES).build().newCall(Request.Builder().url(url).post(body).build()).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /** GET a PC-relative url (e.g. /file/abc) with our credentials and hand the stream to [save]. */
    fun download(url: String, save: (java.io.InputStream) -> Unit): Boolean {
        val tok = token ?: return false
        val ip = lastIp ?: return false
        return runCatching {
            val base = if (url.startsWith("http")) url.toHttpUrl() else "http://$ip:$port${if (url.startsWith("/")) url else "/$url"}".toHttpUrl()
            if (base.host != ip) return false  // only ever download from the paired PC
            val full = base.newBuilder().addQueryParameter("id", deviceId).addQueryParameter("token", tok).build()
            http.newBuilder().readTimeout(10, TimeUnit.MINUTES).build().newCall(Request.Builder().url(full).build()).execute().use { r ->
                if (!r.isSuccessful) return false
                save(r.body!!.byteStream()); true
            }
        }.getOrDefault(false)
    }

    fun isConnected() = _status.value == LinkStatus.Connected
    fun send(j: JSONObject): Boolean = socket?.takeIf { _status.value == LinkStatus.Connected }?.send(j.toString()) == true

    fun cmd(name: String, vararg extra: Pair<String, Any>) =
        send(JSONObject().put("t", "cmd").put("cmd", name).apply { extra.forEach { (k, v) -> put(k, v) } })

    fun sendClipboard(): Boolean {
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString() ?: return false
        return send(JSONObject().put("t", "clipboard").put("text", text))
    }

    fun ringPc() = send(JSONObject().put("t", "ring"))

    /** Shows an S7R-d animated scene on the PC too. */
    fun showSceneOnPc(s: Scene) = send(JSONObject().put("t", "cmd").put("cmd", "live").put("name", "live").put("mode", "scene").put("scene", s.name))

    /** Uploads a photo to the PC and sets it as the PC wallpaper. */
    suspend fun uploadWallpaper(uri: Uri, apply: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val tok = token ?: return@withContext false
        val ip = lastIp ?: return@withContext false
        runCatching {
            val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val type = app.contentResolver.getType(uri) ?: "image/jpeg"
            val ext = if ("png" in type) "png" else "jpg"
            val name = "Phone-${System.currentTimeMillis()}.$ext"
            val req = Request.Builder()
                .url("http://$ip:$port/upload?name=$name&apply=${if (apply) 1 else 0}&id=$deviceId&token=$tok")
                .post(bytes.toRequestBody(type.toMediaType())).build()
            http.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /** The PC's wallpapers (for "use the PC's wallpaper on my phone"). */
    suspend fun pcWallpapers(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val tok = token ?: return@withContext emptyList()
        val ip = lastIp ?: return@withContext emptyList()
        runCatching {
            http.newCall(Request.Builder().url("http://$ip:$port/walls?id=$deviceId&token=$tok").build()).execute().use { r ->
                val a = JSONArray(r.body!!.string())
                (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("name") to o.optString("url") } }
            }
        }.getOrDefault(emptyList())
    }

    /** Downloads one of the PC's wallpapers and sets it on the phone. */
    suspend fun applyPcWallpaper(url: String, which: Int): Boolean = withContext(Dispatchers.IO) {
        val tok = token ?: return@withContext false
        val ip = lastIp ?: return@withContext false
        runCatching {
            http.newCall(Request.Builder().url("http://$ip:$port$url?id=$deviceId&token=$tok").build()).execute().use { r ->
                r.body!!.byteStream().use { android.app.WallpaperManager.getInstance(app).setStream(it, null, true, which) }
            }
            true
        }.getOrDefault(false)
    }

    // ------------------------------------------------------------------ Find my phone

    private fun toneRes(name: String) = when (name.lowercase().removePrefix("s7rd-")) {
        "aurora" -> R.raw.pc_aurora; "built-different" -> R.raw.pc_built_different; "chime" -> R.raw.pc_chime
        "grid-runner" -> R.raw.pc_grid_runner; "midnight-notify" -> R.raw.pc_midnight_notify; "neon-pulse" -> R.raw.pc_neon_pulse
        else -> R.raw.pc_bolt_strike
    }

    fun startRing(tone: String = "") {
        stopRing()
        _ringing.value = true
        ringPlayer = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            app.resources.openRawResourceFd(toneRes(tone)).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            isLooping = true
            prepare(); start()
        }
        // Bring the launcher forward so the "Found it" button is on screen.
        runCatching { app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun stopRing() { ringPlayer?.release(); ringPlayer = null; _ringing.value = false }

    private fun toast(msg: String) = Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
}
