package com.s7rd.launcher

import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.service.dreams.DreamService
import android.service.wallpaper.WallpaperService
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextClock
import android.widget.VideoView

/** Looping S7R-d animated 3D logo as a live wallpaper. */
class VideoWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = VideoEngine()

    inner class VideoEngine : Engine() {
        private var player: MediaPlayer? = null
        private var prepared = false

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            player = MediaPlayer().apply {
                resources.openRawResourceFd(R.raw.s7rd_live).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setSurface(holder.surface)
                isLooping = true
                setVolume(0f, 0f)
                setOnPreparedListener {
                    prepared = true
                    it.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                    if (isVisible) it.start()
                }
                prepareAsync()
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            val p = player ?: return
            if (!prepared) return
            if (visible) p.start() else p.pause()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            player?.release(); player = null; prepared = false
            super.onSurfaceDestroyed(holder)
        }
    }
}

/** Settings > Display > Screen saver > "S7R-d Screensaver": the animated logo with a clock. */
class S7rdDreamService : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val video = VideoView(this).apply {
            setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.s7rd_live}"))
            setOnPreparedListener { it.isLooping = true; it.setVolume(0f, 0f); start() }
        }
        root.addView(video, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        val clock = TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"
            textSize = 72f
            setTextColor(Color.WHITE)
            setShadowLayer(24f, 0f, 0f, Color.parseColor("#A855F7"))
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)
        }
        root.addView(clock, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = 220 })
        setContentView(root)
    }
}
