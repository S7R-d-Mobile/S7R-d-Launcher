package com.s7rd.launcher.ui

import android.app.WallpaperManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.s7rd.launcher.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkScreen(vm: LauncherViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by PcLink.status.collectAsStateWithLifecycle()
    val pcName by PcLink.pcName.collectAsStateWithLifecycle()
    val pc by PcLink.state.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()

    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<FoundPc>>(emptyList()) }
    var selected by remember { mutableStateOf<FoundPc?>(null) }
    var manualIp by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var pcWalls by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    fun doPair(ips: List<String>, port: Int, c: String) {
        busy = "Pairing…"; error = null
        scope.launch {
            val err = PcLink.pair(ips, port, c)
            busy = null; error = err
            if (err == null) Actions.toast(ctx, "Linked to ${PcLink.pcName.value}")
        }
    }

    fun scanQr() {
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { b ->
                val offer = b.rawValue?.let(PcLink::parseQr)
                when {
                    offer == null -> error = "That isn't an S7R-d PC code. Open S7R-d Wallpapers on your PC > Link phone."
                    offer.code == null -> { selected = FoundPc(offer.name, offer.pcId ?: "", offer.port, offer.ips); error = "Type the 6-digit code shown on the PC." }
                    else -> doPair(offer.ips, offer.port, offer.code)
                }
            }
            .addOnFailureListener { error = "Scanner unavailable: ${it.message}. Use the code instead." }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = "Sending to PC…"
            val ok = PcLink.uploadWallpaper(uri)
            busy = null
            Actions.toast(ctx, if (ok) "Set as PC wallpaper" else "Couldn't send the photo")
        }
    }

    LaunchedEffect(Unit) {
        if (!PcLink.isPaired) { busy = "Looking for PCs…"; found = PcLink.discover(); busy = null }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Wordmark(size = 24)
                    Text("Link to PC", color = PurpleLight, fontSize = 14.sp)
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            }
        }

        if (!PcLink.isPaired) {
            item {
                S7rdCard("Pair with your PC") {
                    Text("On your PC, open S7R-d Wallpapers > Link phone. Then scan the QR code, or pick your PC below and type the 6-digit code. Both must be on the same Wi-Fi.",
                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { scanQr() }, modifier = Modifier.fillMaxWidth()) { Text("Scan QR code") }
                }
            }
            item {
                S7rdCard("PCs on this Wi-Fi", action = {
                    TextButton(onClick = { scope.launch { busy = "Looking for PCs…"; found = PcLink.discover(); busy = null } }) { Text("Refresh") }
                }) {
                    if (found.isEmpty() && busy == null) Text("No PC found. Make sure S7R-d Wallpapers is running, or type its IP address.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    found.forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (selected?.id == f.id) Purple.copy(alpha = 0.25f) else Color.Transparent)
                                .clickable { selected = f }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("🖥", fontSize = 22.sp); Spacer(Modifier.width(10.dp))
                            Column { Text(f.name, color = Color.White, fontWeight = FontWeight.Bold); Text(f.ips.firstOrNull() ?: "", color = PurpleLight, fontSize = 12.sp) }
                        }
                    }
                    OutlinedTextField(manualIp, { manualIp = it.trim() }, label = { Text("Or PC IP address") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(code, { v -> code = v.filter(Char::isDigit).take(6) }, label = { Text("6-digit code from PC") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    Spacer(Modifier.height(8.dp))
                    Button(
                        enabled = code.length == 6 && (selected != null || manualIp.isNotBlank()) && busy == null,
                        onClick = {
                            val ips = selected?.ips ?: listOf(manualIp)
                            doPair(ips, selected?.port ?: PcLink.PORT, code)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Pair") }
                }
            }
            item {
                S7rdCard("Phone number") {
                    Text("Linking by phone number needs an online account server, so this version pairs over Wi-Fi with the QR code or 6-digit code.",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        } else {
            item {
                S7rdCard(null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(when (status) {
                            LinkStatus.Connected -> Color(0xFF22C55E); LinkStatus.Connecting -> Color(0xFFEAB308); else -> Color(0xFFEF4444)
                        }))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pcName ?: "PC", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            Text(when (status) {
                                LinkStatus.Connected -> "Connected" + (pc.pcBattery?.let { " · PC battery $it%" } ?: "")
                                LinkStatus.Connecting -> "Connecting…"
                                else -> "Offline. Retrying when the PC is on the same Wi-Fi."
                            }, color = PurpleLight, fontSize = 12.sp)
                        }
                        TextButton(onClick = { PcLink.unpair() }) { Text("Unlink") }
                    }
                }
            }
            item {
                val on = status == LinkStatus.Connected
                S7rdCard("PC wallpaper") {
                    pc.wallpaper?.let { Text("Now: $it", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = on, onClick = { PcLink.cmd("prev") }) { Text("◀ Prev") }
                        OutlinedButton(enabled = on, onClick = { PcLink.cmd("next") }) { Text("Next ▶") }
                        OutlinedButton(enabled = on, onClick = { PcLink.cmd("pause", "on" to !pc.paused) }) { Text(if (pc.paused) "Resume" else "Pause") }
                    }
                    Text("Animated 3D on PC", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("off" to "Off", "picture" to "Picture", "video" to "Video").forEach { (m, l) ->
                            FilterChip(enabled = on, selected = pc.liveMode == m, onClick = { PcLink.cmd("live", "mode" to m) }, label = { Text(l) })
                        }
                    }
                    Button(enabled = on, onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Send a photo as PC wallpaper")
                    }
                    TextButton(enabled = on, onClick = { scope.launch { pcWalls = PcLink.pcWallpapers() } }) { Text("Use a PC wallpaper on this phone") }
                    pcWalls.forEach { (name, url) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                scope.launch {
                                    busy = "Downloading…"
                                    val ok = PcLink.applyPcWallpaper(url, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                                    busy = null; Actions.toast(ctx, if (ok) "Wallpaper set" else "Couldn't download it")
                                }
                            }) { Text("Set") }
                        }
                    }
                }
            }
            item {
                val on = status == LinkStatus.Connected
                S7rdCard("Tools") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = on, onClick = { Actions.toast(ctx, if (PcLink.sendClipboard()) "Clipboard sent to PC" else "Clipboard is empty") }) { Text("📋 Send clipboard") }
                        OutlinedButton(enabled = on, onClick = { PcLink.ringPc(); Actions.toast(ctx, "Ringing your PC") }) { Text("🔔 Find my PC") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { vm.updateSettings { it.copy(syncPcTheme = !it.syncPcTheme) } }) {
                        Text("Sync colour with PC", color = Color.White, modifier = Modifier.weight(1f))
                        Switch(checked = s.syncPcTheme, onCheckedChange = { v -> vm.updateSettings { it.copy(syncPcTheme = v) } })
                    }
                }
            }
        }
        if (PcLink.isPaired) item { PhoneHubCard(status == LinkStatus.Connected) }
        busy?.let { item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text(it, color = Color.White) } } }
        error?.let { item { Text(it, color = Color(0xFFFCA5A5), fontSize = 13.sp) } }
    }
}

