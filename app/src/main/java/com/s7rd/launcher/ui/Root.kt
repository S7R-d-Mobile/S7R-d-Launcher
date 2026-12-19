package com.s7rd.launcher.ui

import androidx.compose.animation.core.animateFloat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.Actions
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.isLite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun LauncherRoot(vm: LauncherViewModel, homePressed: Flow<Unit>) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsUnlocked by remember { mutableStateOf(false) }
    val ctx0 = LocalContext.current
    // Optional lock on S7R-d settings: ask first, then show.
    LaunchedEffect(settingsOpen) {
        if (!settingsOpen) { settingsUnlocked = false; return@LaunchedEffect }
        val act = ctx0 as? androidx.fragment.app.FragmentActivity
        if (vm.settings.value.lockSettings && !settingsUnlocked && act != null) {
            settingsOpen = false
            com.s7rd.launcher.AppLock.authenticate(act, "S7R-d settings", "__settings") { settingsUnlocked = true; settingsOpen = true }
        }
    }
    var linkOpen by rememberSaveable { mutableStateOf(false) }
    var tool by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.openTool.collect { tool = it } }
    var msgTo by rememberSaveable { mutableStateOf("") }
    val scope0 = rememberCoroutineScope()
    var pagerRef: androidx.compose.foundation.pager.PagerState? = null
    val feedPage = if (!settings.showFeed) -1 else if (settings.feedRight) 1 else 0
    var sideOpenReq by remember { mutableIntStateOf(0) }
    val openTool: (String) -> Unit = { t -> when (t) {
        "feed" -> if (feedPage >= 0) scope0.launch { pagerRef?.animateScrollToPage(feedPage) } else Unit
        "side" -> sideOpenReq++
        else -> tool = t
    } }
    var drawerFocusSearch by remember { mutableStateOf(false) }
    val pages = if (settings.showFeed) 2 else 1
    val homePage = if (settings.showFeed && settings.feedRight) 0 else pages - 1
    val pager = rememberPagerState(initialPage = homePage) { pages }
    pagerRef = pager
    // Wallpaper scrolling: move the wallpaper as you swipe between the feed and home pages.
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(settings.wallpaperScroll, pages) {
        val wm = android.app.WallpaperManager.getInstance(view.context)
        androidx.compose.runtime.snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collect { pos ->
            val token = view.windowToken ?: return@collect
            val x = if (!settings.wallpaperScroll || pages < 2) 0.5f else (pos / (pages - 1)).coerceIn(0f, 1f)
            runCatching { wm.setWallpaperOffsetSteps(if (pages > 1) 1f / (pages - 1) else 1f, 1f); wm.setWallpaperOffsets(token, x, 0.5f) }
        }
    }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    LaunchedEffect(Unit) {
        homePressed.collect {
            drawerOpen = false; settingsOpen = false; linkOpen = false; tool = null
            scope.launch { pager.animateScrollToPage(homePage) }
        }
    }
    LaunchedEffect(pages, homePage) { if (pager.currentPage != homePage) pager.scrollToPage(homePage) }

    // A home screen never "backs out": Back closes whatever is open, then returns to home.
    BackHandler(enabled = true) {
        when {
            tool != null -> tool = null
            linkOpen -> linkOpen = false
            settingsOpen -> settingsOpen = false
            drawerOpen -> drawerOpen = false
            pager.currentPage != homePage -> scope.launch { pager.animateScrollToPage(homePage) }
        }
    }

    val launch: (com.s7rd.launcher.AppEntry) -> Unit = { app ->
        val go = { if (!vm.launch(app)) Actions.toast(ctx, "Can't open ${app.label}") }
        val act = ctx as? androidx.fragment.app.FragmentActivity
        if (vm.isLocked(app) && act != null) com.s7rd.launcher.AppLock.authenticate(act, app.label, app.key) { go() } else go()
    }

    var drawerQuery by remember { mutableStateOf("") }
    val launchApp = launch
    val host = remember(vm) {
        object : com.s7rd.launcher.Commands.Host {
            override val vm: LauncherViewModel = vm
            override fun launch(app: com.s7rd.launcher.AppEntry) = launchApp(app)
            override fun call(number: String) { msgTo = number; tool = "dialer" }
            override fun message(number: String) { msgTo = number; tool = "messages" }
            override fun tool(name: String) { when (name) { "settings" -> settingsOpen = true; "link" -> linkOpen = true; else -> openTool(name) } }
        }
    }
    val commands = rememberCommandRunner(host) { text -> drawerQuery = text; drawerFocusSearch = true; drawerOpen = true }

    SideEffect { accentState.value = settings.accent }
    // Top bar / navigation bar: hide or show on S7R-d screens, light or dark icons.
    val viewForBars = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(settings.hideStatusBar, settings.hideNavBar, settings.darkBarIcons) {
        val win = (viewForBars.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val c = androidx.core.view.WindowCompat.getInsetsController(win, viewForBars)
        c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (settings.hideStatusBar) c.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars()) else c.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        if (settings.hideNavBar) c.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars()) else c.show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        c.isAppearanceLightStatusBars = settings.darkBarIcons
        c.isAppearanceLightNavigationBars = settings.darkBarIcons
    }
    val lite = remember(settings.liteMode) { settings.isLite(ctx) }
    // Snappy page transitions: 160 ms instead of the default ~400 ms spring.
    val fast = androidx.compose.animation.core.tween<Float>(if (lite) 90 else 160)
    val fastI = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)
    // Stop the animated HUD while something covers the home page, so the open page gets the whole CPU/GPU.
    val covered = drawerOpen || settingsOpen || linkOpen || tool != null || pager.currentPage != homePage
    // Let the wallpaper follow the home pages (parallax on S7R-d live wallpapers and on wide pictures).
    val rootView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(pager, pages) {
        val wpm = android.app.WallpaperManager.getInstance(ctx)
        androidx.compose.runtime.snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collect { pos ->
            val token = rootView.windowToken ?: return@collect
            val step = if (pages > 1) 1f / (pages - 1) else 0f
            runCatching { wpm.setWallpaperOffsetSteps(step, 0f); wpm.setWallpaperOffsets(token, if (pages > 1) (pos / (pages - 1)).coerceIn(0f, 1f) else 0.5f, 0.5f) }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalCommands provides commands, LocalLite provides lite, LocalPaused provides covered) {
    MaterialTheme(colorScheme = s7rdColors()) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = pages > 1) { page ->
              androidx.compose.foundation.layout.Box(Modifier.pageEffect(pager, page, if (settings.isLite(ctx)) com.s7rd.launcher.PageEffect.Flat else settings.pageEffect)) {
                if (page == feedPage) {
                    FeedPage(vm = vm, visible = pager.currentPage == feedPage, onLaunch = launch, onOpenSettings = { settingsOpen = true }, onOpenLink = { linkOpen = true }, onTool = openTool)
                } else {
                    HomePage(
                        vm = vm,
                        onOpenDrawer = { search -> drawerFocusSearch = search; drawerOpen = true },
                        onOpenSettings = { settingsOpen = true },
                        onLaunch = launch,
                        onTool = openTool,
                    )
                }
              }
            }
            SidePanel(vm, settings.sidePanel, visible = !covered, openRequest = sideOpenReq, onTool = openTool, onLaunch = launch, onSettings = { settingsOpen = true })
            val dAnim = if (lite) com.s7rd.launcher.DrawerAnim.Slide else settings.drawerAnim
            AnimatedVisibility(
                visible = drawerOpen,
                enter = when (dAnim) {
                    com.s7rd.launcher.DrawerAnim.Slide -> if (lite) fadeIn(fast) else slideInVertically(fastI) { it / 6 } + fadeIn(fast)
                    com.s7rd.launcher.DrawerAnim.Rise -> slideInVertically(androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it }
                    else -> fadeIn(androidx.compose.animation.core.tween(200))
                },
                exit = when (dAnim) {
                    com.s7rd.launcher.DrawerAnim.Rise -> slideOutVertically(androidx.compose.animation.core.tween(200)) { it }
                    com.s7rd.launcher.DrawerAnim.Slide -> if (lite) fadeOut(fast) else slideOutVertically(fastI) { it / 6 } + fadeOut(fast)
                    else -> fadeOut(androidx.compose.animation.core.tween(160))
                },
            ) {
              val dp by transition.animateFloat(
                  transitionSpec = { if (dAnim == com.s7rd.launcher.DrawerAnim.Bubbles) androidx.compose.animation.core.tween(520) else androidx.compose.animation.core.spring(0.7f, 300f) },
                  label = "drawerFx",
              ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
              androidx.compose.runtime.CompositionLocalProvider(LocalDrawerFx provides DrawerFx(dAnim, dp)) {
              androidx.compose.foundation.layout.Box(Modifier.graphicsLayer {
                  when (dAnim) {
                      com.s7rd.launcher.DrawerAnim.Spin -> { val k = dp; rotationZ = (1 - k) * -120f; scaleX = 0.4f + 0.6f * k; scaleY = 0.4f + 0.6f * k }
                      com.s7rd.launcher.DrawerAnim.Float -> { translationY = (1 - dp) * 160f; rotationX = (1 - dp) * 18f; cameraDistance = 12f * density; scaleX = 0.92f + 0.08f * dp; scaleY = 0.92f + 0.08f * dp }
                      else -> Unit
                  }
              }) {
                AppDrawer(
                    vm = vm,
                    focusSearch = drawerFocusSearch,
                    initialQuery = drawerQuery,
                    onQueryUsed = { drawerQuery = "" },
                    onLaunch = { launch(it); drawerOpen = false },
                    onClose = { drawerOpen = false; drawerQuery = "" },
                    onOpenSettings = { settingsOpen = true },
                    onCall = { n -> msgTo = n; tool = "dialer" },
                    onOpenChats = { tool = "chats" },
                )
              }
              }
            }
            AnimatedVisibility(
                visible = settingsOpen && (!settings.lockSettings || settingsUnlocked),
                enter = if (lite) fadeIn(fast) else slideInHorizontally(fastI) { it / 4 } + fadeIn(fast),
                exit = if (lite) fadeOut(fast) else slideOutHorizontally(fastI) { it / 4 } + fadeOut(fast),
            ) {
                SettingsScreen(vm = vm, onClose = { settingsOpen = false }, onOpenLink = { linkOpen = true })
            }
            AnimatedVisibility(
                visible = linkOpen,
                enter = if (lite) fadeIn(fast) else slideInHorizontally(fastI) { it / 4 } + fadeIn(fast),
                exit = if (lite) fadeOut(fast) else slideOutHorizontally(fastI) { it / 4 } + fadeOut(fast),
            ) {
                LinkScreen(vm = vm, onClose = { linkOpen = false })
            }
            AnimatedVisibility(
                visible = tool != null,
                enter = if (lite) fadeIn(fast) else slideInVertically(fastI) { it / 6 } + fadeIn(fast),
                exit = if (lite) fadeOut(fast) else slideOutVertically(fastI) { it / 6 } + fadeOut(fast),
            ) {
                when (tool) {
                    "dialer" -> PhoneApp(initial = msgTo, onClose = { tool = null; msgTo = "" }, onMessage = { n -> msgTo = n; tool = "messages" })
                    "messages" -> MessagesApp(msgTo, onClose = { tool = null; msgTo = "" })
                    "chats" -> ChatsScreen(vm, onClose = { tool = null })
                    "widgets" -> WidgetPicker(onClose = { tool = null })
                    "care" -> CareScreen(onClose = { tool = null })
                    "network" -> NetworkScreen(onClose = { tool = null })
                    "player" -> MediaScreen(onClose = { tool = null })
                    "activity" -> ActivityScreen(vm, onClose = { tool = null })
                    "qr" -> QrScreen(onClose = { tool = null }, onOpenLink = { tool = null; linkOpen = true })
                }
            }
            SystemBars(settings.barStyle)
            RingOverlay()
            PcScreenOverlay()
            IntroOverlay(settings.unlockIntro, lite) { scope.launch { if (pager.currentPage != homePage) pager.scrollToPage(homePage) } }
            val lockReq by com.s7rd.launcher.AppLock.pending.collectAsStateWithLifecycle()
            lockReq?.let { LockScreen(it) }
        }
    }
    }
}


