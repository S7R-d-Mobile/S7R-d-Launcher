package com.s7rd.launcher

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.telephony.TelephonyManager
import android.util.Base64
import android.util.Size
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Phone hub (PC link protocol v2), launcher side.
 *
 * The launcher itself only does the low-risk parts: status, photos, files, dial (opens the dialer) and DND.
 * Notifications, SMS and calls live in the optional "S7R-d Link" companion app (package com.s7rd.link), which
 * holds those permissions. The two apps talk through explicit broadcasts protected by a signature permission,
 * so only apps signed with the S7R-d key can send or receive them. The launcher forwards between PC and companion.
 */
object Hub {
    const val COMPANION = "com.s7rd.link"
    const val PERM = "com.s7rd.permission.HUB"
    private val companionCmds = setOf("getNotifs", "getThreads", "getMessages", "getCallLog", "notifDismiss", "notifReply",
        "sendSms", "callAction", "mediaCmd", "getMedia")

    /** True when S7R-d Link (full) is installed and the user allowed it to make calls (needed for SIM choice and USSD). */
    fun companionCanPhone(ctx: Context) = companionInstalled(ctx) &&
        ctx.packageManager.checkPermission(Manifest.permission.CALL_PHONE, COMPANION) == PackageManager.PERMISSION_GRANTED

    /** Events from S7R-d Link, also used by the launcher's own Phone and Messages screens. */
    val events = kotlinx.coroutines.flow.MutableSharedFlow<JSONObject>(extraBufferCapacity = 64)
    /** Ask S7R-d Link for data (same commands the PC uses). Returns false if Link isn't installed. */
    fun request(ctx: Context, j: JSONObject): Boolean { if (!companionInstalled(ctx)) return false; toCompanion(ctx, j.toString()); return true }
    fun companionHasSms(ctx: Context) = companionInstalled(ctx) &&
        ctx.packageManager.checkPermission(Manifest.permission.READ_SMS, COMPANION) == PackageManager.PERMISSION_GRANTED
    fun companionHasCalls(ctx: Context) = companionInstalled(ctx) &&
        ctx.packageManager.checkPermission(Manifest.permission.READ_CALL_LOG, COMPANION) == PackageManager.PERMISSION_GRANTED

    fun companionInstalled(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(COMPANION, 0); true }.getOrDefault(false)

    fun photosAllowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx,
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    fun photoPermission() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    fun dndAllowed(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    /** Called by PcLink for every PC message it doesn't handle itself. Returns true if handled. */
    fun handle(ctx: Context, j: JSONObject, raw: String): Boolean {
        val t = j.optString("t")
        when (t) {
            "getStatus" -> PcLink.send(status(ctx))
            "getPhotos" -> PcLink.io { PcLink.send(photos(ctx, j.optInt("limit", 60).coerceIn(1, 200))) }
            "sendPhoto" -> PcLink.io { sendPhoto(ctx, j.optLong("id")) }
            "file" -> PcLink.io { download(ctx, j.optString("name"), j.optString("url")) }
            "getSims" -> { PcLink.send(Sims.basic(ctx)); if (companionCanPhone(ctx)) toCompanion(ctx, raw) }
            "ussd" -> if (companionCanPhone(ctx)) toCompanion(ctx, raw) else PcLink.send(Sims.ussdOnPhone(ctx, j.optString("code")))
            "openSettings" -> Sims.openSettings(ctx, j.optString("which"))
            "dial" -> {
                if (companionInstalled(ctx)) toCompanion(ctx, raw)
                else runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(j.optString("number")))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            "dnd" -> setDnd(ctx, j.optBoolean("on"))
            in companionCmds -> if (companionInstalled(ctx)) toCompanion(ctx, raw)
            else -> return false
        }
        return true
    }

    /** Right after connecting: send our status and ask the companion for its current state. */
    fun onConnected(ctx: Context) {
        PcLink.send(status(ctx))
        if (companionInstalled(ctx)) toCompanion(ctx, """{"t":"getMedia"}""")
        PcLink.io { Sims.watch(ctx, { PcLink.isConnected() }) { if (companionCanPhone(ctx)) toCompanion(ctx, """{"t":"getSims"}""") } }
    }

    private fun toCompanion(ctx: Context, json: String) {
        ctx.sendBroadcast(Intent("com.s7rd.HUB_CMD").setClassName(COMPANION, "$COMPANION.CmdReceiver").putExtra("json", json), PERM)
    }

    fun status(ctx: Context): JSONObject {
        val b = DeviceCare.battery(ctx)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val net = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            else -> "Online"
        }
        val signal = if (Build.VERSION.SDK_INT >= 28) runCatching { ctx.getSystemService(TelephonyManager::class.java).signalStrength?.level }.getOrNull() ?: 0 else 0
        val nm = ctx.getSystemService(NotificationManager::class.java)
        return JSONObject().put("t", "status").put("battery", b.percent).put("charging", b.charging).put("network", net)
            .put("signal", signal).put("dnd", nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL)
            .put("model", Build.MODEL)
    }

