package com.s7rd.link

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * S7R-d Link settings. Three switches, each off by default. Turning one on explains what it shares and asks
 * for exactly the permissions it needs. Data goes only to the S7R-d launcher on this phone, which sends it
 * to the PC you paired on your own Wi-Fi.
 */
class MainActivity : Activity() {
    private val purple = Color.parseColor("#A855F7")
    private lateinit var col: LinearLayout

    private data class Feature(val key: String, val title: String, val desc: String, val perms: Array<String>)
    private val features = listOf(
        Feature("notifs", "🔔  Notifications & music", "See this phone's notifications on your PC, reply to chats (WhatsApp, Telegram…) and dismiss them. Also shows the song playing, with play / pause / next.", arrayOf()),
        Feature("sms", "💬  Text messages (SMS)", "Read your SMS conversations on the PC and send SMS from the PC.",
            arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_CONTACTS)),
        Feature("calls", "📞  Calls", "See who is calling on the PC, answer or decline, see recent calls and start calls from the PC.",
            arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)),
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.parseColor("#0B0811"); window.navigationBarColor = Color.parseColor("#0B0811")
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(28), dp(20), dp(28)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0811")); addView(col) })
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        col.removeAllViews()
        col.addView(text("⚡ S7R-d Link", 26f, Color.WHITE, bold = true))
        col.addView(text("Your phone on your PC", 14f, purple).apply { setPadding(0, 0, 0, dp(14)) })
        col.addView(text("Everything is off until you turn it on. Data goes only to the S7R-d launcher on this phone, which sends it to the PC you paired on your own Wi-Fi. Nothing goes to the internet.",
            13f, Color.argb(190, 255, 255, 255)))
        if (!launcherInstalled()) col.addView(card().apply { addView(text("Install the S7R-d launcher and pair it with your PC first (S7R-d › Link to PC).", 13f, Color.parseColor("#FCA5A5"))) })
        features.filter { BuildConfig.PHONE || it.key == "notifs" }.forEach { f -> col.addView(featureCard(f)) }
        col.addView(text("S7R-d · Built Different", 11f, Color.argb(110, 255, 255, 255)).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, 0) })
    }

    private fun featureCard(f: Feature) = card().apply {
        val on = Link.enabled(this@MainActivity, f.key) && ready(f)
        val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(text(f.title, 16f, Color.WHITE, bold = true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(Switch(this@MainActivity).apply {
            isChecked = on
            setOnCheckedChangeListener { _, v -> if (v) enable(f) else { Link.setEnabled(this@MainActivity, f.key, false); render() } }
        })
        addView(row)
        addView(text(f.desc, 13f, Color.argb(170, 255, 255, 255)).apply { setPadding(0, dp(4), 0, 0) })
        if (Link.enabled(this@MainActivity, f.key) && !ready(f)) addView(text("Needs permission. Tap the switch again to allow.", 12f, Color.parseColor("#FCA5A5")))
    }

    private fun ready(f: Feature) = if (f.key == "notifs") listenerOn() else f.perms.all { Link.has(this, it) }

    private fun enable(f: Feature) {
        Link.setEnabled(this, f.key, true)
        if (f.key == "notifs") {
            if (!listenerOn()) {
                android.widget.Toast.makeText(this, "Find \"S7R-d Link\" in the list and allow it", android.widget.Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        } else {
            val missing = f.perms.filter { !Link.has(this, it) }
            if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
        }
        render()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) { render() }

    private fun listenerOn(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, NotifService::class.java)
        return TextUtils.SimpleStringSplitter(':').apply { setString(flat) }.any { ComponentName.unflattenFromString(it) == me }
    }

    private fun launcherInstalled() = runCatching { packageManager.getPackageInfo(Link.LAUNCHER, 0); true }.getOrDefault(false)

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(Color.parseColor("#1C1528")); setStroke(dp(1), Color.parseColor("#3B2A55")) }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) }
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