/** Full-screen "Find my phone" alert, shown while the PC is ringing this phone. */
@Composable
fun RingOverlay() {
    val ringing by PcLink.ringing.collectAsStateWithLifecycle()
    if (!ringing) return
    Box(Modifier.fillMaxSize().background(Color(0xEE0B0811)).clickable { PcLink.stopRing() }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Wordmark(size = 34)
            Spacer(Modifier.height(12.dp))
            Text("Your PC is looking for this phone", color = Color.White, fontSize = 18.sp)
            Spacer(Modifier.height(24.dp))
            Button(onClick = { PcLink.stopRing() }, modifier = Modifier.height(56.dp)) { Text("Found it", fontSize = 18.sp) }
        }
    }
}


/** Phone hub (PC link v2): each feature is opt-in, with the permission asked only when the user turns it on. */
@Composable
private fun PhoneHubCard(connected: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.lifecycle.addObserver(obs); onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    val photos = remember(tick) { com.s7rd.launcher.Hub.photosAllowed(ctx) }
    val dnd = remember(tick) { com.s7rd.launcher.Hub.dndAllowed(ctx) }
    val companion = remember(tick) { com.s7rd.launcher.Hub.companionInstalled(ctx) }
    val askPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            Actions.toast(ctx, "Sending to PC…")
            Actions.toast(ctx, if (com.s7rd.launcher.Hub.sendFile(ctx, uri)) "Sent to PC (Downloads › S7R-d Phone)" else "Couldn't send the file")
        }
    }
    S7rdCard("Phone on your PC") {
        Text("Choose what your PC may see. Nothing is shared until you turn it on, and it only goes to your paired PC on this Wi-Fi.",
            color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        HubRow("🔋 Battery, network & signal", "Always on while linked", true, null)
        HubRow("🖼 Photos", "PC can show your recent photos and copy them", photos) { askPhotos.launch(com.s7rd.launcher.Hub.photoPermission()) }
        HubRow("🌙 Do Not Disturb from PC", "PC can turn Do Not Disturb on or off", dnd) {
            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        }
        HubRow("💬 Notifications, SMS & calls", if (companion) "Handled by the S7R-d Link app. Open it to choose." else "Needs the free S7R-d Link add-on app", companion) {
            if (companion) runCatching { ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(com.s7rd.launcher.Hub.COMPANION)!!) }
            else Actions.toast(ctx, "Install S7R-d-Link.apk (sent with this update), then come back here")
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(enabled = connected, onClick = { pickFile.launch(arrayOf("*/*")) }) { Text("📤 Send a file to PC") }
        Text("Files sent from the PC are saved in Downloads › S7R-d.", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
    }
}

@Composable
private fun HubRow(title: String, sub: String, on: Boolean, onEnable: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        }
        if (on) Text("ON", color = PurpleLight, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        else if (onEnable != null) TextButton(onClick = onEnable) { Text("Turn on") }
    }
}
