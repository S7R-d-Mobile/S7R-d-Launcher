package com.s7rd.launcher

import android.content.Context
import android.content.SharedPreferences
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

/** Settings for the "My Photos Live" wallpaper. */
object PhotoLive {
    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("photo_live", Context.MODE_PRIVATE)
    /** Bundled photos plus the user's own picked photo (if any). */
    fun photos(ctx: Context): List<String> {
        val own = File(ctx.filesDir, "photo_live.jpg").takeIf { it.exists() }?.let { listOf("file:" + it.absolutePath) } ?: emptyList()
        val bundled = runCatching { ctx.assets.list("me_live")!!.sorted().map { "asset:me_live/$it" } }.getOrDefault(emptyList())
        return own + bundled
    }
    fun photo(ctx: Context) = prefs(ctx).getString("photo", "cycle")!!
    fun clock(ctx: Context) = prefs(ctx).getString("clock", "analog3d")!!
    fun set(ctx: Context, key: String, v: String) = prefs(ctx).edit().putString(key, v).apply()
    fun decode(ctx: Context, src: String, w: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        fun open() = if (src.startsWith("file:")) File(src.removePrefix("file:")).inputStream() else ctx.assets.open(src.removePrefix("asset:"))
        open().use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1; while (o.outWidth / (s * 2) >= w) s *= 2
        open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
    }.getOrNull()
}

