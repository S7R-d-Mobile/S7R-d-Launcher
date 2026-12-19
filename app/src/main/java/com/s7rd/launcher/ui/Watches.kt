package com.s7rd.launcher.ui

import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.animation.core.*
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.ClockStyle
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original S7R-d watch faces, inspired by classic watch types (dress, ceramic, racing chronograph, diver, pilot).
 * No brand names, logos or copied dial designs.
 */
val WATCH_STYLES = setOf(ClockStyle.Crown, ClockStyle.Ceramic, ClockStyle.Racing, ClockStyle.Diver, ClockStyle.Pilot)

/** Milliseconds since midnight, refreshed smoothly (sweeping second hand) unless Lite mode is on. */
@Composable
internal fun rememberMillis(): Long {
    val smooth = !LocalLite.current && !LocalPaused.current
    var ms by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(smooth) { while (true) { ms = nowMs(); delay(if (smooth) 125L else 1000L - System.currentTimeMillis() % 1000L) } }
    return ms
}
private fun nowMs(): Long { val c = Calendar.getInstance(); return ((c.get(Calendar.HOUR_OF_DAY) * 60L + c.get(Calendar.MINUTE)) * 60 + c.get(Calendar.SECOND)) * 1000 + c.get(Calendar.MILLISECOND) }

private val Gold = Color(0xFFD4AF37); private val GoldDark = Color(0xFF8A6D1E); private val Lume = Color(0xFFB6FFD1)

@Composable
fun WatchFace(style: ClockStyle, size: Dp, modifier: Modifier = Modifier) {
    val ms = rememberMillis()
    val accent = Purple
    val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2; val c = center
        val sec = (ms % 60_000) / 1000f
        val min = (ms % 3_600_000) / 60_000f
        val hr = (ms % 43_200_000) / 3_600_000f
        when (style) {
            ClockStyle.Crown -> crown(c, r, hr, min, sec, day, accent)
            ClockStyle.Ceramic -> ceramic(c, r, hr, min, sec, accent)
            ClockStyle.Racing -> racing(c, r, hr, min, sec, ms, accent)
            ClockStyle.Diver -> diver(c, r, hr, min, sec, day, accent)
            else -> pilot(c, r, hr, min, sec, accent)
        }
    }
}

private fun DrawScope.at(c: Offset, a: Float, d: Float) = Offset(c.x + cos(a) * d, c.y + sin(a) * d)
private fun rad(deg: Float) = Math.toRadians(deg - 90.0).toFloat()
private fun DrawScope.hand(c: Offset, deg: Float, len: Float, w: Float, col: Color, tail: Float = 0f) {
    val a = rad(deg); drawLine(col, at(c, a, -tail), at(c, a, len), strokeWidth = w, cap = StrokeCap.Round)
}
private fun DrawScope.sword(c: Offset, deg: Float, len: Float, w: Float, fill: Color, edge: Color) {
    rotate(deg, c) {
        val p = Path().apply { moveTo(c.x, c.y - len); lineTo(c.x + w / 2, c.y - len * 0.2f); lineTo(c.x, c.y + w); lineTo(c.x - w / 2, c.y - len * 0.2f); close() }
        drawPath(p, fill); drawPath(p, edge, style = Stroke(w * 0.12f))
    }
}
private fun DrawScope.text(s: String, p: Offset, px: Float, col: Color, bold: Boolean = true, mono: Boolean = false) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = col.toArgb(); textSize = px; textAlign = Paint.Align.CENTER
        typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    drawContext.canvas.nativeCanvas.drawText(s, p.x, p.y + px * 0.35f, paint)
}

