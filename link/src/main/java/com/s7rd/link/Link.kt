package com.s7rd.link

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import org.json.JSONObject

/** Sends events to the S7R-d launcher, which forwards them to the paired PC. */
object Link {
    const val LAUNCHER = "com.s7rd.launcher"
    const val PERM = "com.s7rd.permission.HUB"

    fun send(ctx: Context, j: JSONObject) {
        ctx.sendBroadcast(Intent("com.s7rd.HUB_EVENT").setClassName(LAUNCHER, "$LAUNCHER.HubReceiver").putExtra("json", j.toString()), PERM)
    }

    fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("link", Context.MODE_PRIVATE)
    /** The user's own on/off switches in this app (permission alone isn't enough to share). */
    fun enabled(ctx: Context, feature: String) = prefs(ctx).getBoolean(feature, false)
    fun setEnabled(ctx: Context, feature: String, on: Boolean) = prefs(ctx).edit().putBoolean(feature, on).apply()

    private val names = HashMap<String, String?>()
    fun contactName(ctx: Context, number: String?): String? {
        if (number.isNullOrBlank() || !has(ctx, android.Manifest.permission.READ_CONTACTS)) return null
        return names.getOrPut(number) {
            runCatching {
                ctx.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
        }
    }
}
