package com.s7rd.launcher.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.ActivityLog
import com.s7rd.launcher.Actions
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

@Composable
private fun PageHeader(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Wordmark(size = 24); Text(title, color = PurpleLight, fontSize = 14.sp) }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
    }
}

/** Network page: connection details, ping, speed test and devices on your Wi-Fi. */
@Composable
fun NetworkScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(Net.info(ctx)) }
    var ping by remember { mutableStateOf<Long?>(null) }
    var speed by remember { mutableStateOf<Double?>(null) }
    var testing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val devices = remember { mutableStateListOf<Net.Device>() }
    var scanning by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { info = Net.info(ctx); ping = withContext(Dispatchers.IO) { Net.latency() }; kotlinx.coroutines.delay(5000) } }
    val inf = rememberInfiniteTransition(label = "net")
    val wave by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "w")

    LazyColumn(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E1A2B), Ink))).systemBarsPadding(),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader("Network", onClose) }
        item {
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(150.dp)) {
                    val c = center
                    for (k in 0 until 3) { val f = (wave + k / 3f) % 1f; drawCircle(Purple.copy(alpha = (1 - f) * 0.6f), size.minDimension / 2 * f, c, style = Stroke(3.dp.toPx())) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(info.type, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(ping?.let { "$it ms" } ?: "no internet", color = if ((ping ?: 999) < 80) Color(0xFF34D399) else Color(0xFFF59E0B), fontSize = 14.sp)
                }
            }
        }
        item {
            S7rdCard("Connection") {
                Row2("This phone", info.ip ?: "-"); Row2("Router", info.gateway ?: "-")
                Row2("DNS", info.dns.take(2).joinToString(", ").ifEmpty { "-" })
                info.down?.let { Row2("Link speed", "↓ ${it / 1000} Mb/s  ↑ ${(info.up ?: 0) / 1000} Mb/s") }
            }
        }
        item {
            S7rdCard("Speed test") {
                if (testing) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Purple)
                speed?.let { Text("%.1f Mb/s download".format(it), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light) }
                Button(enabled = !testing, onClick = {
                    testing = true; progress = 0f
                    scope.launch { speed = withContext(Dispatchers.IO) { Net.downloadMbps { progress = it } }; testing = false; if (speed == null) Actions.toast(ctx, "Speed test failed") }
                }) { Text(if (testing) "Testing…" else "⚡ Test download speed") }
                Text("Downloads about 10 MB from Cloudflare's public test server.", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
            }
        }
        item {
            S7rdCard("Devices on your Wi-Fi") {
                Button(enabled = !scanning && info.type == "Wi-Fi", onClick = {
                    devices.clear(); scanning = true
                    scope.launch {
                        Net.scan(ctx) { d -> scope.launch { if (devices.none { it.ip == d.ip }) { devices += d; devices.sortBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 0 } } } }
                        scanning = false
                    }
                }) { Text(if (scanning) "Scanning…" else "🔍 Find devices") }
                if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = Purple)
                Text("${devices.size} found", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        items(devices, key = { it.ip }) { d ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when { d.isMe -> "📱"; d.isRouter -> "📡"; else -> "💻" }, fontSize = 22.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(when { d.isMe -> "This phone (${d.name})"; d.isRouter -> "Router"; else -> d.name ?: "Device" }, color = Color.White)
                    Text(d.ip, color = PurpleLight, fontSize = 12.sp)
                }
                Text("${d.ms} ms", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun Row2(a: String, b: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(a, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(b, color = Color.White, fontSize = 13.sp)
    }
}

/** My activity: apps you opened from S7R-d, today and this week. Kept only on this phone. */
@Composable
fun ActivityScreen(vm: LauncherViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val byKey = remember(apps) { apps.associateBy { it.key } }
    var log by remember { mutableStateOf(ActivityLog.all(ctx)) }
    val s by vm.settings.collectAsStateWithLifecycle()
    val dayStart = remember { Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis }
    val today = log.filter { it.time >= dayStart }
    val week = log.filter { it.time >= dayStart - 6 * 86_400_000L }
    val top = week.groupingBy { it.key }.eachCount().entries.sortedByDescending { it.value }.take(6)
    val hours = IntArray(24).also { h -> today.forEach { e -> h[Calendar.getInstance().apply { timeInMillis = e.time }.get(Calendar.HOUR_OF_DAY)]++ } }
    val tf = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LazyColumn(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding(),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader("My activity", onClose) }
        item {
            S7rdCard("Today") {
                Text("${today.size} apps opened", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light)
                Canvas(Modifier.fillMaxWidth().height(70.dp).padding(top = 8.dp)) {
                    val mx = (hours.maxOrNull() ?: 1).coerceAtLeast(1); val bw = size.width / 24
                    hours.forEachIndexed { i, v -> val h = size.height * v / mx; drawRect(Purple.copy(alpha = 0.35f + 0.65f * v / mx), Offset(i * bw + 2, size.height - h), androidx.compose.ui.geometry.Size(bw - 4, h)) }
                }
                Row(Modifier.fillMaxWidth()) { listOf("0", "6", "12", "18", "24").forEach { Text(it, color = Color.White.copy(alpha = 0.4f), fontSize = 9.sp, modifier = Modifier.weight(1f)) } }
            }
        }
        if (top.isNotEmpty()) item {
            S7rdCard("Most used this week") {
                val mx = top.first().value.toFloat()
                top.forEach { (k, n) ->
                    val app = byKey[k] ?: return@forEach
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { vm.launch(app) }.padding(vertical = 4.dp)) {
                        AppIconImage(app, s, 32); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) { Text(app.label, color = Color.White, fontSize = 14.sp); UsageBar(n / mx, Modifier.padding(top = 4.dp)) }
                        Text("  $n×", color = PurpleLight, fontSize = 12.sp)
                    }
                }
            }
        }
        item { Text("Timeline", color = Color.White, fontWeight = FontWeight.Bold) }
        items(today.take(80)) { e ->
            val app = byKey[e.key]
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(tf.format(Date(e.time)), color = PurpleLight, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(Purple)); Spacer(Modifier.width(10.dp))
                if (app != null) { AppIconImage(app, s, 26); Spacer(Modifier.width(8.dp)) }
                Text(app?.label ?: e.key.substringBefore('/'), color = Color.White, fontSize = 14.sp)
            }
        }
        if (today.isEmpty()) item { Text("Nothing yet today. Apps you open from S7R-d show up here.", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
        item {
            Text("Only apps opened from S7R-d are listed. This stays on your phone and is never sent anywhere.", color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
            TextButton(onClick = { ActivityLog.clear(ctx); log = emptyList() }) { Text("Clear my activity") }
        }
    }
}