/** Dress watch: fluted gold bezel, deep dial, baton indices, cyclops date window. */
private fun DrawScope.crown(c: Offset, r: Float, hr: Float, min: Float, sec: Float, day: Int, accent: Color) {
    for (i in 0 until 72) { val a = rad(i * 5f); drawLine(if (i % 2 == 0) Gold else GoldDark, at(c, a, r * 0.86f), at(c, a, r), strokeWidth = r * 0.06f) }
    drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.55f).compositeOver(Color(0xFF0B1530)), Color(0xFF050A18)), c, r * 0.86f), r * 0.86f, c)
    drawCircle(Gold, r * 0.86f, c, style = Stroke(r * 0.02f))
    for (i in 0 until 60) { val a = rad(i * 6f); drawLine(Color.White.copy(alpha = 0.5f), at(c, a, r * 0.78f), at(c, a, r * 0.82f), strokeWidth = r * 0.008f) }
    for (i in 0 until 12) {
        if (i == 3) continue
        val a = rad(i * 30f)
        if (i == 0) { val p = Path().apply { val t = at(c, a, r * 0.78f); moveTo(t.x, t.y); val l = at(c, rad(-4f), r * 0.6f); lineTo(l.x, l.y); val rr = at(c, rad(4f), r * 0.6f); lineTo(rr.x, rr.y); close() }; drawPath(p, Gold) }
        else drawLine(Gold, at(c, a, r * 0.62f), at(c, a, r * 0.77f), strokeWidth = r * 0.055f, cap = StrokeCap.Round)
    }
    val dw = at(c, rad(90f), r * 0.66f)
    drawRoundRect(Color.White, Offset(dw.x - r * 0.12f, dw.y - r * 0.09f), Size(r * 0.24f, r * 0.18f), CornerRadius(r * 0.02f))
    drawRoundRect(Gold, Offset(dw.x - r * 0.12f, dw.y - r * 0.09f), Size(r * 0.24f, r * 0.18f), CornerRadius(r * 0.02f), style = Stroke(r * 0.015f))
    text("$day", dw, r * 0.15f, Color.Black)
    text("S7R-d", at(c, rad(0f), r * 0.38f), r * 0.1f, Gold)
    text("BUILT DIFFERENT", at(c, rad(180f), r * 0.32f), r * 0.055f, Color.White.copy(alpha = 0.7f), bold = false)
    hand(c, hr * 30f, r * 0.45f, r * 0.07f, Gold); hand(c, min * 6f, r * 0.7f, r * 0.05f, Gold)
    hand(c, sec * 6f, r * 0.78f, r * 0.015f, Gold, tail = r * 0.2f)
    drawCircle(Gold, r * 0.05f, c)
}

/** Ceramic: glossy black, no numerals, a ring of small dots, slim hands, a single accent dot. */
private fun DrawScope.ceramic(c: Offset, r: Float, hr: Float, min: Float, sec: Float, accent: Color) {
    drawCircle(Brush.linearGradient(listOf(Color(0xFF2A2A2E), Color(0xFF050505)), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r, c)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), at(c, rad(-40f), r * 0.5f), r * 0.6f), r * 0.6f, at(c, rad(-40f), r * 0.5f))
    drawCircle(Color(0xFF3A3A40), r, c, style = Stroke(r * 0.03f))
    for (i in 0 until 12) drawCircle(if (i == 0) accent else Color.White.copy(alpha = 0.85f), r * if (i % 3 == 0) 0.035f else 0.022f, at(c, rad(i * 30f), r * 0.82f))
    text("S7R-d", at(c, rad(0f), r * 0.42f), r * 0.09f, Color.White.copy(alpha = 0.9f), bold = false)
    hand(c, hr * 30f, r * 0.5f, r * 0.035f, Color.White); hand(c, min * 6f, r * 0.75f, r * 0.025f, Color.White)
    hand(c, sec * 6f, r * 0.8f, r * 0.01f, accent, tail = r * 0.15f)
    drawCircle(accent, r * 0.03f, c)
}

