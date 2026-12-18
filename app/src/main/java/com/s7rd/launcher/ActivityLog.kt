package com.s7rd.launcher

import android.content.Context

/**
 * "My activity": a private log of the apps opened from S7R-d (time + app), kept only on this phone,
 * at most 1000 entries. Nothing is sent anywhere. Can be cleared from the Activity page.
 */
object ActivityLog {
    data class Entry(val time: Long, val key: String)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("activity", Context.MODE_PRIVATE)

    fun add(ctx: Context, key: String) {
        val p = prefs(ctx)
        val cur = p.getString("log", "") ?: ""
        val line = "${System.currentTimeMillis()}|$key"
        val next = (listOf(line) + cur.split('\n').filter { it.isNotBlank() }).take(1000)
        p.edit().putString("log", next.joinToString("\n")).apply()
    }

    fun all(ctx: Context): List<Entry> = (prefs(ctx).getString("log", "") ?: "").split('\n').mapNotNull {
        val i = it.indexOf('|'); if (i < 0) null else it.substring(0, i).toLongOrNull()?.let { t -> Entry(t, it.substring(i + 1)) }
    }

    fun clear(ctx: Context) = prefs(ctx).edit().remove("log").apply()
}
