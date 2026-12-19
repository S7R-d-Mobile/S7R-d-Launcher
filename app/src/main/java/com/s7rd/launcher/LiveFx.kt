package com.s7rd.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock

enum class LivePower(val label: String) { Auto("Auto"), Smooth("Smooth"), Balanced("Balanced"), Saver("Battery saver") }

/**
 * Shared real-time behaviour for S7R-d live wallpapers: frame rate by power mode, idle slow-down,
 * parallax that follows the home-screen pages, and ripples where you touch.
 */
class LiveFx(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private var lastActive = SystemClock.uptimeMillis()
    private var target = 0.5f
    var parallax = 0.5f; private set
    private val ripples = ArrayList<FloatArray>()   // x, y, startMs
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var checkedAt = 0L; private var lowPower = false

    fun mode(): LivePower = runCatching { LivePower.valueOf(prefs.getString("livePower", null)!!) }.getOrDefault(LivePower.Auto)
    fun ripplesOn() = prefs.getBoolean("liveRipple", true)

    private fun effective(): LivePower {
        val m = mode(); if (m != LivePower.Auto) return m
        val now = SystemClock.uptimeMillis()
        if (now - checkedAt > 30_000) {
            checkedAt = now
            val pm = ctx.getSystemService(PowerManager::class.java)
            val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = b?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 100
            val charging = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            lowPower = pm.isPowerSaveMode || (!charging && level <= 20)
        }
        return if (lowPower) LivePower.Saver else if (Settings.load(prefs).isLite(ctx)) LivePower.Balanced else LivePower.Smooth
    }

    /** Delay until the next frame. After a while without touches or page swipes it drops to one frame a second. */
    fun interval(): Long {
        val idle = SystemClock.uptimeMillis() - lastActive
        return when (effective()) {
            LivePower.Smooth, LivePower.Auto -> if (idle > 60_000) 200L else 33L
            LivePower.Balanced -> if (idle > 25_000) 500L else 50L
            LivePower.Saver -> if (idle > 10_000) 1000L else 100L
        }
    }

    fun wake() { lastActive = SystemClock.uptimeMillis() }
    fun setOffset(x: Float) { target = x; wake() }
    fun touch(x: Float, y: Float) { wake(); if (ripplesOn()) { ripples += floatArrayOf(x, y, SystemClock.uptimeMillis().toFloat()); if (ripples.size > 6) ripples.removeAt(0) } }

    /** Call once per frame before drawing. */
    fun step() { parallax += (target - parallax) * 0.18f; if (kotlin.math.abs(target - parallax) > 0.002f || ripples.isNotEmpty()) wake() }

    fun drawRipples(c: Canvas, accent: Int) {
        val now = SystemClock.uptimeMillis()
        val it = ripples.iterator()
        while (it.hasNext()) {
            val r = it.next(); val t = (now - r[2]) / 900f
            if (t >= 1f) { it.remove(); continue }
            for (k in 0 until 3) {
                val tt = (t - k * 0.15f).coerceIn(0f, 1f); if (tt <= 0f) continue
                p.color = accent; p.alpha = ((1f - tt) * 200).toInt(); p.strokeWidth = 6f * (1f - tt) + 1f
                p.setShadowLayer(16f, 0f, 0f, accent)
                c.drawCircle(r[0], r[1], 40f + tt * 320f, p)
            }
        }
    }
    fun animating() = ripples.isNotEmpty()
}