/** Racing chronograph: tachymeter ring, red accents, three sub-dials, carbon dial. */
private fun DrawScope.racing(c: Offset, r: Float, hr: Float, min: Float, sec: Float, ms: Long, accent: Color) {
    val red = Color(0xFFE11D2A)
    drawCircle(Color(0xFF111111), r, c)
    for (i in 0 until 60) { val a = rad(i * 6f); drawLine(Color.White.copy(alpha = if (i % 5 == 0) 0.9f else 0.35f), at(c, a, r * 0.86f), at(c, a, r * if (i % 5 == 0) 0.97f else 0.93f), strokeWidth = r * 0.012f) }
    listOf(60, 80, 100, 120, 150, 200, 300, 500).forEach { v -> text("$v", at(c, rad(3600f / v * 6f), r * 0.78f), r * 0.055f, red) }
    val dialR = r * 0.72f
    for (yy in 0 until 14) for (xx in 0 until 14) {
        val o = Offset(c.x - dialR + xx * dialR / 7f, c.y - dialR + yy * dialR / 7f)
        if ((o - c).getDistance() < dialR * 0.95f) drawRect(if ((xx + yy) % 2 == 0) Color(0xFF1C1C1C) else Color(0xFF151515), o, Size(dialR / 7f, dialR / 7f))
    }
    drawCircle(red, dialR, c, style = Stroke(r * 0.015f))
    fun sub(deg: Float, label: String, v: Float, max: Float) {
        val sc = at(c, rad(deg), r * 0.38f); val sr = r * 0.17f
        drawCircle(Color(0xFF0A0A0A), sr, sc); drawCircle(Color.White.copy(alpha = 0.5f), sr, sc, style = Stroke(r * 0.008f))
        for (i in 0 until 12) { val a = rad(i * 30f); drawLine(Color.White.copy(alpha = 0.6f), at(sc, a, sr * 0.75f), at(sc, a, sr * 0.95f), strokeWidth = r * 0.008f) }
        hand(sc, v / max * 360f, sr * 0.85f, r * 0.015f, red)
        text(label, Offset(sc.x, sc.y + sr * 0.45f), r * 0.045f, Color.White.copy(alpha = 0.7f))
    }
    sub(270f, "SEC", sec, 60f); sub(90f, "MIN", min, 60f); sub(180f, "HR", hr, 12f)
    text("S7R-d", at(c, rad(0f), r * 0.42f), r * 0.1f, Color.White)
    text("RACING", at(c, rad(0f), r * 0.28f), r * 0.055f, red)
    hand(c, hr * 30f, r * 0.45f, r * 0.06f, Color.White); hand(c, min * 6f, r * 0.68f, r * 0.045f, Color.White)
    hand(c, (ms % 60_000) / 1000f * 6f, r * 0.85f, r * 0.012f, red, tail = r * 0.18f)
    drawCircle(red, r * 0.04f, c)
}

/** Diver: unidirectional bezel with lume pip, big luminous markers, mercedes-free sword hands. */
private fun DrawScope.diver(c: Offset, r: Float, hr: Float, min: Float, sec: Float, day: Int, accent: Color) {
    drawCircle(Color(0xFF0A0F14), r, c)
    drawCircle(accent.copy(alpha = 0.9f).compositeOver(Color.Black), r, c, style = Stroke(r * 0.16f))
    for (i in 0 until 60) { val a = rad(i * 6f); if (i < 15 || i % 5 == 0) drawLine(Color.White.copy(alpha = 0.85f), at(c, a, r * 0.86f), at(c, a, r * if (i % 5 == 0) 0.96f else 0.92f), strokeWidth = r * if (i % 5 == 0) 0.02f else 0.01f) }
    listOf(10, 20, 30, 40, 50).forEach { v -> text("$v", at(c, rad(v * 6f), r * 0.91f), r * 0.07f, Color.White) }
    drawCircle(Lume, r * 0.04f, at(c, rad(0f), r * 0.91f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFF0F2537), Color(0xFF03080D)), c, r * 0.8f), r * 0.8f, c)
    for (i in 0 until 12) {
        val p = at(c, rad(i * 30f), r * 0.66f)
        when { i == 3 -> {}; i % 3 == 0 -> drawRoundRect(Lume, Offset(p.x - r * 0.04f, p.y - r * 0.09f), Size(r * 0.08f, r * 0.18f), CornerRadius(r * 0.02f)); else -> drawCircle(Lume, r * 0.05f, p) }
    }
    val dw = at(c, rad(90f), r * 0.6f)
    drawRect(Color.White, Offset(dw.x - r * 0.09f, dw.y - r * 0.08f), Size(r * 0.18f, r * 0.16f)); text("$day", dw, r * 0.12f, Color.Black)
    text("S7R-d", at(c, rad(0f), r * 0.36f), r * 0.09f, Color.White)
    text("300m · DIVER", at(c, rad(180f), r * 0.3f), r * 0.05f, accent)
    sword(c, hr * 30f, r * 0.45f, r * 0.1f, Lume, Color.White); sword(c, min * 6f, r * 0.68f, r * 0.08f, Lume, Color.White)
    hand(c, sec * 6f, r * 0.75f, r * 0.012f, Color(0xFFFF5A36), tail = r * 0.18f)
    drawCircle(Color(0xFFFF5A36), r * 0.05f, at(c, rad(sec * 6f), r * 0.55f), style = Stroke(r * 0.015f))
    drawCircle(Color.White, r * 0.03f, c)
}

