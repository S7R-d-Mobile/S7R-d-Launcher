package com.s7rd.launcher

import android.content.SharedPreferences

enum class IconShape(val label: String) { Circle("Circle"), Squircle("Squircle"), Rounded("Rounded"), Square("Square"), Teardrop("Teardrop"), Hexagon("Hexagon"), Diamond("Diamond"), Shield("Shield"), Leaf("Leaf"), Pebble("Pebble") }
enum class IconAnim(val label: String) { Off("Still"), Shine("Shine"), Float("Float"), Pulse("Pulse glow") }
enum class ClockStyle(val label: String) {
    Hud("S7R-d HUD"), Glow("Glow"), Analog("Analog"), Stacked("Stacked"), Minimal("Minimal"),
    Crown("Luxury gold"), Ceramic("Ceramic"), Racing("Racing chrono"), Diver("Diver"), Pilot("Pilot"),
    Flip("Flip digital"), Segment("LCD digital"), Analog3D("3D analog"), Digital3D("3D digital"),
}
enum class IconPack(val label: String) { S7rd("S7R-d 3D + auto"), System("Original"), Mono("Mono themed"), External("Installed icon pack") }

/** Accent colours. hue = degrees to rotate the purple S7R-d icon art; null = greyscale. */
enum class AccentColor(val label: String, val argb: Long, val hue: Float?) {
    Purple("Purple", 0xFFA855F7, 0f), Blue("Blue", 0xFF3B82F6, -54f), Cyan("Cyan", 0xFF06B6D4, -82f),
    Green("Green", 0xFF22C55E, -129f), Gold("Gold", 0xFFEAB308, 134f), Orange("Orange", 0xFFF97316, 114f),
    Red("Red", 0xFFEF4444, 89f), Pink("Pink", 0xFFEC4899, 59f), Silver("Silver", 0xFFCBD5E1, null),
    Indigo("Indigo", 0xFF6366F1, -32f), Violet("Violet", 0xFF8B5CF6, -13f), Magenta("Magenta", 0xFFD946EF, 21f),
    Rose("Rose", 0xFFF43F5E, 79f), Crimson("Crimson", 0xFFDC143C, 77f), Coral("Coral", 0xFFFF7F50, 105f),
    Amber("Amber", 0xFFF59E0B, 127f), Lime("Lime", 0xFF84CC16, 174f), Mint("Mint", 0xFF34D399, -113f),
    Teal("Teal", 0xFF14B8A6, -98f), Sky("Sky", 0xFF0EA5E9, -72f), White("Pearl", 0xFFF8FAFC, null),
}

fun AccentColor.hex() = "#%06x".format(argb and 0xFFFFFF)

/** Closest accent preset to a colour like "#a46bff" sent by the PC app. */
fun nearestAccent(hex: String): AccentColor? = runCatching {
    val c = android.graphics.Color.parseColor(hex)
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }
    if (hsv[1] < 0.2f) return AccentColor.Silver
    AccentColor.entries.filter { it.hue != null }.minBy { a ->
        val h = FloatArray(3).also { android.graphics.Color.colorToHSV(a.argb.toInt(), it) }[0]
        val d = kotlin.math.abs(h - hsv[0]); minOf(d, 360 - d)
    }
}.getOrNull()

enum class BarStyle(val label: String) { Glow("Accent glow"), Pattern("Grid pattern"), Solid("Solid dark"), Clear("See-through") }
enum class DrawerStyle(val label: String) { Grid("Grid"), List("List"), Cards("Glass cards"), Honeycomb("Honeycomb"), Bubbles("Bubbles"), Compact("Compact") }
enum class DrawerSort(val label: String) { Name("A–Z"), MostUsed("Most used") }
enum class DockStyle(val label: String) { Glass("Glass"), Accent("Accent"), Floating("Floating"), Line("Minimal line") }
enum class SidePanelSide(val label: String) { Right("Right edge"), Left("Left edge"), Off("Off") }

enum class GestureAction(val label: String) {
    Voice("Voice command"), Chats("Chats inbox"),
    Drawer("App drawer"), Search("Search"), Notifications("Notifications"), QuickSettings("Quick settings"),
    NextWallpaper("Next wallpaper"), Phone("Phone pad"), Message("New message"), Qr("QR scanner"),
    Torch("Torch on/off"), Settings("Launcher settings"), Feed("Feed page"),
    Player("Music & video player"), Network("Network page"), Activity("My activity"), Care("Device Care"), Side("Side panel"), Nothing("Nothing")
}

