package com.s7rd.launcher.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Widgets stack (feed shows all; home shows those marked "home"). */
@Composable
fun WidgetStack(vm: LauncherViewModel, homeOnly: Boolean, onLaunch: (AppEntry) -> Unit, onAdd: (() -> Unit)?, modifier: Modifier = Modifier) {
    val slots by Widgets.slots.collectAsStateWithLifecycle()
    val shown = slots.filter { !homeOnly || it.home }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        shown.forEach { slot -> WidgetFrame(vm, slot, onLaunch) }
        if (onAdd != null) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, Purple.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .clickable { onAdd() }.padding(14.dp),
            horizontalArrangement = Arrangement.Center,
        ) { Text("＋  Add widget", color = PurpleLight, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun WidgetFrame(vm: LauncherViewModel, slot: WidgetSlot, onLaunch: (AppEntry) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().height(slot.heightDp.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0x332A1D45), Color(0x22161224))))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp)),
    ) {
        if (slot.id.startsWith("aw:")) AppWidget(slot) else BuiltIn(vm, slot, onLaunch)
        // Small handle: resize / move / remove
        Text("⋯", color = Color.White.copy(alpha = 0.8f), fontSize = 18.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape).background(Color(0x55000000)).clickable { menu = true }.padding(horizontal = 8.dp, vertical = 0.dp))
        Box(Modifier.align(Alignment.TopEnd)) {
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Taller") }, onClick = { Widgets.resize(slot, 40) })
                DropdownMenuItem(text = { Text("Shorter") }, onClick = { Widgets.resize(slot, -40) })
                DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; Widgets.move(slot, -1) })
                DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; Widgets.move(slot, 1) })
                DropdownMenuItem(text = { Text(if (slot.home) "Show only on feed" else "Also show on home") }, onClick = { menu = false; Widgets.toggleHome(slot) })
                DropdownMenuItem(text = { Text("Remove", color = Color(0xFFFF8A8A)) }, onClick = { menu = false; Widgets.remove(slot) })
            }
        }
    }
}

@Composable
private fun AppWidget(slot: WidgetSlot) {
    val id = slot.id.removePrefix("aw:").toIntOrNull() ?: return
    val info = remember(id) { Widgets.info(id) }
    if (info == null) { Text("Widget not available (app removed?)", color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(16.dp)); return }
    BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
        val w = maxWidth.value.toInt(); val h = maxHeight.value.toInt()
        AndroidView(
            factory = { c -> Widgets.host.createView(c, id, info).apply { setAppWidget(id, info) } },
            update = { v -> runCatching { v.updateAppWidgetOptions(Widgets.sizeOptions(w, h)) } },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun BuiltIn(vm: LauncherViewModel, slot: WidgetSlot, onLaunch: (AppEntry) -> Unit) {
    val ctx = LocalContext.current
    val kind = runCatching { S7Widget.valueOf(slot.id.removePrefix("s7:")) }.getOrNull() ?: return
    val now by produceState(Date()) { while (true) { value = Date(); kotlinx.coroutines.delay(1000) } }
    Box(Modifier.fillMaxSize().padding(16.dp)) {
        when (kind) {
            S7Widget.Clock -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Light)
                    Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now), color = PurpleLight, fontSize = 13.sp)
                }
                Text(SimpleDateFormat("ss", Locale.getDefault()).format(now), color = Purple, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            S7Widget.System -> {
                var mem by remember { mutableStateOf(DeviceCare.memory(ctx)) }
                var sto by remember { mutableStateOf(DeviceCare.storage()) }
                var bat by remember { mutableStateOf(DeviceCare.battery(ctx)) }
                LaunchedEffect(Unit) { while (true) { mem = DeviceCare.memory(ctx); sto = DeviceCare.storage(); bat = DeviceCare.battery(ctx); kotlinx.coroutines.delay(5000) } }
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                    Meter("Battery", bat.percent / 100f, "${bat.percent}%${if (bat.charging) " ⚡" else ""}")
                    Meter("RAM", mem.usedBytes.toFloat() / mem.totalBytes.coerceAtLeast(1), DeviceCare.fmt(mem.usedBytes))
                    Meter("Storage", sto.usedBytes.toFloat() / sto.totalBytes.coerceAtLeast(1), DeviceCare.fmt(sto.totalBytes - sto.usedBytes) + " free")
                }
            }
            S7Widget.Weather -> {
                val w by produceState<WeatherNow?>(null) { value = Weather.now(ctx) }
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Text(w?.emoji ?: "⛅", fontSize = 46.sp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(w?.let { "${it.tempC}°" } ?: "--°", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Light)
                        Text(w?.let { "${it.label} · H ${it.hiC}° L ${it.loC}°" } ?: "Allow location in Settings › Home screen › Weather", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                }
            }
            S7Widget.QuickApps -> {
                val counts by vm.counts.collectAsStateWithLifecycle()
                val apps by vm.apps.collectAsStateWithLifecycle()
                val s by vm.settings.collectAsStateWithLifecycle()
                val top = apps.sortedByDescending { counts[it.key] ?: 0 }.take(4)
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    top.forEach { a -> AppTile(a, s.copy(iconSize = 46), true, { onLaunch(a) }) {} }
                }
            }
            S7Widget.Search -> {
                val commands = LocalCommands.current
                Row(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Color(0x22FFFFFF)).clickable { commands.runText("") }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Wordmark(size = 15); Text("  Search or say a command", color = Color.White.copy(alpha = 0.6f), modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Text("🎙", fontSize = 18.sp, modifier = Modifier.clip(CircleShape).clickable { commands.voice() }.padding(4.dp))
                }
            }
        }
    }
}