/** Pilot: matte black, large Arabic numerals, triangle at 12, high-contrast hands. */
private fun DrawScope.pilot(c: Offset, r: Float, hr: Float, min: Float, sec: Float, accent: Color) {
    drawCircle(Color(0xFF151618), r, c); drawCircle(Color(0xFF444444), r, c, style = Stroke(r * 0.04f))
    for (i in 0 until 60) { val a = rad(i * 6f); drawLine(Color.White, at(c, a, r * if (i % 5 == 0) 0.82f else 0.87f), at(c, a, r * 0.93f), strokeWidth = r * if (i % 5 == 0) 0.02f else 0.008f) }
    for (i in 1..11) text("$i", at(c, rad(i * 30f), r * 0.68f), r * 0.16f, Color.White, mono = true)
    val t = Path().apply { val a = at(c, rad(0f), r * 0.6f); moveTo(a.x, a.y); lineTo(a.x - r * 0.09f, a.y - r * 0.2f); lineTo(a.x + r * 0.09f, a.y - r * 0.2f); close() }
    drawPath(t, Color.White); drawCircle(accent, r * 0.02f, at(c, rad(0f), r * 0.75f))
    text("S7R-d PILOT", at(c, rad(180f), r * 0.34f), r * 0.06f, Color.White.copy(alpha = 0.7f))
    sword(c, hr * 30f, r * 0.42f, r * 0.09f, Color.White, Color.Black); sword(c, min * 6f, r * 0.7f, r * 0.07f, Color.White, Color.Black)
    hand(c, sec * 6f, r * 0.82f, r * 0.012f, accent, tail = r * 0.2f)
    drawCircle(accent, r * 0.035f, c)
}

/** Digital "flip" clock: split cards with a hinge line. */
@Composable
fun FlipClock(h: String, m: String, size: Float) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(h, m).forEachIndexed { i, v ->
            if (i == 1) Text(":", color = Purple, fontSize = (size * 0.8f).sp, fontWeight = FontWeight.Black)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                v.forEach { ch ->
                    Box(Modifier.width((size * 0.75f).dp).height((size * 1.1f).dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.matchParentSize()) {
                            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2A2633), Color(0xFF15121C))), cornerRadius = CornerRadius(12f))
                            drawLine(Color.Black, Offset(0f, this.size.height / 2), Offset(this.size.width, this.size.height / 2), strokeWidth = 3f)
                        }
                        Text("$ch", color = Color.White, fontSize = (size * 0.85f).sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Digital "segment" clock: LCD-style monospaced digits with faint unlit segments behind. */
@Composable
fun SegmentClock(time: String, size: Float) {
    Box {
        Text(time.map { if (it.isDigit()) '8' else it }.joinToString(""), color = Purple.copy(alpha = 0.12f), fontSize = size.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Text(time, color = Purple, fontSize = size.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Purple, blurRadius = 20f)))
    }
}

/** 3D analog / digital clocks (shared renderer with the live wallpaper). */
@Composable
fun Clock3DView(analog: Boolean, height: Dp, seconds: Boolean, modifier: Modifier = Modifier) {
    rememberMillis()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val accent = Purple.toArgb()
    val lite = LocalLite.current || LocalPaused.current
    val swayAnim by rememberInfiniteTransition(label = "sway").animateFloat(0f, 6.283f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "s")
    val sway = if (lite) 0.8f else swayAnim
    Canvas(modifier.fillMaxWidth().height(height)) {
        drawIntoCanvas { cv ->
            val wall = System.currentTimeMillis()
            if (analog) com.s7rd.launcher.Clock3D.analog(cv.nativeCanvas, size.width / 2, size.height / 2, size.height * 0.42f, wall, accent, sway)
            else com.s7rd.launcher.Clock3D.digital(cv.nativeCanvas, size.width / 2, size.height * 0.62f, size.width * if (seconds) 0.17f else 0.24f, wall, accent, sway, is24, seconds)
        }
    }
}
