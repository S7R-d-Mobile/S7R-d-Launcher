package com.s7rd.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.Settings
import com.s7rd.launcher.Weather
import com.s7rd.launcher.WeatherNow
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything a look-mode home screen needs from HomePage. */
class SkinCtx(
    val vm: LauncherViewModel,
    val s: Settings,
    val home: List<AppEntry>,
    val dock: List<AppEntry>,
    val battery: Int,
    val charging: Boolean,
    val onLaunch: (AppEntry) -> Unit,
    val onOpenDrawer: (Boolean) -> Unit,
    val onOpenSettings: () -> Unit,
    val voice: () -> Unit,
)

@Composable
fun rememberNow(stepMs: Long = 15_000): Date {
    val now by produceState(Date()) { while (true) { value = Date(); delay(stepMs - System.currentTimeMillis() % stepMs) } }
    return now
}

@Composable
internal fun rememberWeather(): WeatherNow? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val s by produceState<WeatherNow?>(null) { while (true) { value = Weather.now(ctx); delay(20 * 60_000L) } }
    return s
}

internal fun fmt(p: String, d: Date) = SimpleDateFormat(p, Locale.getDefault()).format(d)

/** The apps a skin shows on its main grid: your home apps, or (if none yet) your first apps. */
@Composable
internal fun gridApps(c: SkinCtx, max: Int): List<AppEntry> {
    val all by c.vm.apps.collectAsStateWithLifecycle()
    return c.home.ifEmpty { all.take(max) }
}

@Composable
internal fun SkinTile(c: SkinCtx, app: AppEntry, label: Boolean, labelColor: Color = Color.White) {
    AppTile(app, c.s, label, { c.onLaunch(app) }, labelColor = labelColor, vm = c.vm) { close ->
        DropdownMenuItem(text = { Text(if (c.vm.onHome(app)) "Remove from home" else "Add to home") }, onClick = { close(); c.vm.toggleHome(app) })
        DropdownMenuItem(text = { Text(if (c.vm.inDock(app)) "Remove from dock" else "Add to dock") },
            enabled = c.vm.inDock(app) || !c.vm.dockFull(), onClick = { close(); c.vm.toggleDock(app) })
        DropdownMenuItem(text = { Text("App info") }, onClick = { close(); c.vm.repo.openAppInfo(app) })
    }
}

@Composable
internal fun AppGrid(c: SkinCtx, apps: List<AppEntry>, columns: Int, modifier: Modifier = Modifier, rowGap: Int = 14) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(rowGap.dp)) {
        apps.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SkinTile(c, app, c.s.showLabels) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

internal val Frost = Color(0x40FFFFFF)
internal val FrostEdge = Color(0x33FFFFFF)

// ───────────────────────── iPhone-style ─────────────────────────
@Composable
fun GlassHome(c: SkinCtx, columns: Int) {
    val now = rememberNow()
    val w = rememberWeather()
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(
                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Frost)
                    .border(0.5.dp, FrostEdge, RoundedCornerShape(24.dp)).padding(16.dp),
            ) {
                Text(fmt("EEEE", now).uppercase(), color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(fmt("d", now), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.weight(1f))
                Text(fmt("h:mm", now), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(fmt("MMMM", now), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
            Column(
                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xAA3B82F6), Color(0x882563EB))))
                    .border(0.5.dp, FrostEdge, RoundedCornerShape(24.dp)).padding(16.dp),
            ) {
                if (w != null) {
                    Text("Weather", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${w.tempC}°", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
                    Spacer(Modifier.weight(1f))
                    Text("${w.emoji} ${w.label}", color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("H:${w.hiC}°  L:${w.loC}°", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                } else {
                    Text("Battery", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${c.battery}%", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
                    Spacer(Modifier.weight(1f))
                    UsageBar(c.battery / 100f)
                    Text(if (c.charging) "Charging" else "On battery", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        AppGrid(c, gridApps(c, columns * 5), columns, Modifier.weight(1f))
        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp)).background(Frost)
                .clickable { c.onOpenDrawer(true) }.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Text("🔍  Search", color = Color.White, fontSize = 13.sp) }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(32.dp)).background(Frost)
                .border(0.5.dp, FrostEdge, RoundedCornerShape(32.dp)).padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (c.dock.isEmpty()) Text("Long-press an app > Add to dock", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
            c.dock.take(4).forEach { SkinTile(c, it, false) }
        }
    }
}

// ───────────────────────── Android-style ─────────────────────────
@Composable
fun PureHome(c: SkinCtx, columns: Int) {
    val now = rememberNow()
    val w = rememberWeather()
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(28.dp))
        Text(fmt("EEE, MMM d", now), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Normal)
        if (w != null) Text("${w.emoji}  ${w.tempC}°C  ·  ${w.label}", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        else Text("🔋 ${c.battery}%${if (c.charging) " · Charging" else ""}", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.weight(1f))
        AppGrid(c, c.home.take(columns * 4), columns, Modifier.padding(bottom = 18.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (c.dock.isEmpty()) Text("Long-press an app > Add to dock", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
            c.dock.take(5).forEach { SkinTile(c, it, false) }
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xE6F1EAFB))
                .clickable { c.onOpenDrawer(true) }.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Purple), contentAlignment = Alignment.Center) { Text("S", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp) }
            Text("  Search", color = Color(0xFF4A4458), fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("🎙", fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { c.voice() }.padding(4.dp))
        }
    }
}