@Composable
private fun Meter(label: String, f: Float, value: String) {
    Column {
        Row { Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, modifier = Modifier.weight(1f)); Text(value, color = Color.White, fontSize = 12.sp) }
        UsageBar(f.coerceIn(0f, 1f), Modifier.padding(top = 3.dp))
    }
}

/** Widget picker: S7R-d widgets plus every widget offered by installed apps. */
@Composable
fun WidgetPicker(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    var home by remember { mutableStateOf(false) }
    var pendingId by remember { mutableStateOf(-1) }
    var query by remember { mutableStateOf("") }
    val providers = remember { Widgets.providers(ctx) }
    fun finish(id: Int) { Widgets.addApp(id, home); onClose() }
    val configure = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) finish(pendingId) else { Widgets.cancel(pendingId); Actions.toast(ctx, "Widget setup cancelled") }
    }
    fun configureOrFinish(id: Int) {
        val info = Widgets.info(id) ?: return finish(id)
        val cfg = info.configure ?: return finish(id)
        runCatching { configure.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(cfg).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)) }
            .onFailure {
                // Some apps keep their setup screen private: let Android open it for us.
                (ctx as? android.app.Activity)?.let { a -> runCatching { Widgets.host.startAppWidgetConfigureActivityForResult(a, id, 0, 0x5735, null) } }
                finish(id)
            }
    }
    val bind = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) configureOrFinish(pendingId) else { Widgets.cancel(pendingId); Actions.toast(ctx, "Widget not allowed") }
    }
    fun pick(p: AppWidgetProviderInfo) {
        val id = Widgets.allocate(); pendingId = id
        if (Widgets.tryBind(id, p)) configureOrFinish(id)
        else bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, p.profile))
    }
    androidx.activity.compose.BackHandler { onClose() }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Color(0xFF0B0811)))).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 28.sp, modifier = Modifier.clip(CircleShape).clickable { onClose() }.padding(horizontal = 10.dp))
            Wordmark(size = 18); Text("  Widgets", color = PurpleLight, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (home) "Home ✓" else "Feed", color = Color.White, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (home) Purple else Color(0x22FFFFFF)).clickable { home = !home }.padding(horizontal = 12.dp, vertical = 6.dp))
        }
        CompactSearch(query, { query = it }, "Search widgets", Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("S7R-d widgets", color = PurpleLight, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            items(S7Widget.entries.filter { query.isBlank() || it.label.contains(query, true) }) { w ->
                PickRow(null, w.label, w.blurb) { Widgets.addS7(w, home); onClose() }
            }
            val groups = providers.filter { query.isBlank() || it.loadLabel(ctx.packageManager).contains(query, true) || appName(ctx, it).contains(query, true) }.groupBy { appName(ctx, it) }
            item { Text("App widgets (${providers.size})", color = PurpleLight, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            if (providers.isEmpty()) item { Text("No app widgets found.", color = Color.White.copy(alpha = 0.6f)) }
            groups.forEach { (app, list) ->
                item { Text(app, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                items(list) { p ->
                    val img = remember(p) { runCatching { (p.loadPreviewImage(ctx, 0) ?: p.loadIcon(ctx, 0))?.toBitmap(360, 200)?.asImageBitmap() }.getOrNull() }
                    val cells = "${((p.minWidth / density + 30) / 70).toInt().coerceAtLeast(1)}×${((p.minHeight / density + 30) / 70).toInt().coerceAtLeast(1)}"
                    PickRow(img, p.loadLabel(ctx.packageManager), cells) { pick(p) }
                }
            }
        }
    }
}

private fun appName(ctx: android.content.Context, p: AppWidgetProviderInfo) =
    runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p.provider.packageName, 0)).toString() }.getOrDefault(p.provider.packageName)

@Composable
private fun PickRow(img: androidx.compose.ui.graphics.ImageBitmap?, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x14FFFFFF)).clickable { onClick() }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 92.dp, height = 56.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Purple.copy(alpha = 0.4f), PurpleDeep.copy(alpha = 0.4f)))), contentAlignment = Alignment.Center) {
            if (img != null) Image(img, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp)) else Text("⚡", fontSize = 24.sp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
        }
        Text("＋", color = PurpleLight, fontSize = 20.sp)
    }
}
