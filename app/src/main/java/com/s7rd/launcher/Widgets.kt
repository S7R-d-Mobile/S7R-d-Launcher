package com.s7rd.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One widget on S7R-d: an Android app widget ("aw:<id>") or a built-in S7R-d widget ("s7:<kind>"). */
data class WidgetSlot(val id: String, val heightDp: Int, val home: Boolean)

/** Built-in S7R-d widgets. */
enum class S7Widget(val label: String, val blurb: String, val height: Int) {
    Clock("S7R-d Clock", "Big time, date and greeting", 150),
    System("S7R-d System", "Battery, RAM and storage meters", 130),
    Weather("S7R-d Weather", "Temperature, sky, high / low", 120),
    QuickApps("S7R-d Quick apps", "Your 4 most-used apps", 110),
    Search("S7R-d Search", "Search bar with voice", 70),
}

/**
 * Hosts any installed app's widgets with Android's standard AppWidgetHost (the same API every launcher
 * uses). Binding asks the user once per widget through Android's own dialog.
 */
object Widgets {
    private const val HOST_ID = 0x5734
    private lateinit var app: Context
    lateinit var host: AppWidgetHost; private set
    lateinit var manager: AppWidgetManager; private set
    private val _slots = MutableStateFlow<List<WidgetSlot>>(emptyList())
    val slots: StateFlow<List<WidgetSlot>> = _slots.asStateFlow()

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        host = AppWidgetHost(app, HOST_ID)
        manager = AppWidgetManager.getInstance(app)
        _slots.value = prefs().getString("slots", "")!!.split('\n').mapNotNull { l ->
            l.split('|').takeIf { it.size == 3 }?.let { WidgetSlot(it[0], it[1].toIntOrNull() ?: 160, it[2] == "1") }
        }.ifEmpty { if (prefs().getBoolean("seeded", false)) emptyList() else listOf(WidgetSlot("s7:Clock", 150, false), WidgetSlot("s7:System", 130, false)) }
        prefs().edit().putBoolean("seeded", true).apply()
        save(_slots.value)
    }

    private fun prefs() = app.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    private fun save(l: List<WidgetSlot>) {
        _slots.value = l
        prefs().edit().putString("slots", l.joinToString("\n") { "${it.id}|${it.heightDp}|${if (it.home) 1 else 0}" }).apply()
    }

    fun providers(ctx: Context): List<AppWidgetProviderInfo> =
        runCatching { manager.getInstalledProvidersForProfile(null) }.getOrDefault(emptyList())
            .sortedWith(compareBy({ it.loadLabel(ctx.packageManager).lowercase() }))

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(id) }.getOrNull()

    fun allocate(): Int = host.allocateAppWidgetId()
    fun tryBind(id: Int, p: AppWidgetProviderInfo): Boolean =
        runCatching { manager.bindAppWidgetIdIfAllowed(id, p.profile, p.provider, null) }.getOrDefault(false)

    fun addApp(id: Int, home: Boolean) {
        val p = info(id) ?: return
        val dp = (p.minHeight / app.resources.displayMetrics.density).toInt().coerceIn(70, 420) + 16
        save(_slots.value + WidgetSlot("aw:$id", dp, home))
    }
    fun addS7(w: S7Widget, home: Boolean) = save(_slots.value + WidgetSlot("s7:${w.name}", w.height, home))
    fun cancel(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    fun remove(slot: WidgetSlot) {
        slot.id.removePrefix("aw:").toIntOrNull()?.takeIf { slot.id.startsWith("aw:") }?.let { runCatching { host.deleteAppWidgetId(it) } }
        save(_slots.value - slot)
    }
    fun resize(slot: WidgetSlot, delta: Int) = save(_slots.value.map { if (it == slot) it.copy(heightDp = (it.heightDp + delta).coerceIn(60, 600)) else it })
    fun toggleHome(slot: WidgetSlot) = save(_slots.value.map { if (it == slot) it.copy(home = !it.home) else it })
    fun move(slot: WidgetSlot, by: Int) {
        val l = _slots.value.toMutableList(); val i = l.indexOf(slot); val j = (i + by).coerceIn(0, l.size - 1)
        if (i < 0 || i == j) return; l.removeAt(i); l.add(j, slot); save(l)
    }

    fun sizeOptions(widthDp: Int, heightDp: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
    }
}
