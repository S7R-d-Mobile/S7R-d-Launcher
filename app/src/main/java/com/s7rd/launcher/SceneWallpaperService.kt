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
        private fun interval() = if (Settings.load(launcherPrefs).isLite(this@SceneWallpaperService)) 50L else 33L

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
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
            try { renderer.draw(c, (SystemClock.uptimeMillis() - t0) / 1000f) } finally { runCatching { h.unlockCanvasAndPost(c) } }
        }
    }
}
