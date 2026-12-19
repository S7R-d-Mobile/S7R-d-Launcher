package com.s7rd.launcher.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.Actions
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.LauncherViewModel

@Composable
fun AppDrawer(
    vm: LauncherViewModel,
    focusSearch: Boolean,
    initialQuery: String = "",
    onQueryUsed: () -> Unit = {},
    onLaunch: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onCall: (String) -> Unit = {},
    onOpenChats: () -> Unit = {},
) {
    var folderFor by remember { mutableStateOf<AppEntry?>(null) }
    folderFor?.let { AddToFolderDialog(it, vm) { folderFor = null } }
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(initialQuery) { if (initialQuery.isNotBlank()) { query = initialQuery; onQueryUsed() } }
    val commands = LocalCommands.current
    val command = remember(query, apps) {
        if (query.isBlank()) null
        else com.s7rd.launcher.Commands.parse(ctx, query, apps) { com.s7rd.launcher.Contacts.load(ctx) }
            ?.takeIf { it !is com.s7rd.launcher.Command.OpenApp || query.trim().contains(' ') }
    }
    var cat by rememberSaveable { mutableStateOf("All") }
    var swipeDir by remember { mutableIntStateOf(0) }
    val counts by vm.counts.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) { if (focusSearch) runCatching { focus.requestFocus() } }

    val filtered = remember(apps, query, cat, s.drawerSort, counts) {
        val q = query.trim()
        val inCat = apps.filter { cat == "All" || categoryOf(it) == cat }
        if (q.isEmpty()) (if (s.drawerSort == com.s7rd.launcher.DrawerSort.MostUsed) inCat.sortedByDescending { counts[it.key] ?: 0 } else inCat)
        else inCat.filter { it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) }
            .sortedBy { if (it.label.startsWith(q, ignoreCase = true)) 0 else 1 }
    }
    val grouped = remember(filtered, query, s.drawerSort) {
        if (query.isNotBlank() || s.drawerSort == com.s7rd.launcher.DrawerSort.MostUsed) mapOf("" to filtered)
        else filtered.groupBy { it.label.firstOrNull()?.uppercaseChar()?.takeIf(Char::isLetter)?.toString() ?: "#" }
    }

    val pullToClose = remember {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0 && source == NestedScrollSource.UserInput) {
                    pulled += available.y
                    if (pulled > 160f) { pulled = 0f; onClose() }
                } else pulled = 0f
                return Offset.Zero
            }
        }
    }

    fun go() {
        command?.let { keyboard?.hide(); query = ""; commands.run(it); if (it !is com.s7rd.launcher.Command.Calc) onClose(); return }
        val first = filtered.firstOrNull()
        if (first != null) { keyboard?.hide(); query = ""; onLaunch(first) }
        else if (query.isNotBlank()) Actions.startOrToast(ctx, Actions.webSearch(query))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xF21A0E2B), Color(0xF50B0811))))
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)
                .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy > 25f) onClose() } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactSearch(
                query, { query = it }, "Search apps, web or command",
                Modifier.weight(1f), focus = focus, onGo = { go() },
            ) {
                Text("🎙", fontSize = 17.sp, modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable { commands.voice() }.padding(6.dp))
            }
            Text("💬", fontSize = 18.sp, modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable { onOpenChats() }.padding(8.dp))
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Settings, "Launcher settings", tint = PurpleLight) }
        }

        val cats = remember(apps) { listOf("All") + CATEGORIES.filter { c -> apps.any { categoryOf(it) == c } } }
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
            items(cats.size) { i ->
                val c = cats[i]
                FilterChip(selected = cat == c, onClick = { swipeDir = if (i > cats.indexOf(cat)) 1 else -1; cat = c }, label = { Text(c) })
            }
            item {
                FilterChip(selected = s.drawerSort == com.s7rd.launcher.DrawerSort.MostUsed, onClick = {
                    vm.updateSettings { it.copy(drawerSort = if (it.drawerSort == com.s7rd.launcher.DrawerSort.MostUsed) com.s7rd.launcher.DrawerSort.Name else com.s7rd.launcher.DrawerSort.MostUsed) }
                }, label = { Text("★ Most used") })
            }
        }
        Row(Modifier.padding(start = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark(size = 14)
            Text("  ·  ${filtered.size} apps", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
        }

        command?.let { c ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                    .background(Purple.copy(alpha = 0.22f)).clickable { go() }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (c is com.s7rd.launcher.Command.Calc) "🧮" else "⚡", fontSize = 18.sp)
                Text("  ${c.label}", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(if (c is com.s7rd.launcher.Command.Calc) "Copy" else "Run", color = PurpleLight, fontSize = 13.sp)
            }
        }
        if (query.isNotBlank()) {
            Row {
                TextButton(onClick = { Actions.startOrToast(ctx, Actions.webSearch(query)) }) {
                    Text("Search the web for \"$query\"", color = PurpleLight)
                }
                if (query.count { it.isDigit() } >= 3 && query.all { it.isDigit() || it in "+ -()" })
                    TextButton(onClick = { onCall(query.filter { it.isDigit() || it == '+' }) }) { Text("📞 Call $query", color = PurpleLight) }
            }
        }

        // Swipe left / right on the apps to move between categories (works while searching too).
        val catIdx = cats.indexOf(cat).coerceAtLeast(0)
        val swipe = Modifier.pointerInput(cats, cat) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                if (dx < -110f && catIdx < cats.size - 1) { swipeDir = 1; cat = cats[catIdx + 1] }
                else if (dx > 110f && catIdx > 0) { swipeDir = -1; cat = cats[catIdx - 1] }
            }) { _, d -> dx += d }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.Center) {
            cats.forEachIndexed { i, _ -> Box(Modifier.padding(horizontal = 2.dp).size(if (i == catIdx) 14.dp else 5.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(if (i == catIdx) Purple else Color.White.copy(alpha = 0.3f))) }
        }
        androidx.compose.animation.AnimatedContent(cat, modifier = Modifier.fillMaxSize().then(swipe), label = "cat",
            transitionSpec = {
                val d = if (swipeDir >= 0) 1 else -1
                (androidx.compose.animation.slideInHorizontally(tween(220)) { it * d / 3 } + androidx.compose.animation.fadeIn(tween(200))) togetherWith
                    (androidx.compose.animation.slideOutHorizontally(tween(180)) { -it * d / 3 } + androidx.compose.animation.fadeOut(tween(150)))
            }) { _ ->
        LazyVerticalGrid(
            columns = when (s.drawerStyle) {
                com.s7rd.launcher.DrawerStyle.List -> GridCells.Fixed(1)
                com.s7rd.launcher.DrawerStyle.Honeycomb -> GridCells.Fixed(s.gridColumns.coerceIn(4, 6))
                com.s7rd.launcher.DrawerStyle.Compact -> GridCells.Adaptive(minSize = (s.iconSize + 8).dp)
                com.s7rd.launcher.DrawerStyle.Bubbles -> GridCells.Adaptive(minSize = (s.iconSize + 36).dp)
                com.s7rd.launcher.DrawerStyle.Cards -> GridCells.Adaptive(minSize = (s.iconSize + 44).dp)
                else -> GridCells.Adaptive(minSize = (s.iconSize + 30).dp)
            },
            modifier = Modifier.fillMaxSize().nestedScroll(pullToClose),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            grouped.forEach { (letter, list) ->
                if (letter.isNotEmpty()) item(key = "h-$letter", span = { GridItemSpan(maxLineSpan) }) {
                    Text(letter, color = Purple, fontWeight = FontWeight.Black, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 2.dp))
                }
                itemsIndexed(list, key = { _, a -> a.key }) { idx, app ->
                    Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = spring(dampingRatio = 0.8f, stiffness = 500f), fadeOutSpec = tween(120)).drawerItemFx(idx)) {
                    Box(Modifier.drawerDesign(s.drawerStyle, idx, s.gridColumns.coerceIn(4, 6)), contentAlignment = if (s.drawerStyle == com.s7rd.launcher.DrawerStyle.List) Alignment.CenterStart else Alignment.Center) {
                        AppTile(app, s, s.drawerStyle !in setOf(com.s7rd.launcher.DrawerStyle.Bubbles, com.s7rd.launcher.DrawerStyle.Compact), { query = ""; onLaunch(app) }, vm = vm, row = s.drawerStyle == com.s7rd.launcher.DrawerStyle.List) { close ->
                            DropdownMenuItem(text = { Text(if (vm.onHome(app)) "Remove from home" else "Add to home") }, onClick = { close(); vm.toggleHome(app) })
                            DropdownMenuItem(
                                text = { Text(if (vm.inDock(app)) "Remove from dock" else "Add to dock") },
                                enabled = vm.inDock(app) || !vm.dockFull(), onClick = { close(); vm.toggleDock(app) },
                            )
                            DropdownMenuItem(text = { Text("App info") }, onClick = { close(); vm.repo.openAppInfo(app) })
                            DropdownMenuItem(text = { Text(if (vm.isLocked(app)) "🔓 Remove app lock" else "🔒 Lock app") }, onClick = {
                                close(); vm.setLocked(app, !vm.isLocked(app))
                                Actions.toast(ctx, if (vm.isLocked(app)) "${app.label} now asks for fingerprint / PIN" else "${app.label} unlocked")
                            })
                            DropdownMenuItem(text = { Text("📁 Add to folder") }, onClick = { close(); folderFor = app })
                            DropdownMenuItem(text = { Text("Hide app") }, onClick = { close(); vm.setHidden(app, true); Actions.toast(ctx, "${app.label} hidden. Unhide it in Settings.") })
                            DropdownMenuItem(text = { Text("Uninstall") }, onClick = {
                                close()
                                Actions.startOrToast(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                            })
                        }
                    }
                    }
                }
            }
        }
        }
    }
}