// ───────────────────────── Windows-style desktop ─────────────────────────
private val Bar = Color(0xE61B1726)
private val Panel = Color(0xF2221C30)

@Composable
fun DeskHome(c: SkinCtx) {
    val now = rememberNow()
    var start by remember { mutableStateOf(false) }
    val recents by c.vm.recents.collectAsStateWithLifecycle()
    val apps by c.vm.apps.collectAsStateWithLifecycle()
    val desktop = c.home.ifEmpty { apps.take(10) }
    Box(Modifier.fillMaxSize()) {
        // Desktop icons in columns, top-left first, like a PC desktop.
        Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 70.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33000000)).padding(12.dp)) {
                    Text(fmt("HH:mm", now), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
                    Text(fmt("EEEE, d MMMM", now), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                desktop.chunked(5).take(3).forEach { col ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { col.forEach { SkinTile(c, it, true) } }
                }
            }
        }
        AnimatedVisibility(
            visible = start, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 66.dp),
            enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel)
                    .border(0.5.dp, FrostEdge, RoundedCornerShape(14.dp)).padding(16.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x22FFFFFF))
                        .clickable { start = false; c.onOpenDrawer(true) }.padding(horizontal = 14.dp, vertical = 10.dp),
                ) { Text("🔍  Search for apps, settings and the web", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp) }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp)) {
                    Text("Pinned", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("All apps ›", color = PurpleLight, fontSize = 13.sp, modifier = Modifier.clickable { start = false; c.onOpenDrawer(false) })
                }
                val pinned = (c.dock + c.home).distinctBy { it.key }.ifEmpty { apps.take(12) }.take(12)
                AppGrid(c, pinned, 6, rowGap = 8)
                Text("Recommended", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
                recents.take(4).chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { start = false; c.onLaunch(app) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIconImage(app, c.s, 30)
                                Text("  ${app.label}", color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (recents.isEmpty()) Text("Apps you open will show here.", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Purple), contentAlignment = Alignment.Center) { Text("S7", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
                    Text("  S7R-d", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("⚙", color = Color.White, fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { start = false; c.onOpenSettings() }.padding(6.dp))
                }
            }
        }
        // Taskbar
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 6.dp).height(56.dp)
                .clip(RoundedCornerShape(12.dp)).background(Bar).border(0.5.dp, FrostEdge, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(if (start) Color(0x33FFFFFF) else Color.Transparent).clickable { start = !start },
                    contentAlignment = Alignment.Center,
                ) { Text("⚡", fontSize = 22.sp, color = Purple) }
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).clickable { c.onOpenDrawer(true) }, contentAlignment = Alignment.Center) { Text("🔍", fontSize = 18.sp) }
                c.dock.take(4).forEach { app ->
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).clickable { c.onLaunch(app) }, contentAlignment = Alignment.Center) { AppIconImage(app, c.s, 30) }
                }
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 4.dp)) {
                Text(fmt("HH:mm", now), color = Color.White, fontSize = 12.sp)
                Text("🔋${c.battery}%  " + fmt("dd/MM", now), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
            }
        }
    }
}
