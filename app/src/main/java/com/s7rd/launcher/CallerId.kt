package com.s7rd.launcher

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import org.json.JSONObject

/**
 * Offline caller ID: when S7R-d Link reports an incoming call, show who it is (from your contacts or your own tags,
 * e.g. "Spam" or "Delivery") plus when they last called. Nothing is looked up online.
 */
object CallerId {
    private const val CH = "caller_id"; private const val ID = 7701
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("callerid", Context.MODE_PRIVATE)
    fun key(n: String) = n.filter(Char::isDigit).takeLast(9)
    fun tag(ctx: Context, n: String): String? = prefs(ctx).getString("tag:" + key(n), null)
    fun setTag(ctx: Context, n: String, t: String?) = prefs(ctx).edit().apply { if (t.isNullOrBlank()) remove("tag:" + key(n)) else putString("tag:" + key(n), t) }.apply()
    fun lastCall(ctx: Context, n: String) = prefs(ctx).getLong("last:" + key(n), 0L)
    fun calls(ctx: Context, n: String) = prefs(ctx).getInt("count:" + key(n), 0)

    fun onCall(ctx: Context, j: JSONObject) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val num = j.optString("number")
        when (j.optString("state")) {
            "ringing" -> {
                if (!Settings.load(ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)).callerId || num.isBlank()) return
                val name = j.optString("name").takeIf { it.isNotBlank() && it != num }
                val tag = tag(ctx, num)
                val last = lastCall(ctx, num); val count = calls(ctx, num)
                val title = when { name != null -> name; tag != null -> "$tag · $num"; else -> "Unknown number · $num" }
                val lines = buildList {
                    if (tag != null && name != null) add("Tagged: $tag")
                    if (last > 0) add("Called $count× · last " + android.text.format.DateUtils.getRelativeTimeSpanString(last))
                    else add("First call from this number")
                    if (name == null && tag == null) add("Tip: tag it in S7R-d Phone › Recents")
                }
                if (Settings.load(ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)).callerId) {
                    nm.createNotificationChannel(NotificationChannel(CH, "S7R-d caller ID", NotificationManager.IMPORTANCE_HIGH))
                    val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra("tool", "dialer"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    runCatching {
                        nm.notify(ID, NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_launcher_mono)
                            .setContentTitle("📞 $title").setContentText(lines.first())
                            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setColor(Settings.load(ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)).accent.argb.toInt())
                            .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(60_000).build())
                    }
                }
                prefs(ctx).edit().putLong("last:" + key(num), System.currentTimeMillis()).putInt("count:" + key(num), count + 1).apply()
            }
            "active", "ended" -> nm.cancel(ID)
        }
    }
}
