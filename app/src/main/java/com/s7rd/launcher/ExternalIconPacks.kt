package com.s7rd.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class IconPackInfo(val pkg: String, val label: String)

/** Support for third-party icon packs from the Play Store (the common ADW / Nova "appfilter" format). */
object ExternalIconPacks {
    private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme", "com.teslacoilsw.launcher.THEME")

    fun installed(ctx: Context): List<IconPackInfo> = ACTIONS.flatMap { a ->
        ctx.packageManager.queryIntentActivities(Intent(a), 0)
    }.map { IconPackInfo(it.activityInfo.packageName, it.loadLabel(ctx.packageManager).toString()) }.distinctBy { it.pkg }.sortedBy { it.label }

    private var loadedPkg: String? = null
    private var map: Map<String, String> = emptyMap()

    /** Loads the pack's component -> drawable map (cached until a different pack is chosen). */
    fun load(ctx: Context, pkg: String) {
        if (pkg == loadedPkg) return
        loadedPkg = pkg
        map = runCatching {
            val res = ctx.packageManager.getResourcesForApplication(pkg)
            val out = HashMap<String, String>()
            val id = res.getIdentifier("appfilter", "xml", pkg)
            val parser: XmlPullParser = if (id != 0) res.getXml(id) else XmlPullParserFactory.newInstance().newPullParser().apply {
                setInput(res.assets.open("appfilter.xml"), "UTF-8")
            }
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "item") {
                    val comp = parser.getAttributeValue(null, "component") ?: continue
                    val dr = parser.getAttributeValue(null, "drawable") ?: continue
                    out[comp.removePrefix("ComponentInfo{").removeSuffix("}")] = dr
                }
            }
            out
        }.getOrDefault(emptyMap())
    }

    @Suppress("DiscouragedApi")
    fun icon(ctx: Context, pkg: String, cn: ComponentName): Drawable? = runCatching {
        load(ctx, pkg)
        val name = map[cn.flattenToString()] ?: map[cn.flattenToShortString()] ?: return null
        val res = ctx.packageManager.getResourcesForApplication(pkg)
        val id = res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 } ?: return null
        res.getDrawable(id, null)
    }.getOrNull()
}
