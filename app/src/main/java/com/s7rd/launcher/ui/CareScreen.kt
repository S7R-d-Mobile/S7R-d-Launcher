package com.s7rd.launcher.ui

import android.content.Intent
import android.provider.Settings as SysSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.Actions
import com.s7rd.launcher.DeviceCare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/** What the animated run does. Every number shown comes from the phone; the animation only presents it. */
private enum class CareJob(val label: String, val icon: String, val steps: List<String>) {
    Full("Full care", "✦", listOf("Scanning memory", "Closing background apps", "Clearing launcher junk", "Checking battery & heat", "Done")),
    Boost("Speed up", "⚡", listOf("Scanning memory", "Closing background apps", "Done")),
    Clean("Clean up", "🧹", listOf("Finding junk files", "Clearing launcher junk", "Done")),
    Cool("Cool down", "❄", listOf("Reading temperature", "Closing heavy background apps", "Done")),
}

@Composable
fun CareScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val lite = LocalLite.current
    var mem by remember { mutableStateOf(DeviceCare.memory(ctx)) }
    var storage by remember { mutableStateOf(DeviceCare.storage()) }
    var battery by remember { mutableStateOf(DeviceCare.battery(ctx)) }
    var job by remember { mutableStateOf<CareJob?>(null) }
    var step by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<String?>(null) }
    var cpu by remember { mutableStateOf<Float?>(com.s7rd.launcher.Meters.cpuLoad()) }

    LaunchedEffect(Unit) { while (true) { delay(1500); if (job == null) { mem = DeviceCare.memory(ctx); battery = DeviceCare.battery(ctx); cpu = com.s7rd.launcher.Meters.cpuLoad() } } }

    val memF = mem.usedBytes.toFloat() / mem.totalBytes.coerceAtLeast(1)
    val stoF = storage.usedBytes.toFloat() / storage.totalBytes.coerceAtLeast(1)
    val heat = battery.tempC
    // Simple, explainable health score: lower memory and storage pressure and a cool battery score higher.
    val score = (100 - memF * 30 - stoF * 30 - ((heat - 30f).coerceAtLeast(0f) * 2f)).toInt().coerceIn(1, 100)
    val animScore by animateIntAsState(score, tween(900), label = "score")

    fun run(j: CareJob) {
        if (job != null) return
        job = j; step = 0; result = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            var freedRam = 0L; var freedJunk = 0L
            val t0 = battery.tempC
            j.steps.forEachIndexed { i, s ->
                step = i
                when {
                    s.startsWith("Closing") -> freedRam = withContext(Dispatchers.Default) { DeviceCare.boost(ctx) }
                    s.startsWith("Clearing") -> freedJunk = withContext(Dispatchers.IO) { DeviceCare.clean(ctx) }
                }
                if (s != "Done") delay(if (lite) 250 else 900)
            }
            mem = DeviceCare.memory(ctx); storage = DeviceCare.storage(); battery = DeviceCare.battery(ctx)
            result = buildList {
                if (j == CareJob.Full || j == CareJob.Boost || j == CareJob.Cool) add(if (freedRam > 0) "Freed ${DeviceCare.fmt(freedRam)} memory" else "Background apps already tidy")
                if (j == CareJob.Full || j == CareJob.Clean) add("Cleared ${DeviceCare.fmt(freedJunk)} junk")
                if (j == CareJob.Full || j == CareJob.Cool) add("Battery ${battery.tempC.toInt()}°C" + if (t0 >= 40f) " · keep the phone out of the sun and stop charging for a while" else " · temperature normal")
            }.joinToString("\n")
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            job = null
        }
    }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Wordmark(size = 24)
                Text("Device Care", color = PurpleLight, fontSize = 14.sp)
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        }

        // Big animated health orb
        Box(Modifier.size(250.dp).padding(8.dp), contentAlignment = Alignment.Center) {
            CareOrb(running = job != null, score = animScore, lite = lite)
            AnimatedContent(job?.steps?.getOrNull(step) ?: "", transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "step") { st ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (job != null) {
                        Text(job?.icon ?: "", fontSize = 34.sp)
                        Text(st, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
                    } else {
                        Text("$animScore", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black)
                        Text(when { score >= 80 -> "Excellent"; score >= 60 -> "Good"; score >= 40 -> "Needs care"; else -> "Run Full care" },
                            color = PurpleLight, fontSize = 14.sp)
                    }
                }
            }
        }
        job?.let { j -> LinearProgressIndicator(progress = { (step + 1f) / j.steps.size }, modifier = Modifier.fillMaxWidth(0.7f).clip(RoundedCornerShape(4.dp)), color = Purple) }
        result?.let { Text(it, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)) }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Gauge("Memory", memF, "${DeviceCare.fmt(mem.usedBytes)}\nof ${DeviceCare.fmt(mem.totalBytes)}")
            Gauge("Storage", stoF, "${DeviceCare.fmt(storage.usedBytes)}\nof ${DeviceCare.fmt(storage.totalBytes)}")
            Gauge("Battery", battery.percent / 100f, "${battery.percent}%\n${heat.toInt()}°C${if (battery.charging) " ⚡" else ""}")
            Gauge("CPU", cpu ?: 0f, cpu?.let { "${(it * 100).toInt()}%" } ?: "n/a")
        }

        Spacer(Modifier.height(16.dp))
        // Main actions
        val jobs = CareJob.entries
        jobs.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { j ->
                    CareTile(j.icon, j.label, when (j) {
                        CareJob.Full -> "Everything in one tap"; CareJob.Boost -> "Close background apps"
                        CareJob.Clean -> "Clear launcher junk"; CareJob.Cool -> "Lower heat & load"
                    }, highlight = j == CareJob.Full, enabled = job == null, modifier = Modifier.weight(1f)) { run(j) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("More tools", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        val more = listOf(
            Triple("🗂", "Deep clean", { if (!Actions.start(ctx, Actions.deepClean())) Actions.startOrToast(ctx, Actions.storageSettings()) }),
            Triple("🔋", "Battery saver", { Actions.startOrToast(ctx, Intent(SysSettings.ACTION_BATTERY_SAVER_SETTINGS)) }),
            Triple("📊", "Battery usage", { Actions.startOrToast(ctx, Actions.batterySettings()) }),
            Triple("📦", "App manager", { Actions.startOrToast(ctx, Intent(SysSettings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) }),
            Triple("💾", "Storage", { Actions.startOrToast(ctx, Actions.storageSettings()) }),
            Triple("📶", "Data usage", { Actions.startOrToast(ctx, Intent(SysSettings.ACTION_DATA_USAGE_SETTINGS).takeIf { Actions.canHandle(ctx, it) } ?: Intent(SysSettings.ACTION_WIRELESS_SETTINGS)) }),
        )
        more.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (i, l, a) -> CareTile(i, l, null, false, true, Modifier.weight(1f), a) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Speed up closes apps resting in the background (Android lets launchers do this). Clean up clears S7R-d's own junk; Deep clean opens the phone's cleaner for photos, downloads and other apps.",
            color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CareOrb(running: Boolean, score: Int, lite: Boolean) {
    val inf = rememberInfiniteTransition(label = "orb")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(if (running) 1400 else 9000, easing = LinearEasing)), label = "spin")
    val pulse by inf.animateFloat(0.92f, 1.04f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val sweep by animateFloatAsState(score * 3.6f, tween(1000), label = "sweep")
    val hue = when { score >= 80 -> Color(0xFF34D399); score >= 60 -> Purple; score >= 40 -> Color(0xFFF59E0B); else -> Color(0xFFF87171) }
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2
        val c = center
        val p = if (lite) 1f else pulse
        drawCircle(Brush.radialGradient(listOf(hue.copy(alpha = 0.35f), Color.Transparent), c, r * p), r * p, c)
        drawCircle(Color(0x22FFFFFF), r * 0.82f, c, style = Stroke(10.dp.toPx()))
        drawArc(Brush.sweepGradient(listOf(Purple, hue, PurpleLight, Purple), c), -90f, if (running) 360f else sweep, false,
            topLeft = Offset(c.x - r * 0.82f, c.y - r * 0.82f), size = Size(r * 1.64f, r * 1.64f), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
        if (!lite) {
            // Orbiting particles; faster while a job runs
            val n = if (running) 14 else 7
            repeat(n) { i ->
                val a = Math.toRadians((spin + i * 360f / n).toDouble())
                val rr = r * (0.94f - (i % 3) * 0.03f)
                drawCircle(PurpleLight.copy(alpha = 0.4f + 0.6f * (i % 2)), (if (running) 4f else 2.6f).dp.toPx(),
                    Offset(c.x + (rr * cos(a)).toFloat(), c.y + (rr * sin(a)).toFloat()))
            }
        }
        if (running) {
            // Radar sweep
            drawArc(Brush.sweepGradient(listOf(Color.Transparent, hue.copy(alpha = 0.45f)), c), spin - 60f, 60f, true,
                topLeft = Offset(c.x - r * 0.74f, c.y - r * 0.74f), size = Size(r * 1.48f, r * 1.48f))
        }
    }
}

@Composable
private fun Gauge(label: String, f: Float, value: String) {
    val a by animateFloatAsState(f.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing), label = label)
    val col = when { a > 0.85f -> Color(0xFFF87171); a > 0.65f -> Color(0xFFF59E0B); else -> Purple }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val s = 6.dp.toPx()
                drawArc(Color(0x22FFFFFF), 135f, 270f, false, Offset(s, s), Size(size.width - 2 * s, size.height - 2 * s), style = Stroke(s, cap = StrokeCap.Round))
                drawArc(col, 135f, 270f * a, false, Offset(s, s), Size(size.width - 2 * s, size.height - 2 * s), style = Stroke(s, cap = StrokeCap.Round))
            }
            Text("${(a * 100).toInt()}%", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = Color.White, fontSize = 12.sp)
        Text(value, color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp)
    }
}

@Composable
private fun CareTile(icon: String, title: String, sub: String?, highlight: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (highlight) Brush.linearGradient(listOf(Purple, Color(0xFF6D28D9))) else Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x14FFFFFF)))
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(bg).clickable(enabled = enabled, onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, fontSize = 24.sp)
        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        sub?.let { Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, textAlign = TextAlign.Center) }
    }
}
