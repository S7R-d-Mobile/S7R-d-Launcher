package com.s7rd.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** One launchable activity, for one user profile (personal or work). */
data class AppEntry(
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val userSerial: Long,
    /** Full-bleed square if [adaptive], so the launcher can apply its own icon shape. */
    val icon: ImageBitmap,
    val adaptive: Boolean,
    /** Android 13+ monochrome layer, used for S7R-d themed icons. */
    val mono: ImageBitmap?,
    val isWork: Boolean,
    /** Foreground artwork only (no background), used to auto-generate S7R-d themed icons. */
    val fg: ImageBitmap? = null,
    /** Play Store category (ApplicationInfo.CATEGORY_*), -1 if the app doesn't say. */
    val category: Int = -1,
    /** Icon from a third-party icon pack, when one is selected and has art for this app. */
    val packIcon: ImageBitmap? = null,
) {
    val key: String get() = "${component.flattenToString()}#$userSerial"
    val packageName: String get() = component.packageName
}

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val iconPx = (context.resources.displayMetrics.density * 64).toInt().coerceAtMost(192)

    fun loadApps(externalPack: String? = null, lite: Boolean = false): List<AppEntry> =
        userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user)
                .filter { it.componentName.packageName != context.packageName }
                .map { info ->
                    val e = info.toEntry(user, serial, lite)
                    val packIcon = externalPack?.let { ExternalIconPacks.icon(context, it, info.componentName) }
                        ?.toBitmap(iconPx, iconPx)?.asImageBitmap()
                    e.copy(category = info.applicationInfo.category, packIcon = packIcon)
                }
        }.sortedBy { it.label.lowercase() }

    private fun LauncherActivityInfo.toEntry(user: UserHandle, serial: Long, lite: Boolean = false): AppEntry {
        val d = getIcon(0)
        val adaptive = d is AdaptiveIconDrawable
        val icon = if (d is AdaptiveIconDrawable) renderFullBleed(d.background, d.foreground)
        else d.toBitmap(iconPx, iconPx)
        val mono = if (!lite && d is AdaptiveIconDrawable && Build.VERSION.SDK_INT >= 33)
            d.monochrome?.let { renderFullBleed(null, it) } else null
        return AppEntry(
            label = label.toString(),
            component = componentName,
            user = user,
            userSerial = serial,
            icon = icon.asImageBitmap(),
            adaptive = adaptive,
            mono = mono?.asImageBitmap(),
            isWork = user != Process.myUserHandle(),
            fg = if (!lite && d is AdaptiveIconDrawable) renderFullBleed(null, d.foreground).asImageBitmap() else null,
        )
    }

    /** Adaptive icon layers are 108dp with the visible area being the middle 72dp. */
    private fun renderFullBleed(bg: Drawable?, fg: Drawable?): Bitmap {
        val bmp = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val inset = iconPx / 4
        val bounds = Rect(-inset, -inset, iconPx + inset, iconPx + inset)
        listOfNotNull(bg, fg).forEach { it.bounds = bounds; it.draw(c) }
        return bmp
    }

    fun launch(app: AppEntry, bounds: Rect? = null, opts: android.os.Bundle? = null) =
        launcherApps.startMainActivity(app.component, app.user, bounds, opts)

    fun openAppInfo(app: AppEntry) =
        launcherApps.startAppDetailsActivity(app.component, app.user, null, null)

    /** App shortcuts (e.g. "New message", "Scan QR"). Only available while S7R-d is the default home app. */
    fun shortcuts(app: AppEntry): List<ShortcutInfo> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return@runCatching emptyList()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        launcherApps.getShortcuts(q, app.user).orEmpty().sortedBy { it.rank }.take(5)
    }.getOrDefault(emptyList())

    fun startShortcut(s: ShortcutInfo) = runCatching { launcherApps.startShortcut(s, null, null) }.isSuccess

    fun registerCallback(onChange: () -> Unit): LauncherApps.Callback {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String?, u: UserHandle?) = onChange()
            override fun onPackageAdded(p: String?, u: UserHandle?) = onChange()
            override fun onPackageChanged(p: String?, u: UserHandle?) = onChange()
            override fun onPackagesAvailable(p: Array<out String>?, u: UserHandle?, r: Boolean) = onChange()
            override fun onPackagesUnavailable(p: Array<out String>?, u: UserHandle?, r: Boolean) = onChange()
        }
        launcherApps.registerCallback(cb)
        return cb
    }

    fun unregisterCallback(cb: LauncherApps.Callback) = launcherApps.unregisterCallback(cb)
}