enum class Skin(val label: String, val blurb: String) {
    S7rd("S7R-d", "HUD home, 3D icons, glow"),
    Glass("iPhone-style", "Widgets on top, app grid, frosted dock"),
    Pure("Android-style", "At-a-glance, round icons, search bar"),
    Desk("Windows 11-style", "Desktop icons, taskbar and start menu"),
    Term("Linux terminal", "Hacker-style terminal: green on black, type commands"),
    Cards("Glass Cards", "Clock, weather and meters on glass cards"),
    Orbit("Orbit", "Your apps circling the S7R-d bolt"),
    Minimal("Minimal Text", "Big clean words, no icons"),
    Cockpit("HUD Cockpit", "Dashboard gauges around your apps"),
}
enum class LockMethod(val label: String) { Biometric("Fingerprint / face"), Pin("Number PIN"), Password("Letters password") }
enum class PageEffect(val label: String) { Flat("Flat"), Cube("Cube"), Depth("Depth"), Zoom("Zoom"), Fade("Fade"), Flip("Flip") }
enum class OpenAnim(val label: String) { Zoom("Zoom from icon"), Reveal("Circle reveal"), Off("Phone default") }
enum class DrawerAnim(val label: String) { Slide("Slide"), Rise("From bottom"), Spin("Spin"), Float("Float"), Bubbles("Bubbles") }
enum class LiteMode(val label: String) { Auto("Auto"), On("On"), Off("Off") }

enum class SwipeDown(val label: String) { Notifications("Notifications"), QuickSettings("Quick settings"), Search("App search"), Nothing("Nothing") }

