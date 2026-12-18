package com.s7rd.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * SIM / network summary for the PC (protocol v4) using only APIs that need no phone permission.
 * The S7R-d Link companion (full version) sends a more detailed list with every SIM, numbers and per-SIM signal.
 */
object Sims {
    private fun netType(tm: TelephonyManager): String = runCatching {
        @Suppress("DEPRECATION")
        when (tm.networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE, TelephonyManager.NETWORK_TYPE_IWLAN -> "4G"
            TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B, TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT, TelephonyManager.NETWORK_TYPE_GSM -> "2G"
            else -> ""
        }
    }.getOrDefault("")

    fun basic(ctx: Context): JSONObject {
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val sub = SubscriptionManager.getDefaultSubscriptionId()
        val items = JSONArray()
        if (tm.simState == TelephonyManager.SIM_STATE_READY) {
            val signal = if (Build.VERSION.SDK_INT >= 28) runCatching { tm.signalStrength?.level }.getOrNull() ?: 0 else 0
            items.put(JSONObject().put("slot", 0).put("subId", sub).put("carrier", tm.simOperatorName.ifBlank { tm.networkOperatorName })
                .put("number", "").put("signal", signal).put("network", netType(tm)).put("roaming", runCatching { tm.isNetworkRoaming }.getOrDefault(false))
                .put("defaultCall", true).put("defaultSms", true).put("defaultData", true))
        }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val cell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val wifiOn = runCatching { ctx.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val airplane = Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        return JSONObject().put("t", "sims").put("items", items)
            .put("data", JSONObject().put("on", cell).put("type", if (cell) netType(tm) else "").put("sim", SubscriptionManager.getDefaultDataSubscriptionId()))
            .put("wifi", JSONObject().put("on", wifiOn).put("connected", wifiConnected).put("ssid", ""))
            .put("hotspot", false).put("airplane", airplane).put("source", "launcher")
    }

    /** While the PC is connected: send `sims` when anything changes, at most once every 5 s. */
    suspend fun watch(ctx: Context, connected: () -> Boolean, detailed: () -> Unit) {
        var last = ""
        while (connected()) {
            val j = basic(ctx)
            val sig = j.toString()
            if (sig != last) { last = sig; PcLink.send(j); detailed() }
            delay(5000)
        }
    }

    /** USSD without CALL_PHONE: show the code in the phone's dialer; the user presses call and sees the answer there. */
    fun ussdOnPhone(ctx: Context, code: String): JSONObject {
        val ok = runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        return JSONObject().put("t", "ussdResult").put("code", code).put("ok", false)
            .put("text", if (ok) "Opened $code in the phone's dialer. Press call on the phone to see the answer. (For answers right here on the PC, install S7R-d Link and turn on Calls.)" else "Couldn't open the dialer")
    }

    fun openSettings(ctx: Context, which: String) {
        val tries = when (which) {
            "hotspot", "tethering" -> listOf(
                Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.TetherSettings")),
                Intent("android.settings.TETHER_SETTINGS"), Intent(Settings.ACTION_WIRELESS_SETTINGS))
            "mobileData" -> listOf(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
            "sim" -> listOf(Intent("android.settings.MANAGE_ALL_SIM_PROFILES_SETTINGS"),
                Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.Settings\$SimSettingsActivity")),
                Intent(Settings.ACTION_WIRELESS_SETTINGS))
            "bluetooth" -> listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "wifi" -> listOf(Intent(Settings.ACTION_WIFI_SETTINGS))
            else -> listOf(Intent(Settings.ACTION_SETTINGS))
        }
        for (i in tries) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: ActivityNotFoundException) {} catch (_: SecurityException) {} }
    }
}
