package com.s7rd.launcher

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings as SysSettings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChatMsg(val sender: String, val text: String, val time: Long, val mine: Boolean = false)

data class Chat(
    val key: String,            // package + conversation title
    val pkg: String,
    val appName: String,
    val title: String,
    val messages: List<ChatMsg>,
    val unread: Int,
    val canReply: Boolean,
    val updated: Long,
)

/**
 * Chats hub. Uses Android's NotificationListenerService (the same API smartwatches and car
 * displays use) to show message notifications from WhatsApp, Telegram, SMS, Messenger…
 * and to answer them with the app's own "Reply" action. Kept in memory only, never uploaded.
 */
object ChatHub {
    val MESSAGING = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.facebook.orca", "com.facebook.mlite",
        "com.instagram.android", "org.thoughtcrime.securesms", "com.viber.voip", "com.imo.android.imoim", "com.discord", "com.Slack",
        "com.microsoft.teams", "com.skype.raider", "jp.naver.line.android", "com.snapchat.android", "com.google.android.apps.dynamite",
        "com.transsion.messaging", "com.infinix.messaging", "com.android.messaging",
    )

    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    val chats: StateFlow<List<Chat>> = _chats.asStateFlow()
    /** Notification count per package, for app-icon badges. */
    private val _badges = MutableStateFlow<Map<String, Int>>(emptyMap())
    val badges: StateFlow<Map<String, Int>> = _badges.asStateFlow()
    val connected = MutableStateFlow(false)

    private val replies = HashMap<String, Pair<PendingIntent, RemoteInput>>()
    private val opens = HashMap<String, PendingIntent>()
    private val store = LinkedHashMap<String, Chat>()

    /** False in sideload builds: the notification listener isn't included (see ChatListener). */
    const val AVAILABLE = false

    fun enabled(ctx: Context): Boolean = AVAILABLE &&
        SysSettings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")?.contains(ctx.packageName) == true

    fun settingsIntent(ctx: Context): Intent =
        if (android.os.Build.VERSION.SDK_INT >= 30)
            Intent(SysSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(SysSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, ChatListener::class.java).flattenToString())
        else Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")

    @Synchronized
    internal fun onPosted(ctx: Context, sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (sbn.packageName !in MESSAGING && n.category != Notification.CATEGORY_MESSAGE) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras
        val appName = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val convTitle = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim() ?: return
        // Prefer the full MessagingStyle history if the app provides it.
        val msgs = mutableListOf<ChatMsg>()
        (ex.getParcelableArray(Notification.EXTRA_MESSAGES))?.forEach { p ->
            (p as? Bundle)?.let { b ->
                val t = b.getCharSequence("text")?.toString() ?: return@let
                val who = b.getCharSequence("sender")?.toString() ?: (b.getParcelable<android.app.Person>("sender_person"))?.name?.toString()
                msgs += ChatMsg(who ?: convTitle, t, b.getLong("time", sbn.postTime), mine = who == null)
            }
        }
        if (msgs.isEmpty()) {
            val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: return
            if (Regex("^\\d+ new messages?$").matches(text.trim())) return // summary line, not a message
            msgs += ChatMsg(ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: convTitle, text, sbn.postTime)
        }
        val key = sbn.packageName + "|" + convTitle
        val old = store[key]
        val merged = ((old?.messages ?: emptyList()) + msgs).distinctBy { Triple(it.sender, it.text, it.mine) }.takeLast(80)
        val added = merged.size - (old?.messages?.size ?: 0)
        val reply = n.actions?.firstNotNullOfOrNull { a -> a.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.let { a.actionIntent to it } }
        if (reply != null) replies[key] = reply
        n.contentIntent?.let { opens[key] = it }
        store.remove(key)
        store[key] = Chat(key, sbn.packageName, appName, convTitle, merged, (old?.unread ?: 0) + added.coerceAtLeast(0), replies.containsKey(key), sbn.postTime)
        while (store.size > 60) store.remove(store.keys.first())
        publish()
    }

    @Synchronized
    internal fun recount(active: Array<StatusBarNotification>?) {
        _badges.value = (active ?: emptyArray()).filter { it.isClearable && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .groupingBy { it.packageName }.eachCount()
    }

    private fun publish() { _chats.value = store.values.sortedByDescending { it.updated } }

    @Synchronized fun markRead(key: String) { store[key]?.let { store[key] = it.copy(unread = 0); publish() } }
    @Synchronized fun clear(key: String) { store.remove(key); replies.remove(key); opens.remove(key); publish() }

    /** Sends [text] through the app's own Reply button. Returns an error message or null. */
    @Synchronized
    fun reply(ctx: Context, key: String, text: String): String? {
        val (pi, ri) = replies[key] ?: return "This chat has no Reply button right now. Wait for a new message, or open the app."
        val intent = Intent()
        RemoteInput.addResultsToIntent(arrayOf(ri), intent, Bundle().apply { putCharSequence(ri.resultKey, text) })
        return runCatching {
            pi.send(ctx, 0, intent)
            store[key]?.let { store[key] = it.copy(messages = (it.messages + ChatMsg("You", text, System.currentTimeMillis(), mine = true)).takeLast(80), unread = 0, updated = System.currentTimeMillis()) }
            replies.remove(key) // apps give a fresh Reply action with their next notification
            publish(); null
        }.getOrElse { "Couldn't send: ${it.message}" }
    }

    fun open(ctx: Context, chat: Chat) {
        val pi = opens[chat.key]
        if (pi == null || runCatching { pi.send() }.isFailure)
            ctx.packageManager.getLaunchIntentForPackage(chat.pkg)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Not registered in this build: Play Protect blocks sideloaded apps that read notifications. */
class ChatListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) { runCatching { ChatHub.onPosted(this, sbn); ChatHub.recount(activeNotifications) } }
}
