package com.s7rd.launcher

import android.graphics.*
import kotlin.math.*

/** The 10 animated S7R-d scenes, the same designs as the PC app, drawn with Android's Canvas. */
enum class Scene(val label: String, val desc: String) {
    grid("Neon Grid", "Synthwave horizon with a rising sun"),
    aurora("Aurora", "Slow glowing waves of light"),
    hex("Hex Pulse", "Honeycomb cells lighting up"),
    radar("Radar", "Scanning rings"),
    storm("Storm", "Rain and lightning strikes"),
    galaxy("Galaxy", "Spiral of stars in deep space"),
    bolts("Bolt Rain", "Falling S7R-d bolts"),
    beats("Beats", "Equalizer bars and pulse rings"),
    tunnel("Warp Tunnel", "Flying through neon rings"),
    mesh("Mesh", "Connected glowing points"),
}

/** Holds a scene's moving parts (stars, rain, bolts…) and draws frames. One per surface. */
class SceneRenderer(val scene: Scene, private var accent: Int) {
    private var seed = 7L
    private fun r(): Float { seed = (seed * 16807) % 2147483647; return seed / 2147483647f }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private class Star(val r: Float, val a: Float, val arm: Int, val s: Float, val l: Float)
    private class Drop(var x: Float, var y: Float, val v: Float, val l: Float)
    private class Bolt(var x: Float, var y: Float, val s: Float, val v: Float, val rot: Float, val a: Float)
    private class Pt(var x: Float, var y: Float, var vx: Float, var vy: Float)

    private val stars = if (scene == Scene.galaxy) List(900) { Star(r().pow(0.6f), r() * 6.283f, (r() * 3).toInt(), r() * 1.6f + 0.2f, r()) } else emptyList()
    private val drops = if (scene == Scene.storm) List(300) { Drop(r(), r(), r() * 0.6f + 0.7f, r() * 0.03f + 0.015f) } else emptyList()
    private val boltsL = if (scene == Scene.bolts) List(30) { Bolt(r(), r(), r() * 0.05f + 0.02f, r() * 0.04f + 0.02f, (r() - 0.5f) * 0.6f, r() * 0.5f + 0.2f) } else emptyList()
    private val pts = if (scene == Scene.mesh) List(70) { Pt(r(), r(), (r() - 0.5f) * 0.02f, (r() - 0.5f) * 0.02f) } else emptyList()
    private val hexSeed = if (scene == Scene.hex) FloatArray(4000) { r() } else FloatArray(0)
    private var flash = 0f
    private var strike: Pair<FloatArray, Float>? = null
    private var lastT = -1f

    fun setAccent(c: Int) { accent = c }

    /** Colour of the accent with alpha [a] and lightened toward white by [l]. */
    private fun col(a: Float, l: Float = 0f): Int {
        fun k(v: Int) = (v + (255 - v) * l).toInt().coerceIn(0, 255)
        return Color.argb((a.coerceIn(0f, 1f) * 255).toInt(), k(Color.red(accent)), k(Color.green(accent)), k(Color.blue(accent)))
    }

