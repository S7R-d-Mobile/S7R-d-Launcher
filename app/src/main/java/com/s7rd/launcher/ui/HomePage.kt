package com.s7rd.launcher.ui


import androidx.compose.foundation.shape.CircleShape

import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.Actions
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.DeviceCare
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.GestureAction
import com.s7rd.launcher.WallpaperChanger
import com.s7rd.launcher.Torch
import com.s7rd.launcher.DockStyle
import com.s7rd.launcher.Weather
import com.s7rd.launcher.WeatherNow
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import com.s7rd.launcher.ClockStyle
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import com.s7rd.launcher.expandStatusBar
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


@Composable
fun HomePage(
    vm: LauncherViewModel,
    onOpenDrawer: (focusSearch: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onTool: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val folders by vm.folders.collectAsStateWithLifecycle()
    var openFolder by remember { mutableStateOf<String?>(null) }
    var arranging by remember { mutableStateOf(false) }
    val s by vm.settings.collectAsStateWithLifecycle()
    val dock by vm.dock.collectAsStateWithLifecycle()
    val home by vm.home.collectAsStateWithLifecycle()
    val slots by vm.homeSlots.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val commands = LocalCommands.current
    val runGesture: (GestureAction) -> Unit = { a ->
        when (a) {
            GestureAction.Voice -> commands.voice()
            GestureAction.Drawer -> onOpenDrawer(false)
            GestureAction.Search -> onOpenDrawer(true)
            GestureAction.Notifications -> expandStatusBar(ctx, false)
            GestureAction.QuickSettings -> expandStatusBar(ctx, true)
            GestureAction.NextWallpaper -> WallpaperChanger.nextAsync(ctx) { ok -> if (!ok) Actions.toast(ctx, "Add wallpapers in Settings > Wallpaper changer") }
            GestureAction.Phone -> onTool("dialer")
            GestureAction.Message -> onTool("messages")
            GestureAction.Chats -> onTool("chats")
            GestureAction.Qr -> onTool("qr")
            GestureAction.Torch -> Torch.toggle(ctx)
            GestureAction.Settings -> onOpenSettings()
            GestureAction.Feed -> onTool("feed")
            GestureAction.Player -> onTool("player")
            GestureAction.Network -> onTool("network")
            GestureAction.Activity -> onTool("activity")
            GestureAction.Care -> onTool("care")
            GestureAction.Side -> onTool("side")
            GestureAction.Nothing -> {}
        }
    }
    var isDefault by remember { mutableStateOf(true) }
    var battery by remember { mutableStateOf(DeviceCare.battery(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isDefault = Actions.isDefaultHome(ctx)
        battery = DeviceCare.battery(ctx)
    }

    Box(Modifier.fillMaxSize()) {
    if (s.skin == com.s7rd.launcher.Skin.S7rd && s.clockStyle == ClockStyle.Hud) HudBackground()
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color.Transparent, Color(0x99000000))))
            .pointerInput(s) {
                // One detector for swipe up / down, two-finger swipe down and pinch. It only watches
                // (never consumes), and ignores drags a child already used (e.g. scrolling the app grid).
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pointers = 1; var dy = 0f; var dx = 0f; var zoom = 1f; var childUsed = false
                    do {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.count { it.pressed }
                        pointers = maxOf(pointers, pressed)
                        if (ev.changes.any { it.isConsumed && it.pressed }) childUsed = true
                        if (pressed >= 2) zoom *= ev.calculateZoom()
                        ev.changes.firstOrNull { it.pressed }?.let { dy += it.position.y - it.previousPosition.y; dx += it.position.x - it.previousPosition.x }
                    } while (ev.changes.any { it.pressed })
                    if (!childUsed) when {
                        pointers >= 2 && zoom < 0.8f -> runGesture(s.gPinch)
                        pointers >= 2 && kotlin.math.abs(dx) > 140f && kotlin.math.abs(dx) > kotlin.math.abs(dy) -> runGesture(if (dx < 0) s.gTwoFingerLeft else s.gTwoFingerRight)
                        pointers >= 2 && dy > 120f -> runGesture(s.gTwoFingerDown)
                        pointers >= 2 && dy < -120f -> runGesture(s.gTwoFingerUp)
                        pointers == 1 && dy < -110f -> runGesture(s.gSwipeUp)
                        pointers == 1 && dy > 110f -> runGesture(s.gSwipeDown)
                    }
                }
            }
            .pointerInput(s.gDoubleTap, s.gTap) {
                detectTapGestures(
                    onTap = { o -> wallTap(view, o); runGesture(s.gTap) },
                    onDoubleTap = { runGesture(s.gDoubleTap) },
                    onLongPress = { menu = true },
                )
            }
            .systemBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Adapts to phones, foldables, tablets and landscape.
            val wide = maxWidth >= 600.dp || maxWidth > maxHeight
            val columns = if (maxWidth >= 600.dp) s.gridColumns + 2 else s.gridColumns
            val clockSize = (maxWidth.value * if (wide) 0.12f else 0.22f).coerceIn(56f, 120f)

            val banner: @Composable () -> Unit = {
                if (!isDefault) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xCC4A1D86))
                            .clickable { Actions.startOrToast(ctx, Actions.defaultHomeIntent(ctx)) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Make S7R-d your default home screen", color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Text("SET", color = PurpleLight, fontWeight = FontWeight.Black)
                    }
                }
            }
            val hud = s.clockStyle == ClockStyle.Hud
            val heroBolt = (minOf(maxWidth.value, maxHeight.value * 0.8f) * 0.38f).coerceIn(90f, 220f).dp
            val grid: @Composable (Modifier) -> Unit = { mod ->
                Column(mod.fillMaxWidth()) {
                    if (hud) {
                        val heroMod = if (home.isEmpty() && folders.isEmpty()) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        HudHero(heroMod, boltSize = if (home.isEmpty() && folders.isEmpty()) heroBolt else 96.dp, showWordmark = true)
                    }
                    if (home.isEmpty() && folders.isEmpty() && !hud) Box(Modifier.weight(1f).fillMaxWidth()) {
                        Text(
                            "Swipe up for all apps.\nLong-press any app > Add to home.",
                            color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                        )
                    } else if (arranging && home.isNotEmpty()) {
                        ArrangeGrid(vm, slots, s, columns, onDone = { arranging = false }, modifier = Modifier.fillMaxWidth().weight(1f))
                    } else if (home.isNotEmpty() || folders.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                            folders.chunked(columns).forEach { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { (f, apps) ->
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { FolderTile(f.name, apps, s) { openFolder = f.id } }
                                    }
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            slots.chunked(columns).forEach { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { app ->
                                        if (app == null) { Spacer(Modifier.weight(1f).height((s.iconSize + 30).dp)); return@forEach }
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                            AppTile(app, s, s.showLabels, { onLaunch(app) }, vm = vm) { close ->
                                                DropdownMenuItem(text = { Text("✥ Move icons") }, onClick = { close(); arranging = true })
                                                DropdownMenuItem(text = { Text("Remove from home") }, onClick = { close(); vm.toggleHome(app) })
                                                DropdownMenuItem(text = { Text(if (vm.inDock(app)) "Remove from dock" else "Add to dock") },
                                                    enabled = vm.inDock(app) || !vm.dockFull(), onClick = { close(); vm.toggleDock(app) })
                                                DropdownMenuItem(text = { Text("App info") }, onClick = { close(); vm.repo.openAppInfo(app) })
                                            }
                                        }
                                    }
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
            val search: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp).clip(RoundedCornerShape(26.dp))
                        .background(Glass).clickable { onOpenDrawer(true) }.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Wordmark(size = 16)
                    Spacer(Modifier.width(12.dp))
                    Text("Search apps & web", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                    val unread = com.s7rd.launcher.ChatHub.chats.collectAsStateWithLifecycle().value.sumOf { it.unread }
                    Box(Modifier.clip(CircleShape).clickable { onTool("chats") }.padding(4.dp)) {
                        Text("💬", fontSize = 18.sp)
                        if (unread > 0) Badge(unread, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("🎙", fontSize = 18.sp, modifier = Modifier.clip(CircleShape).clickable { commands.voice() }.padding(4.dp))
                }
            }
            val dockRow: @Composable () -> Unit = {
                val dockBg = when (s.dockStyle) {
                    DockStyle.Glass -> Modifier.clip(RoundedCornerShape(30.dp)).background(Brush.horizontalGradient(listOf(PurpleDeep.copy(alpha = 0.45f), Color(0x3317101F), PurpleDeep.copy(alpha = 0.45f))))
                    DockStyle.Accent -> Modifier.clip(RoundedCornerShape(30.dp)).background(Brush.horizontalGradient(listOf(Purple.copy(alpha = 0.55f), PurpleDeep.copy(alpha = 0.75f))))
                    DockStyle.Floating -> Modifier
                    DockStyle.Line -> Modifier.drawBehind { drawLine(Purple.copy(alpha = 0.6f), Offset(size.width * 0.1f, 0f), Offset(size.width * 0.9f, 0f), 1.5f * density) }
                }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).then(dockBg)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (dock.isEmpty()) Text("Long-press an app > Add to dock", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                    dock.take(s.dockCount).forEach { app ->
                        AppTile(app, s, s.dockLabels, { onLaunch(app) }, vm = vm) { close ->
                            DropdownMenuItem(text = { Text("Remove from dock") }, onClick = { close(); vm.toggleDock(app) })
                            DropdownMenuItem(text = { Text("App info") }, onClick = { close(); vm.repo.openAppInfo(app) })
                        }
                    }
                }
            }

            val skinCtx = SkinCtx(vm, s, home, dock, battery.percent, battery.charging, onLaunch, onOpenDrawer, onOpenSettings, commands.voice)
            if (s.skin != com.s7rd.launcher.Skin.S7rd) {
                Column(Modifier.fillMaxSize()) {
                    banner()
                    Box(Modifier.weight(1f)) {
                        when (s.skin) {
                            com.s7rd.launcher.Skin.Glass -> GlassHome(skinCtx, columns)
                            com.s7rd.launcher.Skin.Pure -> PureHome(skinCtx, columns)
                            com.s7rd.launcher.Skin.Term -> TermHome(skinCtx)
                            com.s7rd.launcher.Skin.Cards -> CardsHome(skinCtx, columns)
                            com.s7rd.launcher.Skin.Orbit -> OrbitHome(skinCtx)
                            com.s7rd.launcher.Skin.Minimal -> MinimalHome(skinCtx)
                            com.s7rd.launcher.Skin.Cockpit -> CockpitHome(skinCtx)
                            else -> DeskHome(skinCtx)
                        }
                    }
                }
            } else if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(0.42f).fillMaxHeight().padding(end = 16.dp)) {
                        Spacer(Modifier.height(24.dp))
                        ClockBlock(s.clockStyle, s.showClockSeconds, battery.percent, battery.charging, clockSize)
                        if (s.showWeather) WeatherGlance()
                        banner()
                        Spacer(Modifier.weight(1f))
                        search()
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight()) {
                        Spacer(Modifier.height(24.dp))
                        grid(Modifier.weight(1f))
                        dockRow()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(36.dp))
                    ClockBlock(s.clockStyle, s.showClockSeconds, battery.percent, battery.charging, clockSize)
                        if (s.showWeather) WeatherGlance()
                    banner()
                    val homeWidgets = com.s7rd.launcher.Widgets.slots.collectAsStateWithLifecycle().value.any { it.home }
                    if (homeWidgets) WidgetStack(vm, homeOnly = true, onLaunch = onLaunch, onAdd = null, modifier = Modifier.padding(top = 14.dp))
                    Spacer(Modifier.height(if (homeWidgets) 12.dp else 24.dp))
                    grid(Modifier.weight(1f))
                    search()
                    dockRow()
                }
            }
        }

        openFolder?.let { id ->
            folders.firstOrNull { it.first.id == id }?.let { (f, apps) ->
                FolderDialog(f.name, apps, s, vm, onDismiss = { openFolder = null },
                    onLaunch = { openFolder = null; onLaunch(it) },
                    onRemove = { vm.removeFromFolder(f.id, it) },
                    onRename = { vm.renameFolder(f.id, it) },
                    onDelete = { vm.deleteFolder(f.id); openFolder = null })
            } ?: run { openFolder = null }
        }
        Box(Modifier.align(Alignment.Center)) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Wallpapers & style") }, onClick = { menu = false; onOpenSettings() })
                DropdownMenuItem(text = { Text("All apps") }, onClick = { menu = false; onOpenDrawer(false) })
                DropdownMenuItem(text = { Text("＋ Widgets") }, onClick = { menu = false; onTool("widgets") })
                DropdownMenuItem(text = { Text("✥ Move icons") }, onClick = { menu = false; arranging = true })
                DropdownMenuItem(text = { Text("📞 Phone pad") }, onClick = { menu = false; onTool("dialer") })
                DropdownMenuItem(text = { Text("💬 Chats (WhatsApp, SMS…)") }, onClick = { menu = false; onTool("chats") })
                DropdownMenuItem(text = { Text("✉ New SMS") }, onClick = { menu = false; onTool("messages") })
                DropdownMenuItem(text = { Text("🔳 QR codes") }, onClick = { menu = false; onTool("qr") })
                DropdownMenuItem(text = { Text("Launcher settings") }, onClick = { menu = false; onOpenSettings() })
            }
        }
    }
    }
}

