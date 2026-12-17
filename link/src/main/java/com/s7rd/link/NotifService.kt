package com.s7rd.link

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Reads notifications (and the playing media) so the PC can show them, reply and dismiss. */
class NotifService : NotificationListenerService() {
    companion object { var instance: NotifService? = null; private set }

    private var controller: MediaController? = null
    private val mediaCb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = sendMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) = sendMedia()
    }
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> watch(list?.firstOrNull()) }

    override fun onListenerConnected() {
        instance = this
        runCatching {
            val msm = getSystemService(MediaSessionManager::class.java)
            val me = ComponentName(this, NotifService::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, me)
            watch(msm.getActiveSessions(me).firstOrNull())
        }
    }

    override fun onListenerDisconnected() { instance = null; controller?.unregisterCallback(mediaCb) }

    private fun watch(c: MediaController?) {
        controller?.unregisterCallback(mediaCb)
        controller = c
        c?.registerCallback(mediaCb)
        sendMedia()
    }

    fun sendMedia() {
        if (!Link.enabled(this, "notifs")) return
        val c = controller
        val md = c?.metadata
        val j = JSONObject().put("t", "media")
        if (c != null && md != null) {
            j.put("app", c.packageName).put("title", md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "")
                .put("artist", md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "")
                .put("playing", c.playbackState?.state == PlaybackState.STATE_PLAYING)
            (md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART))?.let { j.put("art", dataUrl(it, 160)) }
        }
        Link.send(this, j)
    }

    fun mediaCmd(cmd: String) {
        val t = controller?.transportControls ?: return
        when (cmd) { "play" -> t.play(); "pause" -> t.pause(); "next" -> t.skipToNext(); "prev" -> t.skipToPrevious() }
    }

    private fun shareable(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.packageName == packageName || sbn.packageName == Link.LAUNCHER) return false
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (sbn.isOngoing && n.category != Notification.CATEGORY_CALL) return false
        val e = n.extras
        return !e.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank() || !e.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank()
    }

    fun toJson(sbn: StatusBarNotification): JSONObject {
        val e: Bundle = sbn.notification.extras
        val appName = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val text = e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT) ?: ""
        val j = JSONObject().put("t", "notif").put("key", sbn.key).put("app", sbn.packageName).put("appName", appName)
            .put("title", e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "").put("text", text.toString().take(1000))
            .put("time", sbn.postTime).put("canReply", replyAction(sbn) != null)
        runCatching { packageManager.getApplicationIcon(sbn.packageName) }.getOrNull()?.let { j.put("icon", dataUrl(drawableToBitmap(it, 96), 96, png = true)) }
        return j
    }

    private fun replyAction(sbn: StatusBarNotification): Notification.Action? =
        sbn.notification.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (Link.enabled(this, "notifs") && shareable(sbn)) Link.send(this, toJson(sbn))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (Link.enabled(this, "notifs")) Link.send(this, JSONObject().put("t", "notifRemoved").put("key", sbn.key))
    }

    fun list(): JSONObject {
        val items = JSONArray()
        if (Link.enabled(this, "notifs")) runCatching { activeNotifications }.getOrNull()?.filter { shareable(it) }?.sortedByDescending { it.postTime }?.take(60)?.forEach { items.put(toJson(it)) }
        return JSONObject().put("t", "notifList").put("items", items)
    }

    fun dismiss(key: String) { runCatching { cancelNotification(key) } }

    fun reply(key: String, text: String): Boolean {
        val sbn = runCatching { activeNotifications }.getOrNull()?.firstOrNull { it.key == key } ?: return false
        val action = replyAction(sbn) ?: return false
        val inputs = action.remoteInputs.filter { it.allowFreeFormInput }.toTypedArray()
        val intent = Intent()
        val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        return runCatching { action.actionIntent.send(this, 0, intent); true }.getOrDefault(false)
    }

    private fun drawableToBitmap(d: Drawable, size: Int): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, size, size); d.draw(Canvas(b)); return b
    }

    private fun dataUrl(src: Bitmap, max: Int, png: Boolean = false): String {
        val scale = minOf(1f, max.toFloat() / maxOf(src.width, src.height))
        val b = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true) else src
        val out = ByteArrayOutputStream()
        b.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 75, out)
        return "data:image/${if (png) "png" else "jpeg"};base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
