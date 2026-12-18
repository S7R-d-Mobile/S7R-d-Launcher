package com.s7rd.launcher.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.DeviceCare
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun rememberMeters(): Triple<Float, Float, Float?> {
    val ctx = LocalContext.current
    val v by produceState(Triple(0f, 0f, null as Float?)) {
        while (true) {
            val m = DeviceCare.memory(ctx); val st = DeviceCare.storage()
            value = Triple(m.usedBytes.toFloat() / m.totalBytes.coerceAtLeast(1), st.usedBytes.toFloat() / st.totalBytes.coerceAtLeast(1), com.s7rd.launcher.Meters.cpuLoad())
            delay(2000)
        }
    }
    return v
}

// ───────────────────────── Glass Cards ─────────────────────────
@Composable
fun CardsHome(c: SkinCtx, columns: Int) {
    val now = rememberNow()
    val w = rememberWeather()
    val (ram, sto, _) = rememberMeters()
    val card = Modifier.clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x14FFFFFF))))
        .border(0.8.dp, Color(0x40FFFFFF), RoundedCornerShape(26.dp))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(12.dp))
        Column(card.fillMaxWidth().padding(20.dp)) {
            Text(fmt("HH:mm", now), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Thin)
            Text(fmt("EEEE, d MMMM", now), color = PurpleLight, fontSize = 15.sp)
            if (w != null) Text("${w.emoji}  ${w.tempC}°  ${w.label}", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Battery" to c.battery / 100f, "Memory" to ram, "Storage" to sto).forEach { (l, f) ->
                Column(card.weight(1f).padding(14.dp)) {
                    Text(l, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                    Text("${(f * 100).toInt()}%", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light)
                    UsageBar(f, Modifier.padding(top = 6.dp))
                }
            }
        }
        Box(card.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp)) { AppGrid(c, gridApps(c, columns * 4), columns) }
        Text("All apps", color = Color.White, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.CenterHorizontally).then(card).clickable { c.onOpenDrawer(false) }.padding(horizontal = 26.dp, vertical = 10.dp))
    }
}

// ───────────────────────── Orbit ─────────────────────────
@Composable
fun OrbitHome(c: SkinCtx) {
    val now = rememberNow()
    val apps = gridApps(c, 10).take(10)
    val lite = LocalLite.current || LocalPaused.current
    val spin = if (lite) 0f else rememberInfiniteTransition(label = "orbit").animateFloat(0f, 360f, infiniteRepeatable(tween(60000, easing = LinearEasing)), label = "a").value
    var box by remember { mutableStateOf(IntSize(1, 1)) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Box(Modifier.fillMaxSize().onSizeChanged { box = it }) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(fmt("HH:mm", now), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Light)
            Text(fmt("EEE d MMM", now).uppercase(), color = PurpleLight, fontSize = 12.sp, letterSpacing = 3.sp)
        }
        val cx = box.width / 2f; val cy = box.height * 0.55f
        val r = minOf(box.width, box.height) * 0.36f
        Canvas(Modifier.fillMaxSize()) {
            for (k in 0 until 3) drawCircle(Purple.copy(alpha = 0.18f - k * 0.05f), r * (0.55f + k * 0.45f), Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Purple.copy(alpha = 0.5f), Color.Transparent), Offset(cx, cy), r * 0.5f), r * 0.5f, Offset(cx, cy))
        }
        Box(Modifier.graphicsLayer { translationX = cx - 48 * density; translationY = cy - 48 * density }.size(96.dp).clip(CircleShape).clickable { c.onOpenDrawer(false) }, contentAlignment = Alignment.Center) {
            Text("⚡", fontSize = 54.sp)
        }
        apps.forEachIndexed { i, app ->
            val a = Math.toRadians((spin + i * 360f / apps.size.coerceAtLeast(1)).toDouble())
            val sz = (c.s.iconSize + 8) * density
            Box(Modifier.graphicsLayer { translationX = cx + (r * cos(a)).toFloat() - sz / 2; translationY = cy + (r * sin(a)).toFloat() - sz / 2 }) {
                SkinTile(c, app, false)
            }
        }
        Text("Tap the bolt for all apps", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
    }
}

// ───────────────────────── Minimal Text ─────────────────────────
@Composable
fun MinimalHome(c: SkinCtx) {
    val now = rememberNow()
    val apps = gridApps(c, 9)
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Spacer(Modifier.height(24.dp))
        Text(fmt("HH:mm", now), color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.ExtraLight)
        Text(fmt("EEEE d MMMM", now), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
        Text("${c.battery}%${if (c.charging) " · charging" else ""}", color = Purple, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        apps.take(9).forEach { app ->
            Text(app.label.lowercase(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light,
                modifier = Modifier.fillMaxWidth().clickable { c.onLaunch(app) }.padding(vertical = 7.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("all apps →", color = Purple, fontSize = 18.sp, modifier = Modifier.clickable { c.onOpenDrawer(false) }.padding(vertical = 10.dp))
        Spacer(Modifier.height(16.dp))
    }
}

// ───────────────────────── HUD Cockpit ─────────────────────────
@Composable
fun CockpitHome(c: SkinCtx) {
    val now = rememberNow(1000)
    val (ram, sto, cpu) = rememberMeters()
    val lite = LocalLite.current || LocalPaused.current
    val scan = if (lite) 0.5f else rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "s").value
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val p = Purple; val s = 2.dp.toPx(); val L = 40.dp.toPx()
            // corner brackets
            listOf(Offset(0f, 0f) to Offset(1f, 1f), Offset(size.width, 0f) to Offset(-1f, 1f), Offset(0f, size.height) to Offset(1f, -1f), Offset(size.width, size.height) to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(p, o, Offset(o.x + L * d.x, o.y), s); drawLine(p, o, Offset(o.x, o.y + L * d.y), s)
            }
            // scan line
            val y = size.height * scan
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, p.copy(alpha = 0.35f), Color.Transparent)), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        }
        Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(fmt("HH:mm:ss", now), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light, letterSpacing = 2.sp)
            Text("S7R-d · " + fmt("EEE d MMM", now).uppercase(), color = PurpleLight, fontSize = 11.sp, letterSpacing = 3.sp)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CockpitGauge("PWR", c.battery / 100f); CockpitGauge("RAM", ram); CockpitGauge("DSK", sto); CockpitGauge("CPU", cpu ?: 0f)
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.weight(1f).fillMaxWidth().border(1.dp, Purple.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(vertical = 14.dp)) {
                AppGrid(c, gridApps(c, 12).take(12), 4)
            }
            Spacer(Modifier.height(10.dp))
            Text("[ OPEN ALL APPS ]", color = Purple, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { c.onOpenDrawer(false) }.padding(10.dp))
        }
    }
}

@Composable
private fun CockpitGauge(label: String, f: Float) {
    val a by animateFloatAsState(f.coerceIn(0f, 1f), tween(800), label = label)
    Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = 5.dp.toPx()
            drawArc(Color(0x22FFFFFF), 150f, 240f, false, Offset(s, s), Size(size.width - 2 * s, size.height - 2 * s), style = Stroke(s, cap = StrokeCap.Round))
            drawArc(Purple, 150f, 240f * a, false, Offset(s, s), Size(size.width - 2 * s, size.height - 2 * s), style = Stroke(s, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(a * 100).toInt()}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(label, color = PurpleLight, fontSize = 9.sp, letterSpacing = 1.sp)
        }
    }
}
