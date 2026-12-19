package com.s7rd.launcher

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.Settings as SysSettings
import android.widget.Toast

/** Bundled S7R-d wallpapers in assets/wallpapers. */
/** Bundled wallpapers plus any personal "Me_" designs found in the APK's assets. */
fun allWallpapers(ctx: Context): List<String> =
    (runCatching { ctx.assets.list("wallpapers")!!.filter { it.startsWith("Me_") }.map { it.removeSuffix(".jpg") }.sorted() }.getOrDefault(emptyList())) + BUNDLED_WALLPAPERS

val BUNDLED_WALLPAPERS = listOf("Hero", "Aurora", "Bolt", "GridHorizon", "NeonBeams",
    "AmoledInk", "AuroraRibbons", "Bokeh", "BoltStorm", "Circuit", "Facets", "Galaxy", "GlassBlobs", "HalftoneWave", "HexLattice", "LightBeams", "LiquidGradient", "Nebula", "NeonWaves", "NightRidges", "Orbits", "RadarRings", "SynthSunset", "Topographic", "WarpSpeed",
    "SynthSun", "DigitalRain", "LiquidChrome", "NeonRings", "DataStream", "Constellation", "Plasma", "SpiralGalaxy", "EqualizerCity", "MeshSilk",
    "S7Rd_HeroGlow", "S7Rd_Monogram", "S7Rd_Carbon", "S7Rd_GoldEdition", "S7Rd_GlassCard", "S7Rd_Badge", "S7Rd_AmoledMark", "S7Rd_Velocity",
    "S7Rd_Live_NeonGrid", "S7Rd_Live_AuroraWaves", "S7Rd_Live_HexPulse", "S7Rd_Live_RadarScan", "S7Rd_Live_Storm", "S7Rd_Live_Galaxy", "S7Rd_Live_BoltRain", "S7Rd_Live_Beats", "S7Rd_Live_WarpTunnel", "S7Rd_Live_Mesh",
    "S7Rd_Eclipse", "S7Rd_Prism", "S7Rd_Silk", "S7Rd_NeonCity", "S7Rd_Crystal", "S7Rd_DualTone")

object Actions {
    fun canHandle(ctx: Context, intent: Intent) = intent.resolveActivity(ctx.packageManager) != null

    fun start(ctx: Context, intent: Intent): Boolean =
        runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
            .getOrElse { false }

    fun startOrToast(ctx: Context, intent: Intent, fail: String = "No app can handle that") {
        if (!start(ctx, intent)) toast(ctx, fail)
    }

    fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun isDefaultHome(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = ctx.getSystemService(RoleManager::class.java)
            return rm.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName == ctx.packageName
    }

    fun defaultHomeIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= 29)
            ctx.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)
        else Intent(SysSettings.ACTION_HOME_SETTINGS)

    /** Sets one of the bundled S7R-d wallpapers. which: FLAG_SYSTEM, FLAG_LOCK, or both. */
    fun applyWallpaper(ctx: Context, name: String, which: Int) {
        ctx.assets.open("wallpapers/$name.jpg").use {
            WallpaperManager.getInstance(ctx).setStream(it, null, true, which)
        }
    }

    fun liveWallpaperIntent(ctx: Context) = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(ctx, VideoWallpaperService::class.java))

    fun screensaverSettings() = Intent(SysSettings.ACTION_DREAM_SETTINGS)
    fun accessibilitySettings() = Intent(SysSettings.ACTION_ACCESSIBILITY_SETTINGS)
    fun deepClean() = Intent(StorageManager.ACTION_MANAGE_STORAGE)
    fun storageSettings() = Intent(SysSettings.ACTION_INTERNAL_STORAGE_SETTINGS)
    fun batterySettings() = Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
    fun webSearch(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))

    // ---- Accounts (Google / Microsoft) ----
    val MS_HINTS = listOf("microsoft", "outlook", "azure", "office", "onedrive", "skype", "live")

    /** Account types of a provider that have a sign-in app installed on this phone. */
    fun accountTypes(ctx: Context, provider: String): Array<String> {
        val all = AccountManager.get(ctx).authenticatorTypes.map { it.type }
        return when (provider) {
            "Google" -> all.filter { it == "com.google" }
            else -> all.filter { t -> MS_HINTS.any { it in t.lowercase() } }
        }.toTypedArray()
    }

    @SuppressLint("NewApi")
    fun chooseAccountIntent(types: Array<String>): Intent =
        AccountManager.newChooseAccountIntent(null, null, types, null, null, null, null)

    fun installMicrosoftApp() = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.microsoft.office.outlook"))
}

/** Pull down the notification shade without the accessibility service (hidden API, best-effort). */
@SuppressLint("WrongConstant", "PrivateApi")
fun expandStatusBar(ctx: Context, quick: Boolean) {
    runCatching {
        val sbm = ctx.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager")
            .getMethod(if (quick) "expandSettingsPanel" else "expandNotificationsPanel").invoke(sbm)
    }
}

/** Flashlight on/off (no permission needed for torch mode). */
object Torch {
    private var on = false
    fun toggle(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(android.hardware.camera2.CameraManager::class.java)
        val id = cm.cameraIdList.first {
            cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        on = !on
        cm.setTorchMode(id, on)
        on
    }.getOrElse { false }
}

fun panelIntent(action: String): Intent = Intent(action)

/** Opens the phone's own navigation-mode screen (gestures / 2-button / 3-button) where the brand exposes it. */
fun openSystemNavigation(ctx: Context) {
    val tries = listOf(
        Intent("android.settings.NAVIGATION_MODE_SETTINGS"),
        Intent().setClassName("com.android.settings", "com.android.settings.Settings\$SystemNavigationSettingsActivity"),
        Intent().setClassName("com.android.settings", "com.android.settings.Settings\$NavigationBarSettingsActivity"),
        Intent().setClassName("com.android.settings", "com.android.settings.Settings\$NavigationModeSettingsActivity"),
        Intent().setClassName("com.android.settings", "com.android.settings.Settings\$ButtonNavigationSettingsActivity"),
        Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS),
    )
    if (tries.none { Actions.start(ctx, it) }) Actions.toast(ctx, "Open Settings and search \"navigation\"")
}