val CATEGORIES = listOf("Social", "Games", "Media", "Productivity", "Travel & news", "Tools")

/** Drawer category from the app's Play Store category, with a few name-based fallbacks. */
fun categoryOf(app: AppEntry): String {
    val p = app.packageName.lowercase()
    return when (app.category) {
        android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        android.content.pm.ApplicationInfo.CATEGORY_GAME -> "Games"
        android.content.pm.ApplicationInfo.CATEGORY_AUDIO, android.content.pm.ApplicationInfo.CATEGORY_VIDEO, android.content.pm.ApplicationInfo.CATEGORY_IMAGE -> "Media"
        android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        android.content.pm.ApplicationInfo.CATEGORY_MAPS, android.content.pm.ApplicationInfo.CATEGORY_NEWS -> "Travel & news"
        else -> when {
            listOf("whatsapp", "facebook", "instagram", "telegram", "snapchat", "twitter", "tiktok", "messag", "discord", "linkedin", "reddit").any { it in p } -> "Social"
            listOf("game", "pubg", "freefire", "roblox", "minecraft").any { it in p } -> "Games"
            listOf("music", "video", "youtube", "spotify", "netflix", "camera", "photo", "gallery").any { it in p } -> "Media"
            listOf("docs", "office", "sheets", "drive", "mail", "calendar", "notes", "keep").any { it in p } -> "Productivity"
            listOf("maps", "uber", "careem", "news", "travel").any { it in p } -> "Travel & news"
            else -> "Tools"
        }
    }
}