    private fun setDnd(ctx: Context, on: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) {
            PcLink.send(JSONObject().put("t", "toast").put("title", "S7R-d").put("text", "Allow Do Not Disturb access in S7R-d › Link to PC on the phone"))
            return
        }
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        PcLink.send(status(ctx))
    }

    private fun photos(ctx: Context, limit: Int): JSONObject {
        val items = JSONArray()
        if (photosAllowed(ctx)) runCatching {
            ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED),
                null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
                while (c.moveToNext() && items.length() < limit) {
                    val id = c.getLong(0)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val time = c.getLong(2).takeIf { it > 0 } ?: (c.getLong(3) * 1000)
                    items.put(JSONObject().put("id", id).put("name", c.getString(1) ?: "photo_$id.jpg").put("time", time).put("thumb", thumb(ctx, uri, id) ?: ""))
                }
            }
        }
        return JSONObject().put("t", "photos").put("items", items)
    }

    private fun thumb(ctx: Context, uri: Uri, id: Long): String? = runCatching {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.loadThumbnail(uri, Size(240, 240), null)
        else @Suppress("DEPRECATION") MediaStore.Images.Thumbnails.getThumbnail(ctx.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
        val out = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    private fun sendPhoto(ctx: Context, id: Long) {
        if (!photosAllowed(ctx)) return
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "photo_$id.jpg"
        PcLink.uploadTo(uri, "photos", name)
    }

    /** Sends any file the user picked on the phone to the PC's Downloads\S7R-d Phone folder. */
    suspend fun sendFile(ctx: Context, uri: Uri): Boolean {
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "file-${System.currentTimeMillis()}"
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PcLink.uploadTo(uri, "files", name) }
    }

    private fun download(ctx: Context, rawName: String, url: String) {
        val name = rawName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "S7R-d-${System.currentTimeMillis()}" }
        val ok = PcLink.download(url) { input ->
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/S7R-d")
                }
                val dest = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("no dest")
                ctx.contentResolver.openOutputStream(dest)!!.use { input.copyTo(it) }
            } else {
                val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "S7R-d").apply { mkdirs() }
                File(dir, name).outputStream().use { input.copyTo(it) }
            }
        }
        PcLink.notifyUser(if (ok) "Saved from PC: $name (Downloads/S7R-d)" else "Couldn't receive $name from PC")
    }
}

/** Events from the S7R-d Link companion app, forwarded to the PC as-is. */
class HubReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val json = i.getStringExtra("json") ?: return
        val j = runCatching { JSONObject(json) }.getOrNull() ?: return
        PcLink.send(j)
        Hub.events.tryEmit(j)
        if (j.optString("t") == "call") CallerId.onCall(ctx, j)
    }
}
