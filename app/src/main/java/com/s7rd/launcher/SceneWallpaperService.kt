package com.s7rd.launcher

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/** S7R-d animated scenes as a real Android live wallpaper. Draws only while visible; 30 fps, 20 in Lite mode. */
class SceneWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = SceneEngine()

    inner class SceneEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private var renderer = SceneRenderer(Scenes.current(this@SceneWallpaperService), accent())
        private var visible = false
        private val t0 = SystemClock.uptimeMillis()
        private val launcherPrefs = getSharedPreferences("launcher", MODE_PRIVATE)
        private val frame = object : Runnable { override fun run() { draw(); if (visible) handler.postDelayed(this, interval()) } }

        private fun accent() = Settings.load(getSharedPreferences("launcher", MODE_PRIVATE)).accent.argb.toInt()
        private val fx = LiveFx(this@SceneWallpaperService)
        private fun interval() = fx.interval()

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, xPx: Int, yPx: Int) { fx.setOffset(xOffset); kick() }
        override fun onTouchEvent(e: android.view.MotionEvent) { if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) { fx.touch(e.x, e.y); kick() } }
        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: android.os.Bundle?, resultRequested: Boolean): android.os.Bundle? {
            if (action == android.app.WallpaperManager.COMMAND_TAP) { fx.touch(x.toFloat(), y.toFloat()); kick() }
            return null
        }
        private fun kick() { if (visible) { handler.removeCallbacks(frame); handler.post(frame) } }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true); setOffsetNotificationsEnabled(true)
            Scenes.prefs(this@SceneWallpaperService).registerOnSharedPreferenceChangeListener(this)
            launcherPrefs.registerOnSharedPreferenceChangeListener(this)
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            Scenes.prefs(this@SceneWallpaperService).unregisterOnSharedPreferenceChangeListener(this)
            launcherPrefs.unregisterOnSharedPreferenceChangeListener(this)
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            val s = Scenes.current(this@SceneWallpaperService)
            if (s != renderer.scene) renderer = SceneRenderer(s, accent()) else renderer.setAccent(accent())
            if (!visible) draw()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(frame)
            if (v) handler.post(frame)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) { visible = false; handler.removeCallbacks(frame); super.onSurfaceDestroyed(holder) }

        private fun draw() {
            val h = surfaceHolder
            val c = runCatching { if (android.os.Build.VERSION.SDK_INT >= 26) h.lockHardwareCanvas() else h.lockCanvas() }.getOrNull() ?: return
            try {
                fx.step()
                // Parallax: the scene drifts a little as you swipe between home pages.
                val px = (fx.parallax - 0.5f) * c.width * 0.06f
                c.save(); c.scale(1.07f, 1.07f, c.width / 2f, c.height / 2f); c.translate(-px, 0f)
                renderer.draw(c, (SystemClock.uptimeMillis() - t0) / 1000f)
                c.restore()
                fx.drawRipples(c, accent())
            } finally { runCatching { h.unlockCanvasAndPost(c) } }
        }
    }
}