    private fun bolt(cx: Float, cy: Float, s: Float) {
        path.reset()
        val q = floatArrayOf(0.59f, 0.09f, 0.25f, 0.56f, 0.47f, 0.56f, 0.40f, 0.93f, 0.78f, 0.41f, 0.545f, 0.41f, 0.65f, 0.09f)
        for (i in 0 until 7) { val x = cx + (q[i * 2] - 0.5f) * s; val y = cy + (q[i * 2 + 1] - 0.5f) * s; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        path.close()
    }

    fun draw(c: Canvas, t: Float) {
        val w = c.width.toFloat(); val h = c.height.toFloat(); val m = min(w, h)
        val dt = if (lastT < 0) 1f else ((t - lastT) * 30f).coerceIn(0f, 3f); lastT = t
        p.reset(); p.isAntiAlias = true
        // background
        c.drawColor(Color.rgb(5, 3, 10))
        fun mix(f: Float) = Color.rgb((5 + (Color.red(accent) - 5) * f).toInt(), (3 + (Color.green(accent) - 3) * f).toInt(), (10 + (Color.blue(accent) - 10) * f).toInt())
        p.shader = RadialGradient(w / 2, h * 0.45f, max(w, h) * 0.75f, intArrayOf(mix(0.2f), mix(0.06f), Color.rgb(5, 3, 10)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null

        when (scene) {
            Scene.grid -> {
                val hz = h * 0.58f
                p.shader = LinearGradient(0f, hz - m * 0.3f, 0f, hz, col(1f, 0.55f), col(1f, 0f), Shader.TileMode.CLAMP)
                c.drawArc(w / 2 - m * 0.22f, hz - m * 0.22f, w / 2 + m * 0.22f, hz + m * 0.22f, 180f, 180f, true, p); p.shader = null
                p.color = Color.rgb(5, 3, 10)
                for (i in 0 until 7) { val y = hz - m * 0.02f - i * m * 0.026f; c.drawRect(w / 2 - m * 0.25f, y, w / 2 + m * 0.25f, y + m * 0.004f + i * m * 0.0012f, p) }
                p.color = Color.rgb(7, 4, 15); c.drawRect(0f, hz, w, h, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, m * 0.0022f); p.color = col(0.75f)
                for (i in -24..24) c.drawLine(w / 2 + i * m * 0.02f, hz, w / 2 + i * m * 0.42f, h, p)
                val off = (t * 0.25f) % 1f
                for (i in 0 until 18) { val z = (i + off) / 18f; val y = hz + (h - hz) * z.pow(2.2f); p.color = col(0.75f * min(1f, z * 2)); c.drawLine(0f, y, w, y, p) }
            }
            Scene.aurora -> {
                p.style = Paint.Style.FILL
                p.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                for (k in 0 until 4) {
                    path.reset()
                    var x = 0f; val step = w / 90
                    while (x <= w + step) {
                        val y = h * (0.35f + k * 0.08f) + sin(x / w * 6 + t * (0.3f + k * 0.1f) + k) * h * 0.08f + sin(x / w * 13 - t * 0.5f) * h * 0.025f
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y); x += step
                    }
                    path.lineTo(w, h); path.lineTo(0f, h); path.close()
                    p.shader = LinearGradient(0f, h * 0.25f, 0f, h * 0.9f, intArrayOf(col(0.32f - k * 0.05f, k * 0.15f), col(0.08f), Color.TRANSPARENT), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
                    c.drawPath(path, p)
                }
                p.shader = null; p.xfermode = null
            }
            Scene.hex -> {
                val rr = m * 0.07f; val dx = rr * sqrt(3f); val dy = rr * 1.5f
                p.strokeWidth = max(1f, m * 0.002f)
                var n = 0; var row = -1
                while (row * dy < h + rr) {
                    var q = -1
                    while (q * dx < w + dx) {
                        val x = q * dx + if (row % 2 != 0) dx / 2 else 0f; val y = row * dy
                        val sd = hexSeed[n++ % hexSeed.size]
                        val pulse = max(0f, sin(t * 0.8f + sd * 20 - hypot(x - w / 2, y - h / 2) / m * 3))
                        path.reset()
                        for (i in 0 until 6) { val a = PI.toFloat() / 3 * i + PI.toFloat() / 6; val X = x + rr * 0.92f * cos(a); val Y = y + rr * 0.92f * sin(a); if (i == 0) path.moveTo(X, Y) else path.lineTo(X, Y) }
                        path.close()
                        p.style = Paint.Style.FILL; p.color = col(pulse.pow(6) * 0.55f * (if (sd > 0.5f) 1f else 0.4f), 0.2f); c.drawPath(path, p)
                        p.style = Paint.Style.STROKE; p.color = col(0.12f + pulse * 0.2f); c.drawPath(path, p)
                        q++
                    }
                    row++
                }
            }
            Scene.radar -> {
                val cx = w / 2; val cy = h / 2
                p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, m * 0.003f)
                for (i in 1..6) { p.color = col(0.18f); c.drawCircle(cx, cy, i * m * 0.075f, p) }
                for (i in 0 until 4) { val rr = ((t * 0.15f + i / 4f) % 1f) * m * 0.55f; p.color = col(0.7f * (1 - rr / (m * 0.55f))); p.strokeWidth = m * 0.005f; c.drawCircle(cx, cy, rr, p) }
                val a = t * 0.9f
                p.style = Paint.Style.FILL
                val sg = SweepGradient(cx, cy, intArrayOf(col(0.5f, 0.3f), col(0f), col(0f)), floatArrayOf(0f, 0.12f, 1f))
                sg.setLocalMatrix(Matrix().apply { setRotate(Math.toDegrees(a.toDouble()).toFloat(), cx, cy) })
                p.shader = sg; c.drawCircle(cx, cy, m * 0.45f, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = m * 0.007f; p.color = col(0.85f, 0.2f)
                for (i in 0 until 3) {
                    val start = a * (if (i % 2 == 1) -1 else 1) * 0.6f + i; val rr = m * (0.2f + i * 0.07f)
                    c.drawArc(cx - rr, cy - rr, cx + rr, cy + rr, Math.toDegrees(start.toDouble()).toFloat(), Math.toDegrees(1.2).toFloat(), false, p)
                }
            }
            Scene.storm -> {
                flash *= 0.9f.pow(dt)
                if (strike == null && Math.random() < 0.006 * dt) {
                    var x = w * (0.2f + Math.random().toFloat() * 0.6f); var y = 0f; val list = ArrayList<Float>(); list += x; list += y
                    while (y < h * 0.8f) { x += (Math.random().toFloat() - 0.5f) * m * 0.08f; y += m * (0.03f + Math.random().toFloat() * 0.05f); list += x; list += y }
                    strike = list.toFloatArray() to 1f; flash = 1f
                }
                if (flash > 0.02f) { p.color = col(flash * 0.35f, 0.4f); c.drawRect(0f, 0f, w, h, p) }
                p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, m * 0.0018f); p.color = col(0.35f, 0.5f)
                for (d in drops) {
                    d.y += d.v * 0.02f * dt; if (d.y > 1.05f) { d.y = -0.05f; d.x = Math.random().toFloat() }
                    c.drawLine(d.x * w, d.y * h, d.x * w - m * 0.006f, d.y * h + d.l * h, p)
                }
                strike?.let { (pts, life) ->
                    p.strokeWidth = m * 0.006f; p.color = col(life, 0.85f)
                    for (i in 0 until pts.size / 2 - 1) c.drawLine(pts[i * 2], pts[i * 2 + 1], pts[i * 2 + 2], pts[i * 2 + 3], p)
                    p.strokeWidth = m * 0.02f; p.color = col(life * 0.25f, 0.4f)
                    for (i in 0 until pts.size / 2 - 1) c.drawLine(pts[i * 2], pts[i * 2 + 1], pts[i * 2 + 2], pts[i * 2 + 3], p)
                    val nl = life - 0.06f * dt; strike = if (nl <= 0) null else pts to nl
                }
            }
            Scene.galaxy -> {
                val cx = w / 2; val cy = h / 2
                p.style = Paint.Style.FILL
                for (s in stars) {
                    val rr = s.r * m * 0.9f
                    val ang = s.a * 0.15f + s.arm * 2.094f + s.r * 5 + t * 0.05f * (1.2f - s.r)
                    val x = cx + cos(ang) * rr * 0.7f; val y = cy + sin(ang) * rr * 1.1f
                    p.color = col(0.25f + s.l * 0.6f, s.l * 0.6f)
                    val sz = s.s * m * 0.0025f + 1f
                    c.drawRect(x, y, x + sz, y + sz, p)
                }
                p.shader = RadialGradient(cx, cy, m * 0.25f, col(0.9f, 0.7f), col(0f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, m * 0.25f, p); p.shader = null
            }
            Scene.bolts -> {
                p.style = Paint.Style.FILL
                for (b in boltsL) {
                    b.y += b.v * 0.02f * dt; if (b.y > 1.1f) { b.y = -0.1f; b.x = Math.random().toFloat() }
                    c.save(); c.translate(b.x * w, b.y * h); c.rotate(Math.toDegrees(b.rot.toDouble()).toFloat())
                    bolt(0f, 0f, b.s * m * 2.6f)
                    p.color = col(b.a * 0.35f); c.save(); c.scale(1.25f, 1.25f); c.drawPath(path, p); c.restore()
                    p.color = col(b.a, 0.3f); c.drawPath(path, p)
                    c.restore()
                }
            }
            Scene.beats -> {
                val n = 32; val bw = w / n
                p.style = Paint.Style.FILL
                for (i in 0 until n) {
                    val v = (sin(t * 3 + i * 0.4f) * 0.5f + 0.5f) * (sin(t * 1.7f + i * 0.13f) * 0.5f + 0.5f) * (0.6f + 0.4f * sin(t * 5 + i))
                    val bh = h * 0.05f + v * h * 0.25f
                    p.shader = LinearGradient(0f, h - bh, 0f, h, col(0.9f, 0.4f), col(0.1f), Shader.TileMode.CLAMP)
                    c.drawRect(i * bw + bw * 0.15f, h - bh, i * bw + bw * 0.85f, h, p)
                }
                p.shader = null
                val beat = max(0f, sin(t * 3.2f)).pow(8)
                p.style = Paint.Style.STROKE
                for (i in 0 until 3) { p.color = col(0.5f - i * 0.12f + beat * 0.3f); p.strokeWidth = m * (0.005f + beat * 0.006f); c.drawCircle(w / 2, h * 0.45f, m * (0.28f + i * 0.08f + beat * 0.03f), p) }
            }
            Scene.tunnel -> {
                val cx = w / 2 + sin(t * 0.4f) * m * 0.05f; val cy = h / 2 + cos(t * 0.3f) * m * 0.04f
                p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND
                for (i in 0 until 22) {
                    val z = ((i / 22f) + t * 0.12f) % 1f
                    val rr = z.pow(2.4f) * max(w, h) * 0.9f
                    p.color = col(min(1f, z * 1.6f), z * 0.3f); p.strokeWidth = max(1f, z * m * 0.012f)
                    path.reset()
                    for (k in 0..6) { val a = k / 6f * 6.283f + t * 0.2f; val X = cx + cos(a) * rr; val Y = cy + sin(a) * rr; if (k == 0) path.moveTo(X, Y) else path.lineTo(X, Y) }
                    c.drawPath(path, p)
                }
            }
            Scene.mesh -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, m * 0.0016f)
                for (q in pts) { q.x += q.vx * 0.02f * dt; q.y += q.vy * 0.02f * dt; if (q.x < 0 || q.x > 1) q.vx *= -1; if (q.y < 0 || q.y > 1) q.vy *= -1 }
                val lim = 0.16f * 1.6f
                for (i in pts.indices) for (j in i + 1 until pts.size) {
                    val a = pts[i]; val b = pts[j]; val d = hypot((a.x - b.x) * w / m, (a.y - b.y) * h / m)
                    if (d < lim) { p.color = col((1 - d / lim) * 0.45f); c.drawLine(a.x * w, a.y * h, b.x * w, b.y * h, p) }
                }
                p.style = Paint.Style.FILL; p.color = col(0.9f, 0.4f)
                for (q in pts) c.drawCircle(q.x * w, q.y * h, m * 0.005f, p)
            }
        }
    }
}

/** Which scene the live wallpaper shows (shared by the picker, the PC link and the wallpaper service). */
object Scenes {
    private const val PREFS = "scene"
    fun current(ctx: android.content.Context): Scene =
        runCatching { Scene.valueOf(ctx.getSharedPreferences(PREFS, 0).getString("id", null)!!) }.getOrDefault(Scene.grid)
    fun set(ctx: android.content.Context, s: Scene) = ctx.getSharedPreferences(PREFS, 0).edit().putString("id", s.name).apply()
    fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences(PREFS, 0)
    fun active(ctx: android.content.Context) = runCatching {
        android.app.WallpaperManager.getInstance(ctx).wallpaperInfo?.serviceName == SceneWallpaperService::class.java.name
    }.getOrDefault(false)
    /** Opens the phone's "set live wallpaper" screen for the S7R-d scenes. */
    fun apply(ctx: android.content.Context, s: Scene) {
        set(ctx, s)
        if (active(ctx)) { Actions.toast(ctx, "Live wallpaper: ${s.label}"); return }
        val i = android.content.Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, android.content.ComponentName(ctx, SceneWallpaperService::class.java))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!Actions.start(ctx, i)) Actions.startOrToast(ctx, android.content.Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
