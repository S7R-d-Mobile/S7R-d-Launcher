package com.s7rd.launcher

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.work.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

enum class ChangeEvery(val label: String, val minutes: Long) {
    Off("Off", 0), Unlock("Each unlock", 0), M15("15 min", 15), H1("1 hour", 60), H6("6 hours", 360), Daily("Daily", 1440)
}
enum class ChangeTarget(val label: String) { Both("Home + lock"), Home("Home only"), Lock("Lock only"), Different("Different on each") }

/** Automatic wallpaper changer: S7R-d set and/or the user's own photos, in order or shuffled. */
object WallpaperChanger {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("wallchanger", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastChange = 0L

    fun every(ctx: Context) = runCatching { ChangeEvery.valueOf(prefs(ctx).getString("every", "Off")!!) }.getOrDefault(ChangeEvery.Off)
    fun target(ctx: Context) = runCatching { ChangeTarget.valueOf(prefs(ctx).getString("target", "Both")!!) }.getOrDefault(ChangeTarget.Both)
    fun shuffle(ctx: Context) = prefs(ctx).getBoolean("shuffle", true)
    fun useBundled(ctx: Context) = prefs(ctx).getBoolean("bundled", true)
    fun photos(ctx: Context): List<String> = prefs(ctx).getString("photos", "")!!.split('\n').filter { it.isNotBlank() }

    fun set(ctx: Context, every: ChangeEvery? = null, target: ChangeTarget? = null, shuffle: Boolean? = null, bundled: Boolean? = null) {
        prefs(ctx).edit().apply {
            every?.let { putString("every", it.name) }; target?.let { putString("target", it.name) }
            shuffle?.let { putBoolean("shuffle", it) }; bundled?.let { putBoolean("bundled", it) }
        }.apply()
        schedule(ctx)
    }

    fun addPhotos(ctx: Context, uris: List<Uri>) {
        uris.forEach { runCatching { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        val all = (photos(ctx) + uris.map { it.toString() }).distinct()
        prefs(ctx).edit().putString("photos", all.joinToString("\n")).apply()
    }

    fun clearPhotos(ctx: Context) {
        photos(ctx).forEach { runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        prefs(ctx).edit().remove("photos").apply()
    }

    private fun sources(ctx: Context): List<String> =
        (if (useBundled(ctx)) BUNDLED_WALLPAPERS.map { "asset:$it" } else emptyList()) + photos(ctx)

    private fun pick(ctx: Context, avoid: String?): String? {
        val all = sources(ctx); if (all.isEmpty()) return null
        val p = prefs(ctx)
        return if (shuffle(ctx)) (all - setOfNotNull(avoid)).ifEmpty { all }.random()
        else { val i = (p.getInt("idx", -1) + 1) % all.size; p.edit().putInt("idx", i).apply(); all[i] }
    }

    private fun apply(ctx: Context, src: String, which: Int) {
        val wm = WallpaperManager.getInstance(ctx)
        val input = if (src.startsWith("asset:")) ctx.assets.open("wallpapers/${src.removePrefix("asset:")}.jpg")
        else ctx.contentResolver.openInputStream(Uri.parse(src)) ?: return
        input.use { wm.setStream(it, null, true, which) }
    }

    /** Changes the wallpaper now. Returns false if there is nothing to choose from. */
    fun next(ctx: Context): Boolean = runCatching {
        val last = prefs(ctx).getString("last", null)
        val a = pick(ctx, last) ?: return false
        when (target(ctx)) {
            ChangeTarget.Both -> apply(ctx, a, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            ChangeTarget.Home -> apply(ctx, a, WallpaperManager.FLAG_SYSTEM)
            ChangeTarget.Lock -> apply(ctx, a, WallpaperManager.FLAG_LOCK)
            ChangeTarget.Different -> {
                apply(ctx, a, WallpaperManager.FLAG_SYSTEM)
                apply(ctx, pick(ctx, a) ?: a, WallpaperManager.FLAG_LOCK)
            }
        }
        prefs(ctx).edit().putString("last", a).apply()
        lastChange = System.currentTimeMillis()
        true
    }.getOrDefault(false)

    fun nextAsync(ctx: Context, done: (Boolean) -> Unit = {}) = scope.launch {
        val ok = next(ctx); android.os.Handler(android.os.Looper.getMainLooper()).post { done(ok) }
    }

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        val e = every(ctx)
        if (e.minutes > 0) {
            val req = PeriodicWorkRequestBuilder<Worker>(e.minutes, TimeUnit.MINUTES).build()
            wm.enqueueUniquePeriodicWork("s7rd_wall", ExistingPeriodicWorkPolicy.UPDATE, req)
        } else wm.cancelUniqueWork("s7rd_wall")
    }

    /** "Each unlock": listens while the launcher is running (it always is, as the home app). */
    fun registerUnlock(ctx: Context) {
        ctx.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (every(c) == ChangeEvery.Unlock && System.currentTimeMillis() - lastChange > 30_000) nextAsync(c)
            }
        }, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    class Worker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result = if (next(applicationContext)) Result.success() else Result.failure()
    }
}