data class Settings(
    val iconShape: IconShape = IconShape.Squircle,
    val iconPack: IconPack = IconPack.S7rd,
    val accent: AccentColor = AccentColor.Purple,
    val iconSize: Int = 54,
    val gridColumns: Int = 4,
    val showLabels: Boolean = true,
    val showFeed: Boolean = true,
    val feedRight: Boolean = false,
    val doubleTapLock: Boolean = true,
    val swipeDown: SwipeDown = SwipeDown.Notifications,
    val showClockSeconds: Boolean = false,
    val clockStyle: ClockStyle = ClockStyle.Hud,
    val haptics: Boolean = true,
    val badges: Boolean = true,
    val syncPcTheme: Boolean = true,
    val barStyle: BarStyle = BarStyle.Glow,
    val drawerStyle: DrawerStyle = DrawerStyle.Grid,
    val drawerSort: DrawerSort = DrawerSort.Name,
    val dockStyle: DockStyle = DockStyle.Glass,
    val dockCount: Int = 5,
    val dockLabels: Boolean = false,
    val externalPack: String? = null,
    val wallpaperScroll: Boolean = true,
    val showWeather: Boolean = true,
    val gTap: GestureAction = GestureAction.Drawer,
    val drawerAnim: DrawerAnim = DrawerAnim.Bubbles,
    val gDoubleTap: GestureAction = GestureAction.Search,
    val gSwipeUp: GestureAction = GestureAction.Drawer,
    val gSwipeDown: GestureAction = GestureAction.Notifications,
    val gPinch: GestureAction = GestureAction.Settings,
    val gTwoFingerDown: GestureAction = GestureAction.QuickSettings,
    val gTwoFingerUp: GestureAction = GestureAction.Player,
    val gTwoFingerLeft: GestureAction = GestureAction.Phone,
    val gTwoFingerRight: GestureAction = GestureAction.Message,
    val sidePanel: SidePanelSide = SidePanelSide.Right,
    val skin: Skin = Skin.S7rd,
    val liteMode: LiteMode = LiteMode.Auto,
    val lockMethod: LockMethod = LockMethod.Biometric,
    val lockBio: Boolean = true,
    val lockSettings: Boolean = false,
    val relockSec: Int = 30,
    val hideStatusBar: Boolean = false,
    val hideNavBar: Boolean = false,
    val darkBarIcons: Boolean = false,
    val labelSize: Int = 12,
    val pageEffect: PageEffect = PageEffect.Depth,
    val openAnim: OpenAnim = OpenAnim.Zoom,
    val iconGlow: Boolean = true,
    val unlockIntro: Boolean = true,
    val ownPhoneApps: Boolean = true,
    val icon3D: Boolean = true,
    val iconAnim: IconAnim = IconAnim.Shine,
    val callerId: Boolean = true,
) {
    fun save(p: SharedPreferences) = p.edit()
        .putString("iconShape", iconShape.name).putString("iconPack", iconPack.name).putString("accent", accent.name)
        .putInt("iconSize", iconSize).putInt("gridColumns", gridColumns)
        .putBoolean("showLabels", showLabels).putBoolean("showFeed", showFeed).putBoolean("feedRight", feedRight)
        .putBoolean("doubleTapLock", doubleTapLock).putString("swipeDown", swipeDown.name)
        .putBoolean("showClockSeconds", showClockSeconds)
        .putString("clockStyle", clockStyle.name).putBoolean("haptics", haptics).putBoolean("badges", badges).putBoolean("syncPcTheme", syncPcTheme)
        .putString("barStyle", barStyle.name).putString("drawerStyle", drawerStyle.name)
        .putString("drawerSort", drawerSort.name).putString("dockStyle", dockStyle.name).putInt("dockCount", dockCount)
        .putBoolean("dockLabels", dockLabels).putString("externalPack", externalPack).putBoolean("wallpaperScroll", wallpaperScroll)
        .putBoolean("showWeather", showWeather).putString("gDoubleTap", gDoubleTap.name).putString("gTap", gTap.name).putString("drawerAnim", drawerAnim.name).putString("gSwipeUp", gSwipeUp.name)
        .putString("gSwipeDown", gSwipeDown.name).putString("gPinch", gPinch.name).putString("gTwoFingerDown", gTwoFingerDown.name)
        .putString("skin", skin.name).putString("liteMode", liteMode.name)
        .putString("lockMethod", lockMethod.name).putBoolean("lockBio", lockBio).putBoolean("lockSettings", lockSettings).putInt("relockSec", relockSec)
        .putBoolean("hideStatusBar", hideStatusBar).putBoolean("hideNavBar", hideNavBar).putBoolean("darkBarIcons", darkBarIcons)
        .putInt("labelSize", labelSize).putString("pageEffect", pageEffect.name).putString("openAnim", openAnim.name).putBoolean("iconGlow", iconGlow).putBoolean("unlockIntro", unlockIntro).putString("gTwoFingerUp", gTwoFingerUp.name).putString("gTwoFingerLeft", gTwoFingerLeft.name).putString("gTwoFingerRight", gTwoFingerRight.name).putString("sidePanel", sidePanel.name).putBoolean("ownPhoneApps", ownPhoneApps).putBoolean("icon3D", icon3D).putString("iconAnim", iconAnim.name).putBoolean("callerId", callerId).apply()

    companion object {
        private fun ga(p: SharedPreferences, k: String, d: GestureAction) =
            runCatching { GestureAction.valueOf(p.getString(k, null)!!) }.getOrDefault(d)

        fun load(p: SharedPreferences) = Settings().let { d ->
            Settings(
                iconShape = runCatching { IconShape.valueOf(p.getString("iconShape", null)!!) }.getOrDefault(d.iconShape),
                iconPack = runCatching { IconPack.valueOf(p.getString("iconPack", null)!!) }.getOrDefault(d.iconPack),
                accent = runCatching { AccentColor.valueOf(p.getString("accent", null)!!) }.getOrDefault(d.accent),
                iconSize = p.getInt("iconSize", d.iconSize),
                gridColumns = p.getInt("gridColumns", d.gridColumns),
                showLabels = p.getBoolean("showLabels", d.showLabels),
                showFeed = p.getBoolean("showFeed", d.showFeed),
                feedRight = p.getBoolean("feedRight", d.feedRight),
                doubleTapLock = p.getBoolean("doubleTapLock", d.doubleTapLock),
                swipeDown = runCatching { SwipeDown.valueOf(p.getString("swipeDown", null)!!) }.getOrDefault(d.swipeDown),
                showClockSeconds = p.getBoolean("showClockSeconds", d.showClockSeconds),
                clockStyle = runCatching { ClockStyle.valueOf(p.getString("clockStyle", null)!!) }.getOrDefault(d.clockStyle),
                haptics = p.getBoolean("haptics", d.haptics),
                badges = p.getBoolean("badges", d.badges),
                syncPcTheme = p.getBoolean("syncPcTheme", d.syncPcTheme),
                barStyle = runCatching { BarStyle.valueOf(p.getString("barStyle", null)!!) }.getOrDefault(d.barStyle),
                drawerStyle = runCatching { DrawerStyle.valueOf(p.getString("drawerStyle", null)!!) }.getOrDefault(d.drawerStyle),
                drawerSort = runCatching { DrawerSort.valueOf(p.getString("drawerSort", null)!!) }.getOrDefault(d.drawerSort),
                dockStyle = runCatching { DockStyle.valueOf(p.getString("dockStyle", null)!!) }.getOrDefault(d.dockStyle),
                dockCount = p.getInt("dockCount", d.dockCount),
                dockLabels = p.getBoolean("dockLabels", d.dockLabels),
                externalPack = p.getString("externalPack", null),
                wallpaperScroll = p.getBoolean("wallpaperScroll", d.wallpaperScroll),
                showWeather = p.getBoolean("showWeather", d.showWeather),
                gDoubleTap = ga(p, "gDoubleTap", d.gDoubleTap), gTap = ga(p, "gTap", d.gTap),
                drawerAnim = runCatching { DrawerAnim.valueOf(p.getString("drawerAnim", null)!!) }.getOrDefault(d.drawerAnim), gSwipeUp = ga(p, "gSwipeUp", d.gSwipeUp),
                gSwipeDown = ga(p, "gSwipeDown", d.gSwipeDown), gPinch = ga(p, "gPinch", d.gPinch),
                gTwoFingerDown = ga(p, "gTwoFingerDown", d.gTwoFingerDown),
                skin = runCatching { Skin.valueOf(p.getString("skin", null)!!) }.getOrDefault(d.skin),
                liteMode = runCatching { LiteMode.valueOf(p.getString("liteMode", null)!!) }.getOrDefault(d.liteMode),
                lockMethod = runCatching { LockMethod.valueOf(p.getString("lockMethod", null)!!) }.getOrDefault(d.lockMethod),
                lockBio = p.getBoolean("lockBio", d.lockBio),
                lockSettings = p.getBoolean("lockSettings", d.lockSettings),
                relockSec = p.getInt("relockSec", d.relockSec),
                hideStatusBar = p.getBoolean("hideStatusBar", d.hideStatusBar),
                hideNavBar = p.getBoolean("hideNavBar", d.hideNavBar),
                darkBarIcons = p.getBoolean("darkBarIcons", d.darkBarIcons),
                labelSize = p.getInt("labelSize", d.labelSize),
                pageEffect = runCatching { PageEffect.valueOf(p.getString("pageEffect", null)!!) }.getOrDefault(d.pageEffect),
                openAnim = runCatching { OpenAnim.valueOf(p.getString("openAnim", null)!!) }.getOrDefault(d.openAnim),
                iconGlow = p.getBoolean("iconGlow", d.iconGlow),
                unlockIntro = p.getBoolean("unlockIntro", d.unlockIntro),
                ownPhoneApps = p.getBoolean("ownPhoneApps", d.ownPhoneApps),
                icon3D = p.getBoolean("icon3D", d.icon3D),
                iconAnim = runCatching { IconAnim.valueOf(p.getString("iconAnim", null)!!) }.getOrDefault(d.iconAnim),
                gTwoFingerUp = runCatching { GestureAction.valueOf(p.getString("gTwoFingerUp", null)!!) }.getOrDefault(d.gTwoFingerUp),
                gTwoFingerLeft = runCatching { GestureAction.valueOf(p.getString("gTwoFingerLeft", null)!!) }.getOrDefault(d.gTwoFingerLeft),
                gTwoFingerRight = runCatching { GestureAction.valueOf(p.getString("gTwoFingerRight", null)!!) }.getOrDefault(d.gTwoFingerRight),
                sidePanel = runCatching { SidePanelSide.valueOf(p.getString("sidePanel", null)!!) }.getOrDefault(d.sidePanel),
                callerId = p.getBoolean("callerId", d.callerId),
            )
        }
    }
}

