package com.s7rd.launcher

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.s7rd.launcher.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun vm(): LauncherViewModel { PcLink.init(ApplicationProvider.getApplicationContext()); return LauncherViewModel(ApplicationProvider.getApplicationContext()) }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = s7rdColors()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1A0E2B))) { content() }
            }
        }
        rule.mainClock.advanceTimeBy(1800)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test fun home() { val v = vm(); shot("home") { HomePage(v, {}, {}, {}) } }
    @Test fun feed() { val v = vm(); shot("feed") { FeedPage(v, true, {}, {}, {}) } }
    @Test fun drawer() { val v = vm(); shot("drawer") { AppDrawer(v, false, onLaunch = {}, onClose = {}, onOpenSettings = {}) } }
    @Test fun settings() { val v = vm(); shot("settings") { SettingsScreen(v, {}, {}) } }
    @Test fun link() { val v = vm(); shot("link") { LinkScreen(v) {} } }
    @Test fun homeGreen() {
        val v = vm(); v.updateSettings { it.copy(accent = AccentColor.Green) }
        shot("home_green") { accentState.value = AccentColor.Green; HomePage(v, {}, {}, {}) }
    }
    @Test fun skinGlass() { val v = vm(); v.updateSettings { it.withSkin(Skin.Glass) }; shot("skin_iphone_style") { HomePage(v, {}, {}, {}) } }
    @Test fun skinPure() { val v = vm(); v.updateSettings { it.withSkin(Skin.Pure) }; shot("skin_android_style") { HomePage(v, {}, {}, {}) } }
    @Test fun skinDesk() { val v = vm(); v.updateSettings { it.withSkin(Skin.Desk) }; shot("skin_windows_style") { HomePage(v, {}, {}, {}) } }
    @Test fun drawerCalc() { val v = vm(); shot("drawer_command") { AppDrawer(v, false, initialQuery = "alarm 6:30 am", onLaunch = {}, onClose = {}, onOpenSettings = {}) } }
    @Test fun drawerMath() { val v = vm(); shot("drawer_math") { AppDrawer(v, false, initialQuery = "12*(3+4)/2", onLaunch = {}, onClose = {}, onOpenSettings = {}) } }
    @Test fun skinTerm() { val v = vm(); v.updateSettings { it.withSkin(Skin.Term) }; shot("skin_linux_terminal") { HomePage(v, {}, {}, {}) } }
    @Test fun chats() { val v = vm(); shot("chats") { com.s7rd.launcher.ui.ChatsScreen(v) {} } }
    @Test fun lockPin() { vm(); shot("lock_pin") { com.s7rd.launcher.ui.LockScreen(AppLock.Request("WhatsApp", "k", LockMethod.Pin, true) {}) } }
    @Test fun lockPassword() { vm(); shot("lock_password") { com.s7rd.launcher.ui.LockScreen(AppLock.Request("Gallery", "k", LockMethod.Password, false) {}) } }
    @Test fun dialer() { vm(); shot("dialer") { DialerPad(onClose = {}, onMessage = {}) } }
    @Test fun messages() { vm(); shot("messages") { MessagePad("03001234567", {}) } }
    @Test fun qr() { vm(); shot("qr") { QrScreen({}, {}) } }
    @Test fun qrMade() { vm(); shot("qr_made") { com.s7rd.launcher.ui.S7rdQr(com.s7rd.launcher.ui.encodeQr("https://wa.me/923119270763")!!, Modifier.size(androidx.compose.ui.unit.Dp(300f))) } }
    @Test fun settingsBottom() { val v = vm(); shot("settings_more") {
        val st = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = 6)
        SettingsScreen(v, {}, {})
    } }
    @Test @Config(qualifiers = "w891dp-h411dp-xxhdpi") fun homeLandscape() { val v = vm(); shot("home_landscape") { HomePage(v, {}, {}, {}) } }
    @Test fun widgetPicker() { vm(); shot("widget_picker") { com.s7rd.launcher.ui.WidgetPicker {} } }
    @Test fun feedWidgets() { val v = vm(); Widgets.init(ApplicationProvider.getApplicationContext()); shot("feed_widgets") { FeedPage(v, true, {}, {}, {}) } }
    @Test fun arrange() { val v = vm(); val apps = (1..12).map { i -> v.apps.value.getOrNull(i) }.filterNotNull(); shot("move_icons") { com.s7rd.launcher.ui.ArrangeGrid(v, v.homeSlots.value, v.settings.value, 4, {}) } }
    @Test fun care() { vm(); shot("device_care") { com.s7rd.launcher.ui.CareScreen {} } }
    @Test fun linkHub() { val v = vm(); shot("link_hub") { LinkScreen(v) {} } }
    @Test fun scenes() { vm(); shot("live_scenes") {
        androidx.compose.foundation.layout.Column {
            com.s7rd.launcher.Scene.entries.chunked(5).forEach { row ->
                androidx.compose.foundation.layout.Row { row.forEach { sc -> com.s7rd.launcher.ui.ScenePreview(sc, Modifier.size(androidx.compose.ui.unit.Dp(80f), androidx.compose.ui.unit.Dp(160f))) } }
            }
        }
    } }
    @Test fun intro() { vm(); com.s7rd.launcher.ui.Intro.request(); shot("unlock_intro") { com.s7rd.launcher.ui.IntroOverlay(true, true) {} } }
    @Test fun skinCards() { val v = vm(); v.updateSettings { it.withSkin(Skin.Cards) }; shot("skin_glass_cards") { HomePage(v, {}, {}, {}) } }
    @Test fun skinOrbit() { val v = vm(); v.updateSettings { it.withSkin(Skin.Orbit) }; shot("skin_orbit") { HomePage(v, {}, {}, {}) } }
    @Test fun skinMinimal() { val v = vm(); v.updateSettings { it.withSkin(Skin.Minimal) }; shot("skin_minimal") { HomePage(v, {}, {}, {}) } }
    @Test fun skinCockpit() { val v = vm(); v.updateSettings { it.withSkin(Skin.Cockpit) }; shot("skin_cockpit") { HomePage(v, {}, {}, {}) } }
    @Test fun netPage() { vm(); shot("network") { com.s7rd.launcher.ui.NetworkScreen {} } }
    @Test fun activityPage() { val v = vm(); shot("activity") { com.s7rd.launcher.ui.ActivityScreen(v) {} } }
    @Test fun watches() { vm(); shot("clock_styles") {
        androidx.compose.foundation.layout.Column(Modifier.background(androidx.compose.ui.graphics.Color(0xFF0B0716))) {
            listOf(listOf(ClockStyle.Crown, ClockStyle.Ceramic), listOf(ClockStyle.Racing, ClockStyle.Diver), listOf(ClockStyle.Pilot)).forEach { row ->
                androidx.compose.foundation.layout.Row { row.forEach { st -> com.s7rd.launcher.ui.WatchFace(st, androidx.compose.ui.unit.Dp(190f), Modifier.padding(androidx.compose.ui.unit.Dp(6f))) } }
            }
            com.s7rd.launcher.ui.FlipClock("12", "34", 56f)
            com.s7rd.launcher.ui.SegmentClock("12:34:56", 56f)
        }
    } }
    @Test fun clocks3d() { vm(); shot("clocks_3d") {
        androidx.compose.foundation.layout.Column(Modifier.background(androidx.compose.ui.graphics.Color(0xFF0B0716))) {
            com.s7rd.launcher.ui.Clock3DView(true, androidx.compose.ui.unit.Dp(300f), false)
            com.s7rd.launcher.ui.Clock3DView(false, androidx.compose.ui.unit.Dp(220f), false)
        }
    } }
    @Test fun phoneApp() { vm(); shot("phone_app") { com.s7rd.launcher.ui.PhoneApp("", {}, {}) } }
    @Test fun messagesApp() { vm(); shot("messages_app") { com.s7rd.launcher.ui.MessagesApp("", {}) } }
    @Test fun drawerCards() { val v = vm(); v.updateSettings { it.copy(drawerStyle = DrawerStyle.Cards) }; shot("drawer_cards") { com.s7rd.launcher.ui.AppDrawer(v, false, onLaunch = {}, onClose = {}, onOpenSettings = {}) } }
    @Test fun iconShapes() { val v = vm(); shot("icon_shapes") {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF120A22)).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
            IconShape.entries.chunked(4).forEach { row ->
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
                    row.forEach { sh ->
                        val st = v.settings.value.copy(iconShape = sh, iconAnim = IconAnim.Off, icon3D = true)
                        androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            com.s7rd.launcher.ui.IconFx(st, 64) {
                                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(64.dp).clip(sh.shape()).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFFA855F7), androidx.compose.ui.graphics.Color(0xFF3B0764)))), contentAlignment = androidx.compose.ui.Alignment.Center) { androidx.compose.material3.Text("⚡", fontSize = 26.sp) }
                            }
                            androidx.compose.material3.Text(sh.label, color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    } }
}