/** Live wallpaper: your photo with a slow 3D zoom, a moving light sweep, glowing particles and a 3D clock. */
class PortraitWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = PhotoEngine()

    inner class PhotoEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val ctx: Context get() = this@PortraitWallpaperService
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var w = 1080; private var h = 2400
        private var cur: Bitmap? = null; private var prev: Bitmap? = null
        private var idx = -1; private var switchedAt = 0L
        private val t0 = SystemClock.uptimeMillis()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val parts = List(36) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.3f + Random.nextFloat(), Random.nextFloat()) }
        private val launcherPrefs = ctx.getSharedPreferences("launcher", MODE_PRIVATE)
        private val frame = object : Runnable { override fun run() { draw(); if (visible) handler.postDelayed(this, interval()) } }
        private val fx = LiveFx(ctx)
        private fun interval() = fx.interval()
        private fun accent() = Settings.load(launcherPrefs).accent.argb.toInt()

        override fun onCreate(holder: SurfaceHolder) { super.onCreate(holder); setTouchEventsEnabled(true); setOffsetNotificationsEnabled(true); PhotoLive.prefs(ctx).registerOnSharedPreferenceChangeListener(this) }
        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, xPx: Int, yPx: Int) { fx.setOffset(xOffset); kick() }
        override fun onTouchEvent(e: android.view.MotionEvent) { if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) { fx.touch(e.x, e.y); kick() } }
        /** Bring the frame loop back to full speed right away after a touch or page swipe. */
        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: android.os.Bundle?, resultRequested: Boolean): android.os.Bundle? {
            if (action == android.app.WallpaperManager.COMMAND_TAP) { fx.touch(x.toFloat(), y.toFloat()); kick() }
            return null
        }
        private fun kick() { if (visible) { handler.removeCallbacks(frame); handler.post(frame) } }
        override fun onDestroy() { handler.removeCallbacks(frame); PhotoLive.prefs(ctx).unregisterOnSharedPreferenceChangeListener(this); super.onDestroy() }
        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) { load(next = false); if (!visible) draw() }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height); w = width; h = height; load(next = false); draw()
        }
        override fun onVisibilityChanged(v: Boolean) {
            visible = v; handler.removeCallbacks(frame)
            // In cycle mode, a new photo each time the screen comes back.
            if (v) { if (PhotoLive.photo(ctx) == "cycle" && SystemClock.uptimeMillis() - switchedAt > 4000) load(next = true); handler.post(frame) }
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) { visible = false; handler.removeCallbacks(frame); super.onSurfaceDestroyed(holder) }

        private fun load(next: Boolean) {
            val list = PhotoLive.photos(ctx); if (list.isEmpty()) return
            val sel = PhotoLive.photo(ctx)
            val i = if (sel == "cycle") (if (next || idx < 0) (idx + 1) % list.size else idx.coerceIn(0, list.size - 1)) else list.indexOf(sel).coerceAtLeast(0)
            if (i == idx && cur != null && !next) return
            idx = i
            prev = cur; cur = PhotoLive.decode(ctx, list[i], w); switchedAt = SystemClock.uptimeMillis()
        }

        private fun drawPhoto(c: Canvas, b: Bitmap, t: Float, alpha: Int) {
            val base = maxOf(w / b.width.toFloat(), h / b.height.toFloat())
            val z = base * (1.06f + 0.05f * sin(t / 9f))
            val dx = (w - b.width * z) / 2 + 22f * sin(t / 13f) - (fx.parallax - 0.5f) * w * 0.08f; val dy = (h - b.height * z) / 2 + 30f * sin(t / 11f)
            val m = Matrix().apply { setScale(z, z); postTranslate(dx, dy) }
            paint.alpha = alpha; c.drawBitmap(b, m, paint); paint.alpha = 255
        }

        private fun draw() {
            val holder = surfaceHolder
            val c = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                val now = SystemClock.uptimeMillis(); val t = (now - t0) / 1000f
                val accent = accent()
                fx.step()
                c.drawColor(Color.BLACK)
                val fade = ((now - switchedAt) / 1200f).coerceIn(0f, 1f)
                prev?.takeIf { fade < 1f }?.let { drawPhoto(c, it, t, 255) }
                cur?.let { drawPhoto(c, it, t, (255 * fade).toInt()) }
                if (fade >= 1f) prev = null
                // Light sweep
                val sx = ((t % 7f) / 7f) * (w + h) * 1.4f - h
                val sweep = Paint().apply {
                    shader = LinearGradient(sx, 0f, sx + w * 0.5f, h.toFloat(), intArrayOf(0, (accent and 0x00FFFFFF) or 0x30000000, 0x22FFFFFF, 0), null, Shader.TileMode.CLAMP)
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sweep)
                // Rising glowing particles
                val pp = Paint(Paint.ANTI_ALIAS_FLAG)
                parts.forEach { q ->
                    val y = h * (1f - ((q[1] + t * 0.03f * q[2]) % 1f)); val x = w * q[0] + 20f * sin(t + q[3] * 6f)
                    pp.color = (accent and 0x00FFFFFF) or ((90 + 120 * q[3]).toInt() shl 24)
                    pp.setShadowLayer(12f, 0f, 0f, accent)
                    c.drawCircle(x, y, 2.5f + 4f * q[3], pp)
                }
                // Clock
                val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
                val wall = System.currentTimeMillis()
                when (PhotoLive.clock(ctx)) {
                    "analog3d" -> Clock3D.analog(c, w / 2f, h * 0.17f, w * 0.2f, wall, accent, t * 0.6f)
                    "digital3d" -> Clock3D.digital(c, w / 2f, h * 0.17f, w * 0.22f, wall, accent, t * 0.6f, is24, false)
                }
                fx.drawRipples(c, accent)
                // Wordmark
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = w * 0.05f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; setShadowLayer(18f, 0f, 0f, accent) }
                c.drawText("S7R-d", w / 2f, h - w * 0.12f, tp)
            } finally { runCatching { holder.unlockCanvasAndPost(c) } }
        }
    }
}

fun PhotoLive.active(ctx: Context) = runCatching {
    android.app.WallpaperManager.getInstance(ctx).wallpaperInfo?.serviceName == PortraitWallpaperService::class.java.name
}.getOrDefault(false)

/** Opens the phone's "set live wallpaper" screen for My Photos Live (or just confirms if it's already on). */
fun PhotoLive.apply(ctx: Context) {
    if (active(ctx)) { Actions.toast(ctx, "My Photos Live updated"); return }
    val i = android.content.Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, android.content.ComponentName(ctx, PortraitWallpaperService::class.java))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!Actions.start(ctx, i)) Actions.startOrToast(ctx, android.content.Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Copies a photo the user picked into app storage so the wallpaper can always read it. */
fun PhotoLive.importPhoto(ctx: Context, uri: android.net.Uri): Boolean = runCatching {
    ctx.contentResolver.openInputStream(uri)!!.use { inp -> File(ctx.filesDir, "photo_live.jpg").outputStream().use { inp.copyTo(it) } }
    set(ctx, "photo", "file:" + File(ctx.filesDir, "photo_live.jpg").absolutePath)
    prefs(ctx).edit().putLong("ownAt", System.currentTimeMillis()).apply()
    true
}.getOrDefault(false)