/** How the app list is opening right now (style + progress 0..1). */
data class DrawerFx(val anim: com.s7rd.launcher.DrawerAnim, val p: Float)
val LocalDrawerFx = androidx.compose.runtime.staticCompositionLocalOf { DrawerFx(com.s7rd.launcher.DrawerAnim.Slide, 1f) }

/** Bubbles: each icon pops up one after another from below; Float: icons drift in at slightly different speeds. */
@Composable
fun Modifier.drawerItemFx(index: Int): Modifier {
    val fx = LocalDrawerFx.current
    if (fx.p >= 1f) return this
    return when (fx.anim) {
        com.s7rd.launcher.DrawerAnim.Bubbles -> this.graphicsLayer {
            val delay = (index.coerceAtMost(24)) * 0.025f
            val k = ((fx.p - delay) / (1f - 0.6f)).coerceIn(0f, 1f)
            val pop = if (k < 0.7f) k / 0.7f * 1.15f else 1.15f - (k - 0.7f) / 0.3f * 0.15f
            scaleX = pop; scaleY = pop; alpha = k.coerceAtMost(1f); translationY = (1 - k) * 260f
        }
        com.s7rd.launcher.DrawerAnim.Float -> this.graphicsLayer {
            val k = fx.p; translationY = (1 - k) * (60f + (index % 5) * 30f); alpha = k
        }
        else -> this
    }
}

/** Visual designs for the app drawer: glass cards, honeycomb rows, floating bubbles. */
@Composable
fun Modifier.drawerDesign(style: com.s7rd.launcher.DrawerStyle, idx: Int, cols: Int): Modifier = when (style) {
    com.s7rd.launcher.DrawerStyle.Cards -> this.padding(5.dp).clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(Color(0x2EFFFFFF), Color(0x0FFFFFFF))))
        .border(1.dp, Brush.linearGradient(listOf(Purple.copy(alpha = 0.7f), Color(0x22FFFFFF))), RoundedCornerShape(20.dp)).padding(vertical = 8.dp)
    com.s7rd.launcher.DrawerStyle.Honeycomb -> {
        val odd = (idx / cols) % 2 == 1
        this.graphicsLayer { translationX = if (odd) size.width * 0.25f else -size.width * 0.15f; translationY = -(idx / cols) * size.height * 0.12f }
    }
    com.s7rd.launcher.DrawerStyle.Bubbles -> {
        val lite = LocalLite.current
        val bob = if (lite) 0f else rememberInfiniteTransition(label = "bob").animateFloat(-1f, 1f, infiniteRepeatable(tween(1800 + (idx % 5) * 260), RepeatMode.Reverse), label = "b").value
        this.padding(6.dp).graphicsLayer { translationY = bob * 6f }.clip(CircleShape)
            .background(Brush.radialGradient(listOf(Purple.copy(alpha = 0.35f), Color(0x14FFFFFF)))).border(1.dp, Color(0x40FFFFFF), CircleShape).padding(10.dp)
    }
    else -> this
}
