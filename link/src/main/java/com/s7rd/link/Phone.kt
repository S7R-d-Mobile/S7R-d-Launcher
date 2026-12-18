package com.s7rd.link

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.Telephony
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import org.json.JSONArray
import org.json.JSONObject

/** SMS and calls for the PC. Every function checks the user's switch and the permission first. */
object Phone {
    private fun smsOn(ctx: Context) = Link.enabled(ctx, "sms") && Link.has(ctx, Manifest.permission.READ_SMS)
    private fun callsOn(ctx: Context) = Link.enabled(ctx, "calls") && Link.has(ctx, Manifest.permission.READ_CALL_LOG)

    fun threads(ctx: Context): JSONObject {
        val items = JSONArray(); val seen = HashSet<Long>()
        if (smsOn(ctx)) runCatching {
            ctx.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.READ),
                null, null, "${Telephony.Sms.DATE} DESC")?.use { c ->
                val unread = HashMap<Long, Int>()
                val rows = ArrayList<JSONObject>()
                var n = 0
                while (c.moveToNext() && n < 5000) {
                    n++
                    val th = c.getLong(0)
                    if (c.getInt(4) == 0) unread[th] = (unread[th] ?: 0) + 1
                    if (seen.add(th) && rows.size < 100) {
                        val addr = c.getString(1) ?: ""
                        rows += JSONObject().put("id", th.toString()).put("address", addr).put("name", Link.contactName(ctx, addr) ?: addr)
                            .put("snippet", (c.getString(2) ?: "").take(160)).put("time", c.getLong(3))
                    }
                }
                rows.forEach { r -> items.put(r.put("unread", unread[r.getString("id").toLong()] ?: 0)) }
            }
        }
        return JSONObject().put("t", "threads").put("items", items)
    }

    fun messages(ctx: Context, thread: String): JSONObject {
        val list = ArrayList<JSONObject>()
        if (smsOn(ctx)) runCatching {
            ctx.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
                "${Telephony.Sms.THREAD_ID} = ?", arrayOf(thread), "${Telephony.Sms.DATE} DESC")?.use { c ->
                while (c.moveToNext() && list.size < 200) {
                    list += JSONObject().put("id", c.getLong(0).toString()).put("address", c.getString(1) ?: "").put("body", c.getString(2) ?: "")
                        .put("time", c.getLong(3)).put("type", if (c.getInt(4) == Telephony.Sms.MESSAGE_TYPE_INBOX) "in" else "out")
                }
            }
        }
        return JSONObject().put("t", "messages").put("thread", thread).put("items", JSONArray(list.reversed()))
    }

    @SuppressLint("MissingPermission")
    fun sendSms(ctx: Context, to: String, text: String, thread: String?, subId: Int = -1) {
        if (!Link.enabled(ctx, "sms") || !Link.has(ctx, Manifest.permission.SEND_SMS) || to.isBlank() || text.isBlank()) return
        runCatching {
            val sm = SimCards.smsManager(ctx, subId)
            sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
        }
        // The phone writes the sent message a moment later; then refresh the PC's view.
        Handler(Looper.getMainLooper()).postDelayed({
            val th = thread ?: threadFor(ctx, to)
            if (th != null) Link.send(ctx, messages(ctx, th))
            Link.send(ctx, threads(ctx))
        }, 1500)
    }

    private fun threadFor(ctx: Context, address: String): String? = runCatching { Telephony.Threads.getOrCreateThreadId(ctx, address).toString() }.getOrNull()

    fun callLog(ctx: Context): JSONObject {
        val items = JSONArray()
        if (callsOn(ctx)) runCatching {
            ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                null, null, "${CallLog.Calls.DATE} DESC")?.use { c ->
                while (c.moveToNext() && items.length() < 100) {
                    val type = when (c.getInt(2)) { CallLog.Calls.INCOMING_TYPE -> "in"; CallLog.Calls.OUTGOING_TYPE -> "out"; else -> "missed" }
                    val num = c.getString(0) ?: ""
                    items.put(JSONObject().put("number", num).put("name", c.getString(1) ?: Link.contactName(ctx, num) ?: num).put("type", type)
                        .put("time", c.getLong(3)).put("duration", c.getLong(4)))
                }
            }
        }
        return JSONObject().put("t", "callLog").put("items", items)
    }

    @SuppressLint("MissingPermission")
    fun dial(ctx: Context, number: String) {
        if (number.isBlank()) return
        val direct = Link.enabled(ctx, "calls") && Link.has(ctx, Manifest.permission.CALL_PHONE)
        runCatching { ctx.startActivity(Intent(if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    @SuppressLint("MissingPermission")
    fun callAction(ctx: Context, action: String) {
        if (!Link.enabled(ctx, "calls") || !Link.has(ctx, Manifest.permission.ANSWER_PHONE_CALLS)) return
        val tm = ctx.getSystemService(TelecomManager::class.java)
        runCatching {
            when (action) {
                "answer" -> tm.acceptRingingCall()
                "decline", "end" -> if (Build.VERSION.SDK_INT >= 28) tm.endCall()
            }
        }
    }
}

class CmdReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val j = runCatching { JSONObject(i.getStringExtra("json") ?: return) }.getOrNull() ?: return
        val ns = NotifService.instance
        when (j.optString("t")) {
            "getNotifs" -> Link.send(ctx, ns?.list() ?: JSONObject().put("t", "notifList").put("items", JSONArray()))
            "notifDismiss" -> if (Link.enabled(ctx, "notifs")) ns?.dismiss(j.optString("key"))
            "notifReply" -> if (Link.enabled(ctx, "notifs")) ns?.reply(j.optString("key"), j.optString("text"))
            "getMedia" -> ns?.sendMedia()
            "mediaCmd" -> if (Link.enabled(ctx, "notifs")) ns?.mediaCmd(j.optString("cmd"))
            "getThreads" -> async { Link.send(ctx, Phone.threads(ctx)) }
            "getMessages" -> async { Link.send(ctx, Phone.messages(ctx, j.optString("thread"))) }
            "sendSms" -> Phone.sendSms(ctx, j.optString("to"), j.optString("text"), j.optString("thread").ifBlank { null }, j.optInt("sim", -1))
            "getCallLog" -> async { Link.send(ctx, Phone.callLog(ctx)) }
            "dial" -> if (j.has("sim")) SimCards.dial(ctx, j.optString("number"), j.optInt("sim", -1)) else Phone.dial(ctx, j.optString("number"))
            "getSims" -> async { SimCards.list(ctx)?.let { Link.send(ctx, it) } }
            "ussd" -> SimCards.ussd(ctx, j.optString("code"), j.optInt("sim", -1))
            "callAction" -> Phone.callAction(ctx, j.optString("action"))
        }
    }

    private fun async(work: () -> Unit) {
        val pending = goAsync()
        Thread { try { runCatching(work) } finally { pending.finish() } }.start()
    }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (!Link.enabled(ctx, "sms")) return
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(i) }.getOrNull() ?: return
        if (parts.isEmpty()) return
        val addr = parts[0].originatingAddress ?: ""
        val body = parts.joinToString("") { it.messageBody ?: "" }
        val time = parts[0].timestampMillis
        val thread = runCatching { Telephony.Threads.getOrCreateThreadId(ctx, addr).toString() }.getOrDefault("")
        val sim = i.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", i.getIntExtra("subscription", -1))
        Link.send(ctx, JSONObject().put("t", "sms").put("item", JSONObject().put("id", "new-$time").put("thread", thread).put("address", addr).put("sim", sim)
            .put("name", Link.contactName(ctx, addr) ?: addr).put("body", body).put("time", time).put("type", "in")))
    }
}

class CallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (!Link.enabled(ctx, "calls")) return
        val state = when (i.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_RINGING -> "ringing"
            TelephonyManager.EXTRA_STATE_OFFHOOK -> "active"
            TelephonyManager.EXTRA_STATE_IDLE -> "ended"
            else -> return
        }
        @Suppress("DEPRECATION") val num = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        if (num == null && state == "ringing" && Link.has(ctx, Manifest.permission.READ_CALL_LOG)) return // a second broadcast with the number follows
        Link.send(ctx, JSONObject().put("t", "call").put("state", state).put("number", num ?: "").put("name", Link.contactName(ctx, num) ?: num ?: ""))
    }
}
