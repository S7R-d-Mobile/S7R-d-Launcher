package com.s7rd.launcher.ui

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import com.s7rd.launcher.isLite

import com.s7rd.launcher.withSkin

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Search
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: LauncherViewModel, onClose: () -> Unit, onOpenLink: () -> Unit) {
    val ctx = LocalContext.current
    val commands = LocalCommands.current
    val scope = rememberCoroutineScope()
    val s by vm.settings.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val hidden by vm.hiddenApps.collectAsStateWithLifecycle()
    val locked by vm.lockedApps.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    var profileName by remember { mutableStateOf("") }
    val exportDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(vm.exportJson().toByteArray()) } }.isSuccess }
            Actions.toast(ctx, if (ok) "Backup saved" else "Couldn't save backup")
        }
    }
    val importDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val txt = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull() }
            Actions.toast(ctx, if (txt != null && vm.importJson(txt)) "Backup restored" else "That isn't an S7R-d backup")
        }
    }
    val signIn = rememberAccountSignIn(vm)
    var isDefault by remember { mutableStateOf(true) }
    var canWrite by remember { mutableStateOf(Sounds.canSetDefault(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isDefault = Actions.isDefaultHome(ctx); canWrite = Sounds.canSetDefault(ctx)
    }
    DisposableEffect(Unit) { onDispose { Sounds.stop() } }
    var pickWallpaper by remember { mutableStateOf<String?>(null) }
    val set: ((Settings) -> Settings) -> Unit = vm::updateSettings
    // Simple settings: pick a section (or search) instead of scrolling one long list.
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val sections = listOf(
        Triple("look", "🎨  Look & theme", "Look mode, themes, colours, clock, icons"),
        Triple("home", "🏠  Home screen", "Chats, badges, dock, gestures, bars, weather, voice"),
        Triple("wall", "🖼  Wallpapers & sounds", "Wallpapers, auto changer, ringtones, screensaver"),
        Triple("safe", "🔒  Security & privacy", "App lock, hidden apps, accounts, privacy"),
        Triple("more", "⚙  More", "PC link, speed (Lite mode), backup, about"),
    )
    val keywords = mapOf(
        "Look mode" to "iphone android windows linux terminal kali skin style layout",
        "Icons" to "icon pack shape size labels 3d", "Colour" to "color accent rang", "Clock" to "time widget seconds",
        "Home & gestures" to "swipe double tap pinch grid columns", "Top bar, navigation bar & navigation" to "status bar nav buttons gesture hide immersive notch",
        "Wallpapers" to "background live video", "Wallpaper changer" to "auto shuffle gallery photos timer",
        "S7R-d sounds" to "ringtone ring tone notification alarm message call", "App lock" to "fingerprint face pin password passcode lock security",
        "Performance" to "lite slow fast ram speed", "Saved setups & backup" to "profile export import restore",
        "About & developer" to "version contact saghir", "Chats & badges" to "whatsapp telegram sms message reply notification badge unread", "Voice & commands" to "mic speak command",
    )
    fun show(cat: String, title: String): Boolean =
        if (query.isNotBlank()) "$title $cat ${keywords[title].orEmpty()}".contains(query.trim(), ignoreCase = true) else section == cat
    androidx.activity.compose.BackHandler(enabled = section != null || query.isNotEmpty()) { if (query.isNotEmpty()) query = "" else section = null }

    LazyColumn(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (section != null && query.isEmpty()) IconButton(onClick = { section = null }) { Text("‹", color = Color.White, fontSize = 30.sp) }
                Column(Modifier.weight(1f)) {
                    Wordmark(size = 24)
                    Text(sections.firstOrNull { it.first == section && query.isEmpty() }?.second?.substring(3) ?: "Launcher settings", color = PurpleLight, fontSize = 14.sp)
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            }
        }
        item {
            CompactSearch(query, { query = it }, "Search settings: ringtone, lock, icons…", Modifier.fillMaxWidth())
        }
        if (section == null && query.isEmpty()) {
            items(sections.size) { i ->
                val (id, title, sub) = sections[i]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(Purple.copy(alpha = 0.28f), Color(0x22FFFFFF))))
                        .border(1.dp, Purple.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .clickable { section = id }.padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(sub, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    }
                    Text("›", color = PurpleLight, fontSize = 26.sp)
                }
            }
        }
        if (query.isNotEmpty() && listOf("Look mode", "Themes", "Colour", "Clock", "Icons", "Home & gestures", "Dock", "Top bar, navigation bar & navigation", "Weather", "Voice & commands", "Chats & badges", "Wallpaper changer", "Wallpapers", "S7R-d sounds", "Screensaver", "App lock", "Hidden apps", "Accounts", "Privacy & safety", "Link to PC", "Performance", "Saved setups & backup", "About & developer").none { t -> show("", t) }) item {
            Text("No setting matches \"$query\".", color = Color.White.copy(alpha = 0.6f))
        }

        if (!isDefault) item {
            Button(onClick = { Actions.startOrToast(ctx, Actions.defaultHomeIntent(ctx)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Set S7R-d as default home app")
            }
        }

        if (show("more", "Link to PC")) item {
            val st by PcLink.status.collectAsStateWithLifecycle()
            val name by PcLink.pcName.collectAsStateWithLifecycle()
            S7rdCard("Link to PC") {
                Text(if (name != null) "$name · ${st.name.lowercase()}" else "Pair with S7R-d Wallpapers on your PC by QR code.", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                TextButton(onClick = onOpenLink) { Text(if (name != null) "Open PC controls" else "Link a PC") }
            }
        }

        // ---------------- Look mode
        if (show("look", "Look mode")) item {
            S7rdCard("Look mode") {
                Text("Change the whole home screen layout. Your apps, dock and settings stay.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                com.s7rd.launcher.Skin.entries.forEach { k ->
                    val on = s.skin == k
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (on) Purple.copy(alpha = 0.28f) else Color(0x14FFFFFF))
                            .border(1.dp, if (on) Purple else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable { vm.updateSettings { it.withSkin(k) }; Actions.toast(ctx, "${k.label} look applied") }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(when (k) { com.s7rd.launcher.Skin.S7rd -> "⚡"; com.s7rd.launcher.Skin.Glass -> "▢"; com.s7rd.launcher.Skin.Pure -> "◯"; com.s7rd.launcher.Skin.Term -> ">_"; else -> "▦" }, color = PurpleLight, fontSize = 20.sp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(k.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(k.blurb, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                        }
                        if (on) Text("✓", color = PurpleLight, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // ---------------- Performance
        if (show("more", "Performance")) item {
            val auto = remember { s.copy(liteMode = com.s7rd.launcher.LiteMode.Auto).isLite(ctx) }
            S7rdCard("Performance") {
                Text(
                    "Lite mode stills the animated HUD and uses smaller icons in memory, for slow or low-RAM phones. " +
                        "Auto turns it on by itself on phones under 3.5 GB RAM" + (if (auto) " (this phone qualifies)." else "."),
                    color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.s7rd.launcher.LiteMode.entries.forEach { m ->
                        FilterChip(selected = s.liteMode == m, onClick = { set { it.copy(liteMode = m) } }, label = { Text("Lite: ${m.name}") })
                    }
                }
            }
        }

        // ---------------- Voice & commands
        if (show("home", "Voice & commands")) item {
            S7rdCard("Voice & commands") {
                Text(
                    "Tap 🎙 on the search bar (or set a gesture to Voice command) and say, or type in search:\n" +
                        "• open camera · call Ali · message 0300… · whatsapp Ali\n" +
                        "• torch on / off · wifi · bluetooth · battery · storage\n" +
                        "• alarm 6:30 am · timer 10 min · next wallpaper\n" +
                        "• theme aurora · colour green · iphone look · windows look\n" +
                        "• speed up · scan qr · my pc · 12*(3+4)\n" +
                        "Roman Urdu works too: \"camera kholo\", \"Ali ko call karo\", \"torch band\".",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, lineHeight = 18.sp,
                )
                TextButton(onClick = { commands.voice() }) { Text("🎙  Try a voice command") }
            }
        }

        // ---------------- Themes
        if (show("look", "Themes")) item {
            S7rdCard("Themes") {
                Text("One tap sets colour, icons, clock, bars, dock and wallpaper together.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                val available = remember { THEMES.filter { t -> t.wallpaper == null || runCatching { ctx.assets.open("wallpapers/${t.wallpaper}.jpg").close(); true }.getOrDefault(false) } }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(available) { t ->
                        val acc = Color(t.apply(s).accent.argb)
                        val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, t.wallpaper) {
                            value = t.wallpaper?.let { w -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { ctx.assets.open("wallpapers/$w.jpg").use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }) }?.asImageBitmap() }.getOrNull()
                            } }
                        }
                        Column(Modifier.width(104.dp).clip(RoundedCornerShape(18.dp)).clickable { vm.applyTheme(t); Actions.toast(ctx, "${t.name} theme applied") }) {
                            Box(Modifier.size(104.dp, 190.dp).clip(RoundedCornerShape(18.dp)).background(acc.copy(alpha = 0.2f)).border(1.5.dp, acc, RoundedCornerShape(18.dp))) {
                                thumb?.let { androidx.compose.foundation.Image(it, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.matchParentSize()) }
                                Text(t.apply(s).clockStyle.label, color = Color.White, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 2.dp))
                                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(28.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(acc))
                            }
                            Text(t.name, color = Color.White, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
                        }
                    }
                }
            }
        }

        // ---------------- Wallpaper changer
        if (show("wall", "Wallpaper changer")) item {
            var every by remember { mutableStateOf(WallpaperChanger.every(ctx)) }
            var target by remember { mutableStateOf(WallpaperChanger.target(ctx)) }
            var shuffle by remember { mutableStateOf(WallpaperChanger.shuffle(ctx)) }
            var bundled by remember { mutableStateOf(WallpaperChanger.useBundled(ctx)) }
            var photos by remember { mutableStateOf(WallpaperChanger.photos(ctx).size) }
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                if (uris.isNotEmpty()) { WallpaperChanger.addPhotos(ctx, uris); photos = WallpaperChanger.photos(ctx).size }
            }
            S7rdCard("Wallpaper changer") {
                Text("Change every", color = Color.White, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChangeEvery.entries.forEach { e -> FilterChip(selected = every == e, onClick = { every = e; WallpaperChanger.set(ctx, every = e) }, label = { Text(e.label) }) }
                }
                Text("Apply to", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChangeTarget.entries.forEach { t -> FilterChip(selected = target == t, onClick = { target = t; WallpaperChanger.set(ctx, target = t) }, label = { Text(t.label) }) }
                }
                SwitchRow("Shuffle", shuffle) { v -> shuffle = v; WallpaperChanger.set(ctx, shuffle = v) }
                SwitchRow("Include S7R-d wallpapers", bundled) { v -> bundled = v; WallpaperChanger.set(ctx, bundled = v) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your photos: $photos", color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = { pick.launch(arrayOf("image/*")) }) { Text("Add photos") }
                    if (photos > 0) TextButton(onClick = { WallpaperChanger.clearPhotos(ctx); photos = 0 }) { Text("Clear") }
                }
                Button(onClick = { WallpaperChanger.nextAsync(ctx) { ok -> Actions.toast(ctx, if (ok) "Wallpaper changed" else "Add photos or turn on S7R-d wallpapers") } }) { Text("Next wallpaper now") }
            }
        }

        // ---------------- Animations
        if (show("look", "Animations")) item {
            S7rdCard("Animations") {
                Text("Page swipe effect", color = Color.White, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.s7rd.launcher.PageEffect.entries.forEach { e -> FilterChip(selected = s.pageEffect == e, onClick = { set { it.copy(pageEffect = e) } }, label = { Text(e.label) }) }
                }
                Text("Opening apps", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.s7rd.launcher.OpenAnim.entries.forEach { e -> FilterChip(selected = s.openAnim == e, onClick = { set { it.copy(openAnim = e) } }, label = { Text(e.label) }) }
                }
                Text("Opening the app list", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.s7rd.launcher.DrawerAnim.entries.forEach { e -> FilterChip(selected = s.drawerAnim == e, onClick = { set { it.copy(drawerAnim = e) } }, label = { Text(e.label) }) }
                }
                SwitchRow("Glow behind icons", s.iconGlow) { v -> set { it.copy(iconGlow = v) } }
                SwitchRow("S7RD animation when you unlock the phone", s.unlockIntro) { v -> set { it.copy(unlockIntro = v) } }
                TextButton(onClick = { com.s7rd.launcher.ui.Intro.request() }) { Text("▶ Play it now") }
                Text("Lite mode turns these off automatically on slow phones.", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
            }
        }

        // ---------------- Dock
        if (show("home", "Dock")) item {
            S7rdCard("Dock") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DockStyle.entries.forEach { d -> FilterChip(selected = s.dockStyle == d, onClick = { set { it.copy(dockStyle = d) } }, label = { Text(d.label) }) }
                }
                Text("Apps in dock: ${s.dockCount}", color = Color.White, fontSize = 14.sp)
                Slider(value = s.dockCount.toFloat(), onValueChange = { v -> set { it.copy(dockCount = v.toInt()) } }, valueRange = 3f..7f, steps = 3)
                SwitchRow("Show names under dock icons", s.dockLabels) { v -> set { it.copy(dockLabels = v) } }
            }
        }

        // ---------------- Weather
        if (show("home", "Weather")) item {
            val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) set { it.copy(showWeather = true) } }
            S7rdCard("Weather") {
                SwitchRow("Show weather under the clock", s.showWeather) { v -> set { it.copy(showWeather = v) } }
                if (!Weather.hasPermission(ctx)) TextButton(onClick = { locPerm.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) }) { Text("Allow approximate location for weather") }
                Text("From Open-Meteo, using your approximate location (rounded to about 1 km).", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
            }
        }

        // ---------------- Wallpapers
        if (show("wall", "My Photos Live animated photo wallpaper 3D clock")) item {
            S7rdCard("My Photos Live (animated)") {
                Text("Your photos move with a slow 3D zoom, a light sweep and glowing particles, with a 3D clock on top.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                var sel by remember { mutableStateOf(com.s7rd.launcher.PhotoLive.photo(ctx)) }
                var clock by remember { mutableStateOf(com.s7rd.launcher.PhotoLive.clock(ctx)) }
                var ver by remember { mutableIntStateOf(0) }
                val photos = remember(ver) { com.s7rd.launcher.PhotoLive.photos(ctx) }
                val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null && com.s7rd.launcher.PhotoLive.importPhoto(ctx, uri)) { ver++; sel = com.s7rd.launcher.PhotoLive.photo(ctx); com.s7rd.launcher.PhotoLive.apply(ctx) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Box(Modifier.size(80.dp, 160.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF))
                            .then(if (sel == "cycle") Modifier.border(2.dp, Purple, RoundedCornerShape(14.dp)) else Modifier)
                            .clickable { sel = "cycle"; com.s7rd.launcher.PhotoLive.set(ctx, "photo", "cycle"); com.s7rd.launcher.PhotoLive.apply(ctx) }, contentAlignment = Alignment.Center) {
                            Text("🔀\nAll,\nnew each\nunlock", color = Color.White, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    item {
                        Box(Modifier.size(80.dp, 160.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF))
                            .clickable { pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
                            Text("＋\nPick a\nphoto", color = Color.White, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    items(photos) { src ->
                        val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, src) {
                            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.s7rd.launcher.PhotoLive.decode(ctx, src, 160)?.asImageBitmap() }
                        }
                        Box(Modifier.size(80.dp, 160.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF))
                            .then(if (sel == src) Modifier.border(2.dp, Purple, RoundedCornerShape(14.dp)) else Modifier)
                            .clickable { sel = src; com.s7rd.launcher.PhotoLive.set(ctx, "photo", src); com.s7rd.launcher.PhotoLive.apply(ctx) }) {
                            bmp?.let { androidx.compose.foundation.Image(it, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.matchParentSize()) }
                        }
                    }
                }
                Text("Clock on the wallpaper", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("analog3d" to "3D analog", "digital3d" to "3D digital", "none" to "No clock").forEach { (k, l) ->
                        FilterChip(selected = clock == k, onClick = { clock = k; com.s7rd.launcher.PhotoLive.set(ctx, "clock", k) }, label = { Text(l) })
                    }
                }
                Text("Tip: with a 3D clock on the wallpaper, set the home clock to Minimal or turn it off so you don't see two.", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                val lp = remember { ctx.getSharedPreferences("launcher", 0) }
                var power by remember { mutableStateOf(runCatching { com.s7rd.launcher.LivePower.valueOf(lp.getString("livePower", null)!!) }.getOrDefault(com.s7rd.launcher.LivePower.Auto)) }
                var ripple by remember { mutableStateOf(lp.getBoolean("liveRipple", true)) }
                Text("Live wallpaper battery use", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.s7rd.launcher.LivePower.entries.forEach { m -> FilterChip(selected = power == m, onClick = { power = m; lp.edit().putString("livePower", m.name).apply() }, label = { Text(m.label, fontSize = 12.sp) }) }
                }
                Text(when (power) {
                    com.s7rd.launcher.LivePower.Auto -> "Smooth normally. Switches to Battery saver when the phone's battery saver is on or the battery is at 20% or below."
                    com.s7rd.launcher.LivePower.Smooth -> "30 frames a second. Slows down after a minute without touches."
                    com.s7rd.launcher.LivePower.Balanced -> "20 frames a second. Slows to 2 a second after 25 s without touches."
                    com.s7rd.launcher.LivePower.Saver -> "10 frames a second, and nearly still (1 a second) after 10 s without touches."
                }, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                SwitchRow("Ripple where I touch the home screen", ripple) { v -> ripple = v; lp.edit().putBoolean("liveRipple", v).apply() }
            }
        }
        if (show("wall", "Live scenes animated live wallpapers")) item {
            S7rdCard("Live scenes (animated)") {
                Text("10 moving S7R-d designs in your colour, the same as on the PC. Tap one to use it.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                var cur by remember { mutableStateOf(com.s7rd.launcher.Scenes.current(ctx)) }
                val linked by com.s7rd.launcher.PcLink.status.collectAsStateWithLifecycle()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(com.s7rd.launcher.Scene.entries) { sc ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp).clip(RoundedCornerShape(14.dp)).clickable {
                            cur = sc; com.s7rd.launcher.Scenes.apply(ctx, sc)
                        }) {
                            ScenePreview(sc, Modifier.size(96.dp, 170.dp).clip(RoundedCornerShape(14.dp))
                                .then(if (cur == sc) Modifier.border(2.dp, Purple, RoundedCornerShape(14.dp)) else Modifier))
                            Text(sc.label, color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (linked == com.s7rd.launcher.LinkStatus.Connected) TextButton(onClick = {
                    Actions.toast(ctx, if (com.s7rd.launcher.PcLink.showSceneOnPc(cur)) "${cur.label} on your PC too" else "PC not connected")
                }) { Text("🖥 Show ${cur.label} on PC too") }
            }
        }
        if (show("wall", "Wallpapers")) item {
            S7rdCard("Wallpapers") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        WallTile("Animated 3D", null, live = true) {
                            if (!Actions.start(ctx, Actions.liveWallpaperIntent(ctx)))
                                Actions.startOrToast(ctx, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                        }
                    }
                    items(com.s7rd.launcher.allWallpapers(ctx)) { name ->
                        val thumb by produceState<ImageBitmap?>(null, name) {
                            value = withContext(Dispatchers.IO) {
                                ctx.assets.open("wallpapers/$name.jpg").use {
                                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
                                }
                            }
                        }
                        WallTile(name.replace(Regex("([a-z])([A-Z])"), "$1 $2"), thumb) { pickWallpaper = name }
                    }
                    item {
                        WallTile("From gallery", null) {
                            Actions.startOrToast(ctx, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"))
                        }
                    }
                }
            }
        }

        // ---------------- Colour
        if (show("look", "Colour")) item {
            S7rdCard("Colour") {
                Text("Recolours icons, clock, dock and the whole launcher.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccentColor.entries.forEach { a ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { set { it.copy(accent = a) } }) {
                            Box(
                                Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(a.argb))
                                    .border(if (s.accent == a) 3.dp else 0.dp, Color.White, androidx.compose.foundation.shape.CircleShape),
                            )
                            Text(a.label, color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // ---------------- Clock
        if (show("look", "Clock")) item {
            S7rdCard("Clock") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClockStyle.entries.forEach { c ->
                        FilterChip(selected = s.clockStyle == c, onClick = { set { it.copy(clockStyle = c) } }, label = { Text(c.label) })
                    }
                }
                SwitchRow("Show seconds", s.showClockSeconds) { v -> set { it.copy(showClockSeconds = v) } }
                TextButton(onClick = { Actions.startOrToast(ctx, Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)) }) { Text("Open alarms & timers") }
            }
        }

        // ---------------- Icons
        if (show("look", "Icons")) item {
            S7rdCard("Icons") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconShape.entries.forEach { sh ->
                        FilterChip(selected = s.iconShape == sh, onClick = { set { it.copy(iconShape = sh) } }, label = { Text(sh.label) })
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("3D depth", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = s.icon3D, onCheckedChange = { v -> set { it.copy(icon3D = v) } })
                }
                Text("Icon animation", color = Color.White, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.s7rd.launcher.IconAnim.entries.forEach { a -> FilterChip(selected = s.iconAnim == a, onClick = { set { it.copy(iconAnim = a) } }, label = { Text(a.label) }) }
                }
                Text("Icon pack", color = Color.White, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconPack.entries.forEach { p -> FilterChip(selected = s.iconPack == p, onClick = { set { it.copy(iconPack = p) } }, label = { Text(p.label) }) }
                }
                if (s.iconPack == IconPack.External) {
                    val packs = remember { ExternalIconPacks.installed(ctx) }
                    if (packs.isEmpty()) Text("No icon packs installed. Get one from Play Store (search \"icon pack\"), then pick it here.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    packs.forEach { p ->
                        Row(Modifier.fillMaxWidth().clickable { set { it.copy(externalPack = p.pkg) } }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = s.externalPack == p.pkg, onClick = { set { it.copy(externalPack = p.pkg) } })
                            Text(p.label, color = Color.White)
                        }
                    }
                    TextButton(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=icon%20pack&c=apps"))) }) { Text("Find icon packs") }
                }
                SwitchRow("Show app names", s.showLabels) { v -> set { it.copy(showLabels = v) } }
                Text("Icon size: ${s.iconSize} dp", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("S" to 42, "M" to 54, "L" to 66, "XL" to 80).forEach { (l, v) -> FilterChip(selected = s.iconSize == v, onClick = { set { it.copy(iconSize = v) } }, label = { Text(l) }) }
                }
                Slider(value = s.iconSize.toFloat(), onValueChange = { v -> set { it.copy(iconSize = v.toInt()) } }, valueRange = 32f..96f, steps = 31)
                val preview by vm.dock.collectAsStateWithLifecycle()
                val allApps by vm.apps.collectAsStateWithLifecycle()
                val pv = preview.ifEmpty { allApps }.take(4)
                if (pv.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x22000000)).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) { pv.forEach { a -> AppTile(a, s, s.showLabels, {}) {} } }
                Text("Name size: ${s.labelSize} sp", color = Color.White, fontSize = 14.sp)
                Slider(value = s.labelSize.toFloat(), onValueChange = { v -> set { it.copy(labelSize = v.toInt()) } }, valueRange = 9f..16f, steps = 6)
                Text("Home grid columns", color = Color.White, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (3..6).forEach { n -> FilterChip(selected = s.gridColumns == n, onClick = { set { it.copy(gridColumns = n) } }, label = { Text("$n") }) }
                }
            }
        }

        // ---------------- Gestures
        if (show("home", "Home & gestures")) item {
            S7rdCard("Home & gestures") {
                Text("Navigation", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = s.showFeed && !s.feedRight, onClick = { set { it.copy(showFeed = true, feedRight = false) } }, label = { Text("My Feed on left") })
                    FilterChip(selected = s.showFeed && s.feedRight, onClick = { set { it.copy(showFeed = true, feedRight = true) } }, label = { Text("My Feed on right") })
                    FilterChip(selected = !s.showFeed, onClick = { set { it.copy(showFeed = false) } }, label = { Text("Home screen only") })
                }
                Text(if (s.showFeed) "Swipe ${if (s.feedRight) "left" else "right"} on home to open My Feed." else "No side pages: swiping sideways does nothing.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                SwitchRow("Haptic feedback", s.haptics) { v -> set { it.copy(haptics = v) } }
                SwitchRow("Wallpaper scrolls between pages", s.wallpaperScroll) { v -> set { it.copy(wallpaperScroll = v) } }
                Text("Gesture shortcuts", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                GesturePicker("Tap empty space", s.gTap) { a -> set { it.copy(gTap = a) } }
                GesturePicker("Double-tap", s.gDoubleTap) { a -> set { it.copy(gDoubleTap = a) } }
                GesturePicker("Swipe up", s.gSwipeUp) { a -> set { it.copy(gSwipeUp = a) } }
                GesturePicker("Swipe down", s.gSwipeDown) { a -> set { it.copy(gSwipeDown = a) } }
                GesturePicker("Two-finger swipe down", s.gTwoFingerDown) { a -> set { it.copy(gTwoFingerDown = a) } }
                GesturePicker("Pinch in", s.gPinch) { a -> set { it.copy(gPinch = a) } }
                GesturePicker("Two-finger swipe up", s.gTwoFingerUp) { a -> set { it.copy(gTwoFingerUp = a) } }
                GesturePicker("Two-finger swipe left", s.gTwoFingerLeft) { a -> set { it.copy(gTwoFingerLeft = a) } }
                GesturePicker("Two-finger swipe right", s.gTwoFingerRight) { a -> set { it.copy(gTwoFingerRight = a) } }
                Text("Side panel handle", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.s7rd.launcher.SidePanelSide.entries.forEach { sp -> FilterChip(selected = s.sidePanel == sp, onClick = { set { it.copy(sidePanel = sp) } }, label = { Text(sp.label) }) }
                }
                Text("Tap or drag the glowing handle on the edge to open every S7R-d page and your recent apps.", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                SwitchRow("Use S7R-d Phone & Messages for the phone and SMS icons", s.ownPhoneApps) { v -> set { it.copy(ownPhoneApps = v) } }
                SwitchRow("S7R-d caller ID (needs S7R-d Link with Calls on)", s.callerId) { v -> set { it.copy(callerId = v) } }
            }
        }

        // ---------------- Bars & navigation
        if (show("home", "Top bar, navigation bar & navigation")) item {
            S7rdCard("Top bar, navigation bar & navigation") {
                Text("Top bar & navigation bar style", color = Color.White, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BarStyle.entries.forEach { b -> FilterChip(selected = s.barStyle == b, onClick = { set { it.copy(barStyle = b) } }, label = { Text(b.label) }) }
                }
                SwitchRow("Hide top bar on S7R-d (swipe down to see)", s.hideStatusBar) { v -> set { it.copy(hideStatusBar = v) } }
                SwitchRow("Hide navigation bar on S7R-d (swipe up to see)", s.hideNavBar) { v -> set { it.copy(hideNavBar = v) } }
                SwitchRow("Dark bar icons (for light wallpapers)", s.darkBarIcons) { v -> set { it.copy(darkBarIcons = v) } }
                Text("Phone settings", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { openSystemNavigation(ctx) }, label = { Text("Navigation type") })
                    AssistChip(onClick = { Actions.startOrToast(ctx, Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)) }, label = { Text("Display & notch") })
                    AssistChip(onClick = { Actions.startOrToast(ctx, Intent("android.settings.NOTIFICATION_SETTINGS").takeIf { it.resolveActivity(ctx.packageManager) != null } ?: Intent(android.provider.Settings.ACTION_SETTINGS)) }, label = { Text("Notifications & status bar") })
                    AssistChip(onClick = { expandStatusBar(ctx, true) }, label = { Text("Quick settings") })
                }
                Text("App drawer", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DrawerStyle.entries.forEach { d -> FilterChip(selected = s.drawerStyle == d, onClick = { set { it.copy(drawerStyle = d) } }, label = { Text(d.label) }) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Gestures vs 2/3-button navigation, and which icons the phone's top bar shows, are phone settings: Android lets launchers open those screens but not change them directly.",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }

        // ---------------- App lock
        if (ChatHub.AVAILABLE && show("home", "Chats & badges")) item {
            val on = ChatHub.enabled(ctx)
            S7rdCard("Chats & badges") {
                Text("Read and reply to WhatsApp, Telegram, SMS and more from S7R-d Chats, and show unread counts on icons. Uses notification access; messages stay on this phone.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                SwitchRow("Unread badges on app icons", s.badges) { v -> set { it.copy(badges = v) } }
                TextButton(onClick = { Actions.startOrToast(ctx, ChatHub.settingsIntent(ctx)) }) { Text(if (on) "Notification access: ON ✓ (change)" else "Turn on notification access") }
            }
        }

        if (show("safe", "App lock")) item {
            var setting by remember { mutableStateOf<LockMethod?>(null) }
            setting?.let { m -> SecretDialog(m, onDone = { secret -> AppLock.setSecret(ctx, m, secret); set { it.copy(lockMethod = m) }; setting = null; Actions.toast(ctx, "${m.label} saved") }, onCancel = { setting = null }) }
            S7rdCard("App lock") {
                Text("Choose how locked apps open. Long-press any app › Lock app.", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                LockMethod.entries.forEach { m ->
                    val on = s.lockMethod == m
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (on) Purple.copy(alpha = 0.28f) else Color(0x14FFFFFF))
                            .border(1.dp, if (on) Purple else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable {
                                if (m == LockMethod.Biometric) set { it.copy(lockMethod = m) }
                                else if (AppLock.hasSecret(ctx, m)) set { it.copy(lockMethod = m) } else setting = m
                            }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(when (m) { LockMethod.Biometric -> "☝"; LockMethod.Pin -> "🔢"; LockMethod.Password -> "🔤" }, fontSize = 20.sp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(m.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(when (m) {
                                LockMethod.Biometric -> "Phone's fingerprint or face unlock (falls back to screen lock)"
                                LockMethod.Pin -> "4–8 digits, S7R-d keypad"
                                LockMethod.Password -> "Letters and numbers, at least 4"
                            }, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                        }
                        if (m != LockMethod.Biometric && AppLock.hasSecret(ctx, m)) Text("Change", color = PurpleLight, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { setting = m }.padding(6.dp))
                        if (on) Text(" ✓", color = PurpleLight, fontWeight = FontWeight.Black)
                    }
                }
                if (s.lockMethod != LockMethod.Biometric) SwitchRow("Also allow fingerprint / face", s.lockBio) { v -> set { it.copy(lockBio = v) } }
                SwitchRow("Lock S7R-d settings too", s.lockSettings) { v -> set { it.copy(lockSettings = v) } }
                Text("Lock again after", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Every time", 30 to "30 sec", 60 to "1 min", 300 to "5 min").forEach { (sec, l) ->
                        FilterChip(selected = s.relockSec == sec, onClick = { set { it.copy(relockSec = sec) } }, label = { Text(l, fontSize = 12.sp) })
                    }
                }
                Text("If fingerprint isn't set up, S7R-d asks for your phone's own screen lock instead. Forgot your S7R-d PIN? Tap \"Forgot\" on the lock screen.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                var picking by remember { mutableStateOf(false) }
                TextButton(onClick = { picking = !picking }) { Text(if (picking) "Done choosing" else "🔒 Choose apps to lock") }
                if (picking) {
                    var q by remember { mutableStateOf("") }
                    val all by vm.apps.collectAsStateWithLifecycle()
                    OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Search apps") }, modifier = Modifier.fillMaxWidth())
                    all.filter { q.isBlank() || it.label.contains(q, true) }.take(60).forEach { app ->
                        val on = locked.any { it.key == app.key }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { vm.setLocked(app, !on) }.padding(vertical = 3.dp)) {
                            AppIconImage(app, s, 30); Spacer(Modifier.width(10.dp))
                            Text(app.label, color = Color.White, modifier = Modifier.weight(1f))
                            Switch(checked = on, onCheckedChange = { vm.setLocked(app, it) })
                        }
                    }
                }
                if (locked.isNotEmpty()) Text("Locked apps", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                locked.forEach { app ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        AppIconImage(app, s, 32); Spacer(Modifier.width(10.dp))
                        Text("🔒 " + app.label, color = Color.White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.setLocked(app, false) }) { Text("Unlock") }
                    }
                }
            }
        }

        // ---------------- Profiles & backup
        if (show("more", "Saved setups & backup")) item {
            S7rdCard("Saved setups & backup") {
                Text("Save your current look and layout (icons, colour, clock, home apps, folders, dock) and switch between setups.",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                profiles.forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("⭐ $name", color = Color.White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { Actions.toast(ctx, if (vm.applyProfile(name)) "Switched to $name" else "Couldn't load $name") }) { Text("Use") }
                        TextButton(onClick = { vm.deleteProfile(name) }) { Text("Delete") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(profileName, { profileName = it }, singleLine = true, label = { Text("Setup name") }, modifier = Modifier.weight(1f))
                    TextButton(enabled = profileName.isNotBlank(), onClick = { vm.saveProfile(profileName); Actions.toast(ctx, "Saved ${profileName.trim()}"); profileName = "" }) { Text("Save") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportDoc.launch("S7R-d-backup.json") }) { Text("Back up to file") }
                    OutlinedButton(onClick = { importDoc.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Restore") }
                }
            }
        }

        // ---------------- Hidden apps
        if (hidden.isNotEmpty() && show("safe", "Hidden apps")) item {
            S7rdCard("Hidden apps") {
                hidden.forEach { app ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        AppIconImage(app, s, 36); Spacer(Modifier.width(10.dp))
                        Text(app.label, color = Color.White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.setHidden(app, false) }) { Text("Unhide") }
                    }
                }
            }
        }

        // ---------------- Sounds
        if (show("wall", "S7R-d sounds")) item {
            S7rdCard("S7R-d sounds") {
                if (!canWrite) {
                    Text("To set a sound as your phone's default, allow \"Modify system settings\" for S7R-d.", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                    TextButton(onClick = { Actions.startOrToast(ctx, Sounds.writeSettingsIntent(ctx)) }) { Text("Allow") }
                }
                TONES.groupBy { it.group }.forEach { (group, list) ->
                  Text(group.uppercase(), color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, modifier = Modifier.padding(top = 10.dp))
                  list.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        IconButton(onClick = { Sounds.preview(ctx, t) }) { Icon(Icons.Default.PlayArrow, "Play ${t.title}", tint = PurpleLight) }
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = Color.White)
                            Text(t.kind.label, color = PurpleLight, fontSize = 11.sp)
                        }
                        TextButton(onClick = {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    if (Sounds.canSetDefault(ctx)) Sounds.setDefault(ctx, t) else Sounds.install(ctx, t) != null
                                }
                                Actions.toast(ctx, when {
                                    !ok -> "Couldn't save ${t.title}"
                                    Sounds.canSetDefault(ctx) -> "${t.title} is now your ${t.kind.label.lowercase()}"
                                    else -> "${t.title} added to your ${t.kind.label.lowercase()} sounds"
                                })
                            }
                        }) { Text(if (canWrite) "Use" else "Add") }
                    }
                  }
                }
                TextButton(onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { TONES.count { Sounds.install(ctx, it) != null } }
                        Actions.toast(ctx, "Added $n S7R-d sounds to your phone")
                    }
                }) { Text("Add all to phone sounds") }
            }
        }

        // ---------------- Screensaver
        if (show("wall", "Screensaver")) item {
            S7rdCard("Screensaver") {
                Text("Shows the animated S7R-d logo with a clock while charging or docked. Pick \"S7R-d Screensaver\".", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                TextButton(onClick = { Actions.startOrToast(ctx, Actions.screensaverSettings(), "This phone has no screen saver setting") }) { Text("Open screen saver settings") }
            }
        }

        // ---------------- Accounts
        if (show("safe", "Accounts")) item {
            S7rdCard("Accounts") {
                accounts.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        ProviderBadge(a.provider); Spacer(Modifier.width(10.dp))
                        Text(a.name, color = Color.White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.removeAccount(a) }) { Text("Remove") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { signIn("Google") }) { Text("Google") }
                    OutlinedButton(onClick = { signIn("Microsoft") }) { Text("Microsoft") }
                }
            }
        }

        // ---------------- Privacy
        if (show("safe", "Privacy & safety")) item {
            S7rdCard("Privacy & safety") {
                Text(
                    "• No ads, analytics or trackers. Nothing about you is collected or uploaded.\n" +
                        "• Internet is used only for: weather (Open-Meteo, location rounded to about 1 km, only if you allow location) and the PC link on your own Wi-Fi.\n" +
                        "• Voice uses your phone's own speech service. S7R-d never records audio itself.\n" +
                        "• Accounts, contacts and calendar are read on the phone only, when you allow them.\n" +
                        "• No accessibility service, no notification access, no device admin.\n" +
                        "• Signed with the S7R-d release key.",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, lineHeight = 18.sp,
                )
            }
        }

        // ---------------- Developer
        if (show("more", "About & developer")) item {
            S7rdCard("About & developer") {
                Text("Saghir Ahmad", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Developer · S7R-d Built Different", color = PurpleLight, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        Actions.startOrToast(ctx, Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:sgramdkhn@gmail.com"))
                            .putExtra(Intent.EXTRA_SUBJECT, "S7R-d Built Different"))
                    }) { Text("✉ Email") }
                    OutlinedButton(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:03119270763"))) }) { Text("📞 Call") }
                    OutlinedButton(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/923119270763"))) }) { Text("💬 WhatsApp") }
                }
                Spacer(Modifier.height(6.dp))
                Text("sgramdkhn@gmail.com · 0311 9270763", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
        }

        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Wordmark(size = 18)
                Text("BUILT DIFFERENT · v3.0", color = Purple, fontSize = 10.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Black)
            }
        }
    }

    pickWallpaper?.let { name ->
        AlertDialog(
            onDismissRequest = { pickWallpaper = null },
            title = { Text("Set wallpaper") },
            text = { Text("Use this S7R-d wallpaper on:") },
            confirmButton = {
                Column {
                    listOf(
                        "Home screen" to WallpaperManager.FLAG_SYSTEM,
                        "Lock screen" to WallpaperManager.FLAG_LOCK,
                        "Both" to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
                    ).forEach { (label, flag) ->
                        TextButton(onClick = {
                            pickWallpaper = null
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { runCatching { Actions.applyWallpaper(ctx, name, flag) }.isSuccess }
                                Actions.toast(ctx, if (ok) "Wallpaper set" else "Couldn't set wallpaper")
                            }
                        }) { Text(label) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { pickWallpaper = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WallTile(label: String, thumb: ImageBitmap?, live: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(90.dp, 180.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(PurpleDeep, Ink)))
                .border(1.dp, if (live) Purple else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            when {
                thumb != null -> Image(thumb, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                live -> {
                    Image(painterResource(com.s7rd.launcher.R.drawable.live_thumb), label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Text("LIVE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Purple).padding(horizontal = 6.dp, vertical = 2.dp))
                }
                else -> Text("+", color = PurpleLight, fontSize = 32.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun GesturePicker(label: String, value: GestureAction, onPick: (GestureAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
            Text(value.label + "  ▾", color = PurpleLight, fontSize = 14.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            GestureAction.entries.forEach { a -> DropdownMenuItem(text = { Text(a.label) }, onClick = { open = false; onPick(a) }) }
        }
    }
}


@Composable
private fun SecretDialog(m: LockMethod, onDone: (String) -> Unit, onCancel: () -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    val pin = m == LockMethod.Pin
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (pin) "Set a PIN" else "Set a password") },
        text = {
            Column {
                Text(if (pin) "4 to 8 digits." else "At least 4 characters (letters, numbers).", fontSize = 13.sp)
                val kt = if (pin) androidx.compose.ui.text.input.KeyboardType.NumberPassword else androidx.compose.ui.text.input.KeyboardType.Password
                OutlinedTextField(first, { first = it.take(if (pin) 8 else 64).let { v -> if (pin) v.filter(Char::isDigit) else v }; err = null }, singleLine = true,
                    label = { Text(if (pin) "PIN" else "Password") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = kt))
                OutlinedTextField(second, { second = it.take(if (pin) 8 else 64).let { v -> if (pin) v.filter(Char::isDigit) else v }; err = null }, singleLine = true,
                    label = { Text("Type again") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = kt))
                err?.let { Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                err = when {
                    first.length < 4 -> "Too short"
                    first != second -> "They don't match"
                    else -> null
                }
                if (err == null) onDone(first)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}


/** A small moving preview of a scene (slower and lighter than the real wallpaper). */
@Composable
fun ScenePreview(scene: com.s7rd.launcher.Scene, modifier: Modifier) {
    val accent = Purple.toArgb()
    val r = remember(scene) { com.s7rd.launcher.SceneRenderer(scene, accent) }
    r.setAccent(accent)
    val lite = LocalLite.current
    var t by remember { mutableFloatStateOf(2f) }
    if (!lite) LaunchedEffect(scene) { val start = System.nanoTime(); while (true) { kotlinx.coroutines.delay(66); t = 2f + (System.nanoTime() - start) / 1e9f } }
    androidx.compose.foundation.Canvas(modifier) {
        val tt = t
        drawIntoCanvas { c ->
            val bmp = android.graphics.Bitmap.createBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
            r.draw(android.graphics.Canvas(bmp), tt)
            c.nativeCanvas.drawBitmap(bmp, 0f, 0f, null)
            bmp.recycle()
        }
    }
}
