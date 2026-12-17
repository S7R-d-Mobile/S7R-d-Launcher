package com.s7rd.launcher

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract

data class CalEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val calendar: String, val color: Int)

/** Upcoming events from every calendar synced to the phone, including Google and Outlook/Microsoft accounts. */
object CalendarSource {
    fun upcoming(ctx: Context, days: Int = 7, limit: Int = 6): List<CalEvent> {
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now); ContentUris.appendId(it, now + days * 86_400_000L)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        val out = mutableListOf<CalEvent>()
        runCatching {
            ctx.contentResolver.query(uri, proj, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    if (c.getLong(3) < now) continue
                    out += CalEvent(c.getLong(0), c.getString(1) ?: "(No title)", c.getLong(2), c.getLong(3),
                        c.getInt(4) == 1, c.getString(5) ?: "", c.getInt(6))
                }
            }
        }
        return out
    }
}
