package com.s7rd.launcher.ui

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Returns a function that starts Google or Microsoft sign-in using the accounts on this phone. */
@Composable
fun rememberAccountSignIn(vm: LauncherViewModel): (provider: String) -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val name = r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            val type = r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE)
            if (name != null && type != null) {
                vm.addAccount(LinkedAccount(type, name))
                Actions.toast(ctx, "Signed in as $name")
            }
        }
    }
    return { provider ->
        val types = Actions.accountTypes(ctx, provider)
        if (types.isEmpty()) {
            Actions.toast(ctx, "Install Outlook or Microsoft Authenticator first, then sign in there")
            Actions.startOrToast(ctx, Actions.installMicrosoftApp())
        } else launcher.launch(Actions.chooseAccountIntent(types))
    }
}

@Composable
fun FeedPage(vm: LauncherViewModel, visible: Boolean, onLaunch: (AppEntry) -> Unit, onOpenSettings: () -> Unit, onOpenLink: () -> Unit, onTool: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by vm.settings.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val recents by vm.recents.collectAsStateWithLifecycle()
    val todos by vm.todos.collectAsStateWithLifecycle()
    val signIn = rememberAccountSignIn(vm)

    var mem by remember { mutableStateOf(DeviceCare.memory(ctx)) }
    var storage by remember { mutableStateOf(DeviceCare.storage()) }
    var battery by remember { mutableStateOf(DeviceCare.battery(ctx)) }
    var events by remember { mutableStateOf<List<CalEvent>>(emptyList()) }
    var calGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) }
    var boosting by remember { mutableStateOf(false) }
    var careMsg by remember { mutableStateOf<String?>(null) }
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { calGranted = it }

    LaunchedEffect(visible, calGranted) {
        while (visible) {
            mem = DeviceCare.memory(ctx); storage = DeviceCare.storage(); battery = DeviceCare.battery(ctx)
            if (calGranted) events = withContext(Dispatchers.IO) { CalendarSource.upcoming(ctx) }
            delay(15_000)
        }
    }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }
    val firstName = accounts.firstOrNull()?.name?.substringBefore('@')?.substringBefore('.')?.replaceFirstChar { it.uppercase() }

    LazyColumn(
        Modifier.fillMaxSize().background(Color(0xB30B0811)).systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            WidgetStack(vm, homeOnly = false, onLaunch = onLaunch, onAdd = { onTool("widgets") })
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Wordmark(size = 26)
                    Text(if (firstName != null) "$greeting, $firstName" else greeting, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Settings", tint = PurpleLight) }
            }
        }

        // Weather
        if (s.showWeather) item {
            val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            val w by produceState<WeatherNow?>(null, visible) { value = Weather.now(ctx) }
            S7rdCard("Weather") {
                val wn = w
                if (wn != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(wn.emoji, fontSize = 40.sp); Spacer(Modifier.width(12.dp))
                    Column {
                        Text("${wn.tempC}°  ${wn.label}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("High ${wn.hiC}°  ·  Low ${wn.loC}°", color = PurpleLight, fontSize = 13.sp)
                    }
                } else if (!Weather.hasPermission(ctx)) TextButton(onClick = { locPerm.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }) { Text("Allow approximate location for weather") }
                else Text("Weather will appear when your phone has a location fix.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            }
        }

        // Accounts
        item {
            S7rdCard("Accounts") {
                if (accounts.isEmpty()) Text("Sign in to see your Google and Microsoft calendars here.", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                accounts.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProviderBadge(a.provider)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.provider, color = PurpleLight, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (accounts.none { it.provider == "Google" }) OutlinedButton(onClick = { signIn("Google") }) { Text("Sign in with Google") }
                    if (accounts.none { it.provider == "Microsoft" }) OutlinedButton(onClick = { signIn("Microsoft") }) { Text("Sign in with Microsoft") }
                }
            }
        }

        // PC link
        item {
            val st by PcLink.status.collectAsStateWithLifecycle()
            val name by PcLink.pcName.collectAsStateWithLifecycle()
            val pc by PcLink.state.collectAsStateWithLifecycle()
            S7rdCard("My PC", action = { TextButton(onClick = onOpenLink) { Text(if (name == null) "Link" else "Open") } }) {
                if (name == null) Text("Scan the QR code in S7R-d Wallpapers on your PC to control it from here.", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                else {
                    Text("🖥  $name · " + when (st) { LinkStatus.Connected -> "connected" + (pc.pcBattery?.let { " · $it%" } ?: ""); LinkStatus.Connecting -> "connecting…"; else -> "offline" },
                        color = Color.White, fontSize = 14.sp)
                    if (st == LinkStatus.Connected) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedButton(onClick = { PcLink.cmd("prev") }) { Text("◀") }
                        OutlinedButton(onClick = { PcLink.cmd("next") }) { Text("▶") }
                        OutlinedButton(onClick = { Actions.toast(ctx, if (PcLink.sendClipboard()) "Clipboard sent" else "Clipboard is empty") }) { Text("📋") }
                        OutlinedButton(onClick = { PcLink.ringPc() }) { Text("🔔") }
                    }
                }
            }
        }

        // Quick toggles
        item {
            var torch by remember { mutableStateOf(false) }
            S7rdCard("Quick toggles") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    QuickToggle("📞", "Phone") { onTool("dialer") }
                    QuickToggle("💬", "Message") { onTool("messages") }
                    QuickToggle("🔳", "QR") { onTool("qr") }
                    QuickToggle("🖥", "My PC") { onOpenLink() }
                    QuickToggle("🧹", "Clean") { if (!Actions.start(ctx, Actions.deepClean())) Actions.startOrToast(ctx, Actions.storageSettings()) }
                    QuickToggle("🔋", "Battery") { Actions.startOrToast(ctx, Actions.batterySettings()) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    QuickToggle("🔦", "Torch", torch) { torch = Torch.toggle(ctx) }
                    QuickToggle("📶", "Wi‑Fi") {
                        Actions.startOrToast(ctx, Intent(if (android.os.Build.VERSION.SDK_INT >= 29) android.provider.Settings.Panel.ACTION_WIFI else android.provider.Settings.ACTION_WIFI_SETTINGS))
                    }
                    QuickToggle("🌐", "Internet") {
                        Actions.startOrToast(ctx, Intent(if (android.os.Build.VERSION.SDK_INT >= 29) android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY else android.provider.Settings.ACTION_WIRELESS_SETTINGS))
                    }
                    QuickToggle("🎧", "Bluetooth") { Actions.startOrToast(ctx, Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    QuickToggle("🔊", "Volume") {
                        if (android.os.Build.VERSION.SDK_INT >= 29) Actions.startOrToast(ctx, Intent(android.provider.Settings.Panel.ACTION_VOLUME))
                        else Actions.startOrToast(ctx, Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))
                    }
                    QuickToggle("⚙️", "Settings") { Actions.startOrToast(ctx, Intent(android.provider.Settings.ACTION_SETTINGS)) }
                }
            }
        }

        // Calendar
        item {
            S7rdCard("Calendar") {
                if (!calGranted) {
                    Text("See upcoming events from all your calendars.", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                    TextButton(onClick = { calPerm.launch(Manifest.permission.READ_CALENDAR) }) { Text("Allow calendar access") }
                } else if (events.isEmpty()) {
                    Text("Nothing in the next 7 days.", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                } else events.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)))
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(Color(e.color or 0xFF000000.toInt())))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(eventTime(e), color = PurpleLight, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Device care: speed up + clean up
        item {
            S7rdCard("Device care") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Memory", color = Color.White, modifier = Modifier.weight(1f))
                    Text("${DeviceCare.fmt(mem.usedBytes)} / ${DeviceCare.fmt(mem.totalBytes)}", color = PurpleLight, fontSize = 12.sp)
                }
                UsageBar(mem.usedBytes.toFloat() / mem.totalBytes, Modifier.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Storage", color = Color.White, modifier = Modifier.weight(1f))
                    Text("${DeviceCare.fmt(storage.usedBytes)} / ${DeviceCare.fmt(storage.totalBytes)}", color = PurpleLight, fontSize = 12.sp)
                }
                UsageBar(storage.usedBytes.toFloat() / storage.totalBytes, Modifier.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { Actions.startOrToast(ctx, Actions.batterySettings()) }) {
                    Text("Battery", color = Color.White, modifier = Modifier.weight(1f))
                    Text("${battery.percent}%${if (battery.charging) " · charging" else ""} · ${battery.tempC.toInt()}°C", color = PurpleLight, fontSize = 12.sp)
                }
                UsageBar(battery.percent / 100f, Modifier.padding(vertical = 6.dp))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !boosting, onClick = {
                        boosting = true
                        scope.launch {
                            val freed = withContext(Dispatchers.Default) { DeviceCare.boost(ctx) }
                            mem = DeviceCare.memory(ctx); boosting = false
                            careMsg = if (freed > 0) "Speed up done: freed ${DeviceCare.fmt(freed)} of memory." else "Speed up done: background apps were already tidy."
                        }
                    }) { Text(if (boosting) "Speeding up…" else "⚡ Speed up") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val freed = withContext(Dispatchers.IO) { DeviceCare.clean(ctx) }
                            storage = DeviceCare.storage()
                            careMsg = "Cleaned ${DeviceCare.fmt(freed)} of launcher junk. Tap Deep clean for photos, downloads and app caches."
                        }
                    }) { Text("Clean up") }
                }
                Row {
                    TextButton(onClick = { onTool("care") }) { Text("✦ Device Care") }
                    TextButton(onClick = { onTool("network") }) { Text("📶 Network") }
                    TextButton(onClick = { onTool("activity") }) { Text("🕘 Activity") }
                    TextButton(onClick = { onTool("player") }) { Text("▶ Player") }
                    TextButton(onClick = { if (!Actions.start(ctx, Actions.deepClean())) Actions.startOrToast(ctx, Actions.storageSettings()) }) { Text("Deep clean") }
                }
                careMsg?.let { Text(it, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp) }
            }
        }

        // Recents
        if (recents.isNotEmpty()) item {
            S7rdCard("Recent apps") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(recents, key = { it.key }) { app ->
                        AppTile(app, s.copy(iconSize = 46), true, { onLaunch(app) }, vm = vm) { close ->
                            DropdownMenuItem(text = { Text("App info") }, onClick = { close(); vm.repo.openAppInfo(app) })
                        }
                    }
                }
            }
        }

        // To-do
        item {
            var text by remember { mutableStateOf("") }
            S7rdCard("To do") {
                todos.forEachIndexed { i, t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = t.done, onCheckedChange = { vm.toggleTodo(i) })
                        Text(
                            t.text, color = if (t.done) Color.White.copy(alpha = 0.45f) else Color.White,
                            textDecoration = if (t.done) TextDecoration.LineThrough else null, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { vm.removeTodo(i) }) { Icon(Icons.Default.Close, "Delete", tint = Color.White.copy(alpha = 0.5f)) }
                    }
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    placeholder = { Text("Add a task") }, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    trailingIcon = { IconButton(onClick = { vm.addTodo(text); text = "" }) { Icon(Icons.Default.Add, "Add") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { vm.addTodo(text); text = "" }),
                )
            }
        }
        item {
            Text("BUILT DIFFERENT", color = Purple, fontSize = 10.sp, letterSpacing = 5.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth().padding(8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun QuickToggle(emoji: String, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(if (active) Purple else Color(0x22FFFFFF)),
            contentAlignment = Alignment.Center,
        ) { Text(emoji, fontSize = 20.sp) }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
    }
}

@Composable
fun ProviderBadge(provider: String) {
    val (bg, letter) = when (provider) {
        "Google" -> Color(0xFF4285F4) to "G"
        "Microsoft" -> Color(0xFF0078D4) to "M"
        else -> Purple to provider.take(1)
    }
    Box(Modifier.size(32.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(letter, color = Color.White, fontWeight = FontWeight.Black)
    }
}

private fun eventTime(e: CalEvent): String {
    val day = SimpleDateFormat("EEE d MMM", Locale.getDefault())
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val d = Date(e.begin)
    val dayStr = if (SimpleDateFormat("yyyyMMdd", Locale.US).format(d) == today) "Today" else day.format(d)
    return if (e.allDay) "$dayStr · All day" else "$dayStr · ${time.format(d)} – ${time.format(Date(e.end))}"
}