data class Todo(val done: Boolean, val text: String)
data class LinkedAccount(val type: String, val name: String) {
    val provider: String get() = when {
        "google" in type -> "Google"
        listOf("microsoft", "outlook", "azure", "office").any { it in type } -> "Microsoft"
        else -> type.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
}

data class Folder(val id: String, val name: String, val keys: List<String>)

/** One-tap themes: a matched set of colour, icons, clock, bars, dock and wallpaper. */
data class ThemePreset(val name: String, val wallpaper: String?, val apply: (Settings) -> Settings)

val THEMES = listOf(
    ThemePreset("S7R-d Neon", "Hero") { it.copy(accent = AccentColor.Purple, iconPack = IconPack.S7rd, iconShape = IconShape.Squircle, clockStyle = ClockStyle.Hud, barStyle = BarStyle.Glow, dockStyle = DockStyle.Glass) },
    ThemePreset("Aurora", "Aurora") { it.copy(accent = AccentColor.Pink, iconPack = IconPack.S7rd, iconShape = IconShape.Circle, clockStyle = ClockStyle.Glow, barStyle = BarStyle.Glow, dockStyle = DockStyle.Floating) },
    ThemePreset("Midnight Grid", "GridHorizon") { it.copy(accent = AccentColor.Blue, iconPack = IconPack.S7rd, iconShape = IconShape.Rounded, clockStyle = ClockStyle.Segment, barStyle = BarStyle.Pattern, dockStyle = DockStyle.Line) },
    ThemePreset("Emerald", "NeonBeams") { it.copy(accent = AccentColor.Green, iconPack = IconPack.S7rd, iconShape = IconShape.Teardrop, clockStyle = ClockStyle.Diver, barStyle = BarStyle.Solid, dockStyle = DockStyle.Accent) },
    ThemePreset("Stealth", "Bolt") { it.copy(accent = AccentColor.Silver, iconPack = IconPack.Mono, iconShape = IconShape.Square, clockStyle = ClockStyle.Ceramic, barStyle = BarStyle.Solid, dockStyle = DockStyle.Line) },
    ThemePreset("My Galaxy", "Me_01_NewBG_Galaxy") { it.copy(accent = AccentColor.Purple, iconPack = IconPack.S7rd, iconShape = IconShape.Squircle, clockStyle = ClockStyle.Analog3D, barStyle = BarStyle.Glow, dockStyle = DockStyle.Glass, drawerStyle = DrawerStyle.Bubbles, pageEffect = PageEffect.Depth, drawerAnim = DrawerAnim.Bubbles) },
    ThemePreset("Royal Eclipse", "Me_06_NewBG_Eclipse") { it.copy(accent = AccentColor.Gold, iconPack = IconPack.S7rd, iconShape = IconShape.Shield, iconAnim = IconAnim.Shine, clockStyle = ClockStyle.Crown, barStyle = BarStyle.Glow, dockStyle = DockStyle.Floating, drawerStyle = DrawerStyle.Cards, drawerAnim = DrawerAnim.Float) },
    ThemePreset("Cyber Circuit", "Me_02_NewBG_Circuit") { it.copy(accent = AccentColor.Cyan, iconPack = IconPack.S7rd, iconShape = IconShape.Hexagon, iconAnim = IconAnim.Pulse, clockStyle = ClockStyle.Digital3D, barStyle = BarStyle.Pattern, dockStyle = DockStyle.Line, drawerStyle = DrawerStyle.Honeycomb, pageEffect = PageEffect.Cube, drawerAnim = DrawerAnim.Spin) },
    ThemePreset("Sunset Drive", "Me_03_NewBG_Sunset") { it.copy(accent = AccentColor.Orange, iconPack = IconPack.S7rd, iconShape = IconShape.Pebble, clockStyle = ClockStyle.Racing, barStyle = BarStyle.Solid, dockStyle = DockStyle.Accent, drawerStyle = DrawerStyle.Grid, drawerAnim = DrawerAnim.Rise) },
    ThemePreset("Aurora Glass", "Me_04_NewBG_Aurora") { it.copy(accent = AccentColor.Teal, iconPack = IconPack.S7rd, iconShape = IconShape.Leaf, clockStyle = ClockStyle.Flip, barStyle = BarStyle.Clear, dockStyle = DockStyle.Glass, drawerStyle = DrawerStyle.Cards, pageEffect = PageEffect.Zoom) },
    ThemePreset("Synthwave", "SynthSunset") { it.copy(accent = AccentColor.Magenta, iconPack = IconPack.S7rd, iconShape = IconShape.Rounded, clockStyle = ClockStyle.Segment, barStyle = BarStyle.Glow, dockStyle = DockStyle.Line, drawerStyle = DrawerStyle.Compact, pageEffect = PageEffect.Flip) },
    ThemePreset("Carbon Pro", "S7Rd_Carbon") { it.copy(accent = AccentColor.Silver, iconPack = IconPack.Mono, iconShape = IconShape.Square, clockStyle = ClockStyle.Pilot, barStyle = BarStyle.Solid, dockStyle = DockStyle.Line, drawerStyle = DrawerStyle.List, pageEffect = PageEffect.Flat) },
    ThemePreset("Crystal Ice", "S7Rd_Crystal") { it.copy(accent = AccentColor.Sky, iconPack = IconPack.S7rd, iconShape = IconShape.Diamond, iconAnim = IconAnim.Float, clockStyle = ClockStyle.Ceramic, barStyle = BarStyle.Clear, dockStyle = DockStyle.Glass, drawerStyle = DrawerStyle.Bubbles, drawerAnim = DrawerAnim.Bubbles) },
    ThemePreset("Gold Rush", "Bolt") { it.copy(accent = AccentColor.Gold, iconPack = IconPack.S7rd, iconShape = IconShape.Squircle, clockStyle = ClockStyle.Crown, barStyle = BarStyle.Glow, dockStyle = DockStyle.Glass) },
)

/** Switching look mode also sets matching icons, clock, bars and dock. Everything stays adjustable after. */
fun Settings.withSkin(k: Skin): Settings = when (k) {
    Skin.S7rd -> copy(skin = k, iconPack = IconPack.S7rd, iconShape = IconShape.Squircle, clockStyle = ClockStyle.Hud, barStyle = BarStyle.Glow, dockStyle = DockStyle.Glass, drawerStyle = DrawerStyle.Grid, showLabels = true)
    Skin.Glass -> copy(skin = k, iconPack = IconPack.System, iconShape = IconShape.Squircle, clockStyle = ClockStyle.Minimal, barStyle = BarStyle.Clear, dockStyle = DockStyle.Glass, dockLabels = false, showLabels = true, gSwipeDown = GestureAction.Search, dockCount = 4)
    Skin.Pure -> copy(skin = k, iconPack = IconPack.System, iconShape = IconShape.Circle, clockStyle = ClockStyle.Minimal, barStyle = BarStyle.Clear, dockStyle = DockStyle.Floating, dockLabels = false, showLabels = true, dockCount = 5)
    Skin.Desk -> copy(skin = k, iconPack = IconPack.System, iconShape = IconShape.Rounded, barStyle = BarStyle.Solid, showLabels = true)
    Skin.Term -> copy(skin = k, iconPack = IconPack.Mono, iconShape = IconShape.Rounded, barStyle = BarStyle.Solid, accent = AccentColor.Green, showLabels = true)
    Skin.Cards -> copy(skin = k, iconPack = IconPack.S7rd, iconShape = IconShape.Squircle, barStyle = BarStyle.Clear, dockStyle = DockStyle.Glass, showLabels = true)
    Skin.Orbit -> copy(skin = k, iconPack = IconPack.S7rd, iconShape = IconShape.Circle, barStyle = BarStyle.Glow, dockStyle = DockStyle.Glass, showLabels = false)
    Skin.Minimal -> copy(skin = k, iconPack = IconPack.Mono, iconShape = IconShape.Circle, barStyle = BarStyle.Clear, dockStyle = DockStyle.Floating, showLabels = false)
    Skin.Cockpit -> copy(skin = k, iconPack = IconPack.S7rd, iconShape = IconShape.Rounded, barStyle = BarStyle.Glow, dockStyle = DockStyle.Glass, showLabels = true, accent = AccentColor.Cyan)
}

/** Lite mode: fewer animations and lighter icon memory for slow or low-RAM phones. */
fun Settings.isLite(ctx: android.content.Context): Boolean = when (liteMode) {
    LiteMode.On -> true; LiteMode.Off -> false
    LiteMode.Auto -> {
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        am.isLowRamDevice || mi.totalMem < 3_500L * 1024 * 1024
    }
}
