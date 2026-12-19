package com.s7rd.launcher

import android.graphics.*
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

/** 3D analog and 3D digital clocks drawn on an Android Canvas, so the home screen and the live wallpaper share them. */
object Clock3D {
    private val camera = Camera()
    private val m = Matrix()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Tilts everything drawn in [block] around (cx, cy) with real perspective. */
    private inline fun tilt(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, block: () -> Unit) {
        camera.save(); camera.rotateX(rx); camera.rotateY(ry); camera.getMatrix(m); camera.restore()
        m.preTranslate(-cx, -cy); m.postTranslate(cx, cy)
        c.save(); c.concat(m); block(); c.restore()
    }

    private fun mix(a: Int, b: Int, f: Float): Int = Color.argb(255,
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    fun analog(c: Canvas, cx: Float, cy: Float, r: Float, nowMs: Long, accent: Int, sway: Float) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val sec = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        val min = cal.get(Calendar.MINUTE) + sec / 60f
        val hr = cal.get(Calendar.HOUR) + min / 60f
        tilt(c, cx, cy, 14f + 4f * sin(sway), 10f * cos(sway * 0.8f)) {
            p.reset(); p.isAntiAlias = true
            // Extruded case (depth)
            val depth = r * 0.16f
            for (i in 12 downTo 1) {
                p.color = mix(Color.BLACK, accent, 0.15f + 0.25f * (12 - i) / 12f)
                c.drawCircle(cx, cy + depth * i / 12f, r, p)
            }
            // Metallic bezel
            p.shader = SweepGradient(cx, cy, intArrayOf(Color.WHITE, mix(accent, Color.WHITE, 0.3f), Color.DKGRAY, Color.WHITE, accent, Color.WHITE), null)
            c.drawCircle(cx, cy, r, p); p.shader = null
            // Dial
            p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 1.2f, mix(accent, Color.BLACK, 0.55f), Color.BLACK, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r * 0.86f, p); p.shader = null
            // Raised indices with shadows
            for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0 - 90).toFloat()
                val big = i % 5 == 0
                val r1 = r * if (big) 0.66f else 0.75f; val r2 = r * 0.8f
                p.strokeCap = Paint.Cap.ROUND; p.style = Paint.Style.STROKE
                p.strokeWidth = r * if (big) 0.055f else 0.012f
                p.color = 0x88000000.toInt()
                c.drawLine(cx + cos(a) * r1 + r * 0.02f, cy + sin(a) * r1 + r * 0.03f, cx + cos(a) * r2 + r * 0.02f, cy + sin(a) * r2 + r * 0.03f, p)
                p.color = if (big) Color.WHITE else 0xAAFFFFFF.toInt()
                c.drawLine(cx + cos(a) * r1, cy + sin(a) * r1, cx + cos(a) * r2, cy + sin(a) * r2, p)
            }
            p.style = Paint.Style.FILL
            // Wordmark
            p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.textSize = r * 0.13f; p.typeface = Typeface.DEFAULT_BOLD
            c.drawText("S7R-d", cx, cy - r * 0.32f, p)
            p.color = accent; p.textSize = r * 0.06f
            c.drawText("B U I L T   D I F F E R E N T", cx, cy + r * 0.42f, p)
            // Hands, each floating above the dial with its own shadow
            fun hand(deg: Float, len: Float, w: Float, col: Int, lift: Float) {
                val a = Math.toRadians(deg - 90.0).toFloat()
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = w
                p.color = 0x99000000.toInt()
                c.drawLine(cx + lift, cy + lift * 1.5f, cx + cos(a) * len + lift, cy + sin(a) * len + lift * 1.5f, p)
                p.shader = LinearGradient(cx, cy, cx + cos(a) * len, cy + sin(a) * len, col, mix(col, Color.WHITE, 0.6f), Shader.TileMode.CLAMP)
                c.drawLine(cx, cy, cx + cos(a) * len, cy + sin(a) * len, p); p.shader = null
            }
            hand(hr * 30f, r * 0.45f, r * 0.08f, Color.WHITE, r * 0.04f)
            hand(min * 6f, r * 0.68f, r * 0.055f, mix(accent, Color.WHITE, 0.35f), r * 0.06f)
            hand(sec * 6f, r * 0.78f, r * 0.018f, accent, r * 0.08f)
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx - r * 0.02f, cy - r * 0.02f, r * 0.07f, Color.WHITE, accent, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r * 0.06f, p); p.shader = null
            // Glass reflection
            p.shader = LinearGradient(cx - r, cy - r, cx + r * 0.2f, cy + r * 0.2f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawArc(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f, 180f, 110f, true, p); p.shader = null
        }
    }

    fun digital(c: Canvas, cx: Float, cy: Float, size: Float, nowMs: Long, accent: Int, sway: Float, is24: Boolean, seconds: Boolean) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val h = if (is24) cal.get(Calendar.HOUR_OF_DAY) else (cal.get(Calendar.HOUR) + 11) % 12 + 1
        val time = "%02d:%02d".format(h, cal.get(Calendar.MINUTE)) + if (seconds) ":%02d".format(cal.get(Calendar.SECOND)) else ""
        val date = java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(cal.time)
        tilt(c, cx, cy, 22f + 3f * sin(sway), 14f * sin(sway * 0.7f)) {
            p.reset(); p.isAntiAlias = true; p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); p.textSize = size
            val depth = size * 0.12f
            for (i in 14 downTo 1) {
                p.color = mix(Color.BLACK, accent, 0.2f + 0.5f * (14 - i) / 14f)
                c.drawText(time, cx, cy + depth * i / 14f, p)
            }
            val fm = p.fontMetrics
            p.shader = LinearGradient(0f, cy + fm.ascent, 0f, cy, Color.WHITE, mix(accent, Color.WHITE, 0.25f), Shader.TileMode.CLAMP)
            p.setShadowLayer(size * 0.18f, 0f, 0f, accent)
            c.drawText(time, cx, cy, p)
            p.shader = null; p.clearShadowLayer()
            p.textSize = size * 0.2f; p.typeface = Typeface.DEFAULT_BOLD; p.color = Color.WHITE; p.letterSpacing = 0.15f
            c.drawText(date.uppercase(), cx, cy + depth + size * 0.36f, p)
            p.letterSpacing = 0f
        }
    }
}
