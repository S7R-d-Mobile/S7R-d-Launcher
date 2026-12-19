package com.s7rd.launcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.*
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.InputStream

/**
 * Sets a picture as wallpaper fitted to this phone's exact screen size (no system zoom or parallax crop),
 * so the margins designed into S7R-d wallpapers stay where they should.
 */
object WallFit {
    fun screen(ctx: Context): Point {
        val wm = ctx.getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        else DisplayMetrics().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(it) }.let { Point(it.widthPixels, it.heightPixels) }
    }

    fun set(ctx: Context, open: () -> InputStream, which: Int) {
        val s = screen(ctx); val w = minOf(s.x, s.y); val h = maxOf(s.x, s.y)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1; while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2
        val src = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return
        val scale = maxOf(w / src.width.toFloat(), h / src.height.toFloat())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val m = Matrix().apply { setScale(scale, scale); postTranslate((w - src.width * scale) / 2f, (h - src.height * scale) / 2f) }
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        val wpm = WallpaperManager.getInstance(ctx)
        runCatching { wpm.suggestDesiredDimensions(w, h) }
        wpm.setBitmap(out, null, true, which)
        out.recycle()
    }
}