@Composable
private fun ClockBlock(style: ClockStyle, seconds: Boolean, battery: Int, charging: Boolean, size: Float) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) { now = Date(); delay(1000L - System.currentTimeMillis() % 1000L) }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val pattern = (if (is24) "HH:mm" else "h:mm") + if (seconds) ":ss" else ""
    val time = SimpleDateFormat(pattern, Locale.getDefault()).format(now)
    val date = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now)
    val noRipple = remember { MutableInteractionSource() }
    val openAlarms = Modifier.clickable(noRipple, null) { Actions.startOrToast(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
    val openCal = Modifier.clickable(noRipple, null) {
        Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()))
    }
    val sub: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(date.uppercase(), color = PurpleLight, fontSize = 15.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, modifier = openCal)
            Text("  ·  ${if (charging) "⚡" else ""}$battery%", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
        }
    }

    // Animated glow that breathes, like the animated logo.
    val pulseAnim by rememberInfiniteTransition(label = "glow").animateFloat(
        0.45f, 0.95f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glowA",
    )
    val pulse = if (LocalLite.current || LocalPaused.current) 0.8f else pulseAnim

    when (style) {
        ClockStyle.Hud -> {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }
            val full = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                HudClock(time, full, greeting, Modifier.weight(1f).then(openAlarms))
                HudMeters()
            }
        }
        ClockStyle.Glow -> Column {
            Text(time, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.Black, lineHeight = size.sp,
                style = TextStyle(shadow = Shadow(Purple.copy(alpha = pulse), blurRadius = 36f)), modifier = openAlarms)
            sub()
            Spacer(Modifier.height(4.dp))
            Text("BUILT DIFFERENT", color = Purple, fontSize = 10.sp, letterSpacing = 5.sp, fontWeight = FontWeight.Black)
        }
        ClockStyle.Stacked -> {
            val cal = Calendar.getInstance().apply { setTime(now) }
            val h = if (is24) "%02d".format(cal.get(Calendar.HOUR_OF_DAY)) else "%d".format((cal.get(Calendar.HOUR) + 11) % 12 + 1)
            val m = "%02d".format(cal.get(Calendar.MINUTE))
            Column(openAlarms) {
                Text(h, color = Color.White, fontSize = (size * 1.2f).sp, fontWeight = FontWeight.Black, lineHeight = (size * 1.1f).sp)
                Text(m, color = Purple, fontSize = (size * 1.2f).sp, fontWeight = FontWeight.Black, lineHeight = (size * 1.1f).sp,
                    style = TextStyle(shadow = Shadow(Purple.copy(alpha = pulse), blurRadius = 30f)))
                sub()
            }
        }
        ClockStyle.Minimal -> Column {
            Text(time, color = Color.White, fontSize = (size * 0.7f).sp, fontWeight = FontWeight.Light, modifier = openAlarms)
            sub()
        }
        ClockStyle.Analog3D, ClockStyle.Digital3D -> Column(Modifier.fillMaxWidth().then(openAlarms), horizontalAlignment = Alignment.CenterHorizontally) {
            Clock3DView(style == ClockStyle.Analog3D, if (style == ClockStyle.Analog3D) (size * 3.4f).coerceIn(170f, 280f).dp else (size * 2.2f).coerceIn(120f, 200f).dp, seconds)
            if (style == ClockStyle.Analog3D) { Spacer(Modifier.height(6.dp)); sub() }
        }
        in WATCH_STYLES -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            WatchFace(style, (size * 3.2f).coerceIn(150f, 260f).dp, openAlarms)
            Spacer(Modifier.height(8.dp)); sub()
        }
        ClockStyle.Flip, ClockStyle.Segment -> {
            val cal = Calendar.getInstance().apply { setTime(now) }
            val h = if (is24) "%02d".format(cal.get(Calendar.HOUR_OF_DAY)) else "%02d".format((cal.get(Calendar.HOUR) + 11) % 12 + 1)
            val m = "%02d".format(cal.get(Calendar.MINUTE))
            Column(openAlarms) {
                if (style == ClockStyle.Flip) FlipClock(h, m, size * 0.9f) else SegmentClock(if (seconds) "$h:$m:%02d".format(cal.get(Calendar.SECOND)) else "$h:$m", size * 0.95f)
                Spacer(Modifier.height(6.dp)); sub()
            }
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            AnalogClock(now, (size * 2.1f).dp, pulse, openAlarms)
            Spacer(Modifier.width(18.dp))
            Column {
                Text(time, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                Text(date.uppercase(), color = PurpleLight, fontSize = 13.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, modifier = openCal)
                Text("${if (charging) "⚡" else ""}$battery%", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AnalogClock(now: Date, size: androidx.compose.ui.unit.Dp, glow: Float, modifier: Modifier) {
    val cal = Calendar.getInstance().apply { setTime(now) }
    val sec = cal.get(Calendar.SECOND)
    val min = cal.get(Calendar.MINUTE) + sec / 60f
    val hr = cal.get(Calendar.HOUR) + min / 60f
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = center
        drawCircle(Brush.radialGradient(listOf(PurpleDeep.copy(alpha = 0.9f), Ink.copy(alpha = 0.6f)), c, r), r)
        drawCircle(Purple.copy(alpha = glow), r, style = Stroke(width = r * 0.04f))
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0 - 90).toFloat()
            val inner = if (i % 3 == 0) 0.78f else 0.86f
            drawLine(Color.White.copy(alpha = 0.8f),
                Offset(c.x + cos(a) * r * inner, c.y + sin(a) * r * inner),
                Offset(c.x + cos(a) * r * 0.93f, c.y + sin(a) * r * 0.93f),
                strokeWidth = r * if (i % 3 == 0) 0.04f else 0.02f, cap = StrokeCap.Round)
        }
        fun hand(angleDeg: Float, len: Float, w: Float, col: Color) {
            val a = Math.toRadians(angleDeg - 90.0).toFloat()
            drawLine(col, c, Offset(c.x + cos(a) * r * len, c.y + sin(a) * r * len), strokeWidth = r * w, cap = StrokeCap.Round)
        }
        hand(hr * 30f, 0.5f, 0.07f, Color.White)
        hand(min * 6f, 0.72f, 0.05f, PurpleLight)
        hand(sec * 6f, 0.82f, 0.02f, Purple)
        drawCircle(Purple, r * 0.06f, c)
    }
}

/** At-a-glance weather line under the clock. */
@Composable
fun WeatherGlance() {
    val ctx = LocalContext.current
    val w by produceState<WeatherNow?>(null) { while (true) { value = Weather.now(ctx); delay(20 * 60_000L) } }
    w?.let {
        Text("${it.emoji}  ${it.tempC}°  ${it.label}  ·  H ${it.hiC}°  L ${it.loC}°", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp))
    }
}

/** Tells an S7R-d live wallpaper where you tapped, so it can ripple there. */
fun wallTap(view: android.view.View, o: androidx.compose.ui.geometry.Offset) {
    val token = view.windowToken ?: return
    val loc = IntArray(2); view.getLocationOnScreen(loc)
    runCatching { android.app.WallpaperManager.getInstance(view.context).sendWallpaperCommand(token, android.app.WallpaperManager.COMMAND_TAP, loc[0] + o.x.toInt(), loc[1] + o.y.toInt(), 0, null) }
}