/** Launcher-style page swipe effects, driven by how far each page is from the centre. */
private fun Modifier.pageEffect(pager: androidx.compose.foundation.pager.PagerState, page: Int, fx: com.s7rd.launcher.PageEffect): Modifier =
    if (fx == com.s7rd.launcher.PageEffect.Flat) this else this.graphicsLayer {
        val off = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
        val a = kotlin.math.abs(off)
        when (fx) {
            com.s7rd.launcher.PageEffect.Cube -> {
                cameraDistance = 14f * density
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (off < 0) 0f else 1f, 0.5f)
                rotationY = -off * 70f
            }
            com.s7rd.launcher.PageEffect.Depth -> {
                val sc = 1f - 0.18f * a; scaleX = sc; scaleY = sc; alpha = 1f - 0.5f * a
            }
            com.s7rd.launcher.PageEffect.Zoom -> {
                val sc = 1f + 0.25f * a; scaleX = sc; scaleY = sc; alpha = 1f - a
            }
            com.s7rd.launcher.PageEffect.Fade -> { alpha = 1f - a; translationX = off * size.width }
            com.s7rd.launcher.PageEffect.Flip -> {
                cameraDistance = 14f * density; rotationY = off * 180f; alpha = if (a > 0.5f) 0f else 1f; translationX = off * size.width
            }
            else -> Unit
        }
    }
