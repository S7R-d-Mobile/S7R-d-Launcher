package com.s7rd.link

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import org.json.JSONArray
import org.json.JSONObject

/** Every SIM in the phone, calls and SMS on a chosen SIM, and USSD codes (protocol v4). Needs the "calls" switch on. */
object SimCards {
    private fun allowed(ctx: Context) = Link.enabled(ctx, "calls") && Link.has(ctx, Manifest.permission.READ_PHONE_STATE)

    private fun netType(t: Int) = when (t) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE, TelephonyManager.NETWORK_TYPE_IWLAN -> "4G"
        TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_GSM,
        TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> ""
        else -> "3G"
    }

    @SuppressLint("MissingPermission", "HardwareIds")
    fun list(ctx: Context): JSONObject? {
        if (!allowed(ctx)) return null
        val sm = ctx.getSystemService(SubscriptionManager::class.java)
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val subs = runCatching { sm.activeSubscriptionInfoList }.getOrNull() ?: return null
        val dCall = SubscriptionManager.getDefaultVoiceSubscriptionId()
        val dSms = SubscriptionManager.getDefaultSmsSubscriptionId()
        val dData = SubscriptionManager.getDefaultDataSubscriptionId()
        val items = JSONArray()
        subs.sortedBy { it.simSlotIndex }.forEach { s ->
            val t = tm.createForSubscriptionId(s.subscriptionId)
            val signal = if (Build.VERSION.SDK_INT >= 28) runCatching { t.signalStrength?.level }.getOrNull() ?: 0 else 0
            @Suppress("DEPRECATION")
            val number = runCatching { if (Build.VERSION.SDK_INT >= 33) sm.getPhoneNumber(s.subscriptionId) else s.number }.getOrNull() ?: ""
            items.put(JSONObject().put("slot", s.simSlotIndex).put("subId", s.subscriptionId)
                .put("carrier", (s.carrierName ?: s.displayName ?: "").toString()).put("number", number).put("signal", signal)
                .put("network", runCatching { netType(t.dataNetworkType) }.getOrDefault("")).put("roaming", runCatching { t.isNetworkRoaming }.getOrDefault(false))
                .put("defaultCall", s.subscriptionId == dCall).put("defaultSms", s.subscriptionId == dSms).put("defaultData", s.subscriptionId == dData))
        }
        return JSONObject().put("t", "sims").put("items", items).put("source", "link")
    }

    /** Find the calling account for a SIM so the call goes out on that SIM. */
    @SuppressLint("MissingPermission")
    private fun accountFor(ctx: Context, subId: Int): PhoneAccountHandle? = runCatching {
        val tel = ctx.getSystemService(TelecomManager::class.java)
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val iccId = runCatching { ctx.getSystemService(SubscriptionManager::class.java).getActiveSubscriptionInfo(subId)?.iccId }.getOrNull()
        tel.callCapablePhoneAccounts.firstOrNull { h ->
            (Build.VERSION.SDK_INT >= 30 && tm.getSubscriptionId(h) == subId) || h.id == subId.toString() || (iccId != null && h.id.startsWith(iccId))
        }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    fun dial(ctx: Context, number: String, subId: Int) {
        val direct = Link.enabled(ctx, "calls") && Link.has(ctx, Manifest.permission.CALL_PHONE)
        val i = Intent(if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (subId > 0) accountFor(ctx, subId)?.let { i.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        runCatching { ctx.startActivity(i) }
    }

    fun smsManager(ctx: Context, subId: Int): SmsManager = when {
        subId > 0 && Build.VERSION.SDK_INT >= 31 -> ctx.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
        subId > 0 -> @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subId)
        Build.VERSION.SDK_INT >= 31 -> ctx.getSystemService(SmsManager::class.java)
        else -> @Suppress("DEPRECATION") SmsManager.getDefault()
    }

    @SuppressLint("MissingPermission")
    fun ussd(ctx: Context, code: String, subId: Int) {
        fun reply(ok: Boolean, text: String) = Link.send(ctx, JSONObject().put("t", "ussdResult").put("code", code).put("ok", ok).put("text", text))
        if (code.isBlank()) return
        if (!Link.enabled(ctx, "calls") || !Link.has(ctx, Manifest.permission.CALL_PHONE)) { reply(false, "Turn on Calls in S7R-d Link on the phone"); return }
        val tm = ctx.getSystemService(TelephonyManager::class.java).let { if (subId > 0) it.createForSubscriptionId(subId) else it }
        runCatching {
            tm.sendUssdRequest(code, object : TelephonyManager.UssdResponseCallback() {
                override fun onReceiveUssdResponse(t: TelephonyManager, request: String, response: CharSequence) = reply(true, response.toString())
                override fun onReceiveUssdResponseFailed(t: TelephonyManager, request: String, failureCode: Int) =
                    reply(false, if (failureCode == TelephonyManager.USSD_RETURN_FAILURE) "The network didn't answer. This code may need a menu: use \"Dial on phone\"." else "USSD failed ($failureCode)")
            }, Handler(Looper.getMainLooper()))
        }.onFailure { reply(false, it.message ?: "USSD isn't available") }
    }
}
