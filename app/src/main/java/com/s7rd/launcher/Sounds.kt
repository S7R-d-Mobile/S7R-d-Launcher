package com.s7rd.launcher

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings as SysSettings
import java.io.File

enum class ToneKind(val label: String, val dir: String, val rmType: Int) {
    Ringtone("Ringtone", Environment.DIRECTORY_RINGTONES, RingtoneManager.TYPE_RINGTONE),
    Notification("Notification", Environment.DIRECTORY_NOTIFICATIONS, RingtoneManager.TYPE_NOTIFICATION),
    Alarm("Alarm", Environment.DIRECTORY_ALARMS, RingtoneManager.TYPE_ALARM),
}

data class Tone(val title: String, val res: Int, val kind: ToneKind, val group: String = kind.label + "s")

/** Original S7R-d sounds bundled in res/raw. */
private val BASE_TONES = listOf(
    Tone("Opening", R.raw.s7rd_opening, ToneKind.Ringtone, "Top phone styles"),
    Tone("Reflection", R.raw.s7rd_reflection, ToneKind.Ringtone, "Top phone styles"),
    Tone("Joy Dawn", R.raw.s7rd_joy_dawn, ToneKind.Ringtone, "Top phone styles"),
    Tone("Breeze", R.raw.s7rd_breeze, ToneKind.Ringtone, "Top phone styles"),
    Tone("Orbit Rise", R.raw.s7rd_orbit_rise, ToneKind.Ringtone, "Top phone styles"),
    Tone("Afro Beat", R.raw.s7rd_afro_beat, ToneKind.Ringtone, "Top phone styles"),
    Tone("Fresh Morning", R.raw.s7rd_fresh_morning, ToneKind.Ringtone, "Top phone styles"),
    Tone("Classic Ring", R.raw.s7rd_classic_ring, ToneKind.Ringtone, "Top phone styles"),
    Tone("Triple Chime", R.raw.s7rd_triple_chime, ToneKind.Notification, "Top phone styles"),
    Tone("Note Drop", R.raw.s7rd_note_drop, ToneKind.Notification, "Top phone styles"),
    Tone("Bubble Up", R.raw.s7rd_bubble_up, ToneKind.Notification, "Top phone styles"),
    Tone("Soft Ping", R.raw.s7rd_soft_ping, ToneKind.Notification, "Top phone styles"),
    Tone("Hyperdrive", R.raw.pc_hyperdrive, ToneKind.Ringtone, "PC set 3.1"),
    Tone("Lo-Fi Night", R.raw.pc_lo_fi_night, ToneKind.Ringtone, "PC set 3.1"),
    Tone("Marimba Rise", R.raw.pc_marimba_rise, ToneKind.Ringtone, "PC set 3.1"),
    Tone("Retro Arcade", R.raw.pc_retro_arcade, ToneKind.Ringtone, "PC set 3.1"),
    Tone("Deep Space", R.raw.pc_deep_space, ToneKind.Ringtone, "PC set 3.1"),
    Tone("Desi Tabla", R.raw.pc_desi_tabla, ToneKind.Ringtone, "PC set 3.1"),
    Tone("Crystal", R.raw.pc_crystal, ToneKind.Notification, "PC set 3.1"),
    Tone("Pop", R.raw.pc_pop, ToneKind.Notification, "PC set 3.1"),
    Tone("Swipe", R.raw.pc_swipe, ToneKind.Notification, "PC set 3.1"),
    Tone("Level Up", R.raw.pc_level_up, ToneKind.Notification, "PC set 3.1"),
    Tone("Trance Rush", R.raw.rt3_trance_rush, ToneKind.Ringtone, "Premium 2.0"),
    Tone("Tears", R.raw.rt3_tears, ToneKind.Ringtone, "Premium 2.0"),
    Tone("Rage Core", R.raw.rt3_rage_core, ToneKind.Ringtone, "Premium 2.0"),
    Tone("Soul Bloom", R.raw.rt3_soul_bloom, ToneKind.Ringtone, "Premium 2.0"),
    Tone("Night Drive", R.raw.rt3_night_drive, ToneKind.Ringtone, "Premium 2.0"),
    Tone("Royal Call", R.raw.rt3_royal_call, ToneKind.Ringtone, "Premium 2.0"),
    Tone("Taana", R.raw.rt2_taana, ToneKind.Ringtone, "New melodies"),
    Tone("Dhun", R.raw.rt2_dhun, ToneKind.Ringtone, "New melodies"),
    Tone("Sitar Glow", R.raw.rt2_sitar_glow, ToneKind.Ringtone, "New melodies"),
    Tone("Pop Hook", R.raw.rt2_pop_hook, ToneKind.Ringtone, "New melodies"),
    Tone("Brass Call", R.raw.rt2_brass_call, ToneKind.Ringtone, "New melodies"),
    Tone("Retro Phone", R.raw.rt2_retro_phone, ToneKind.Ringtone, "New melodies"),
    Tone("Velvet", R.raw.call_velvet, ToneKind.Ringtone, "Premium calls"),
    Tone("Horizon", R.raw.call_horizon, ToneKind.Ringtone, "Premium calls"),
    Tone("Lumen", R.raw.call_lumen, ToneKind.Ringtone, "Premium calls"),
    Tone("Pulse Drive", R.raw.call_pulse_drive, ToneKind.Ringtone, "Premium calls"),
    Tone("Silk", R.raw.call_silk, ToneKind.Ringtone, "Premium calls"),
    Tone("Ascend", R.raw.call_ascend, ToneKind.Ringtone, "Premium calls"),
    Tone("S7R-d Built Different", R.raw.pc_built_different, ToneKind.Ringtone),
    Tone("Daybreak", R.raw.rt_daybreak, ToneKind.Ringtone),
    Tone("Skyline", R.raw.rt_skyline, ToneKind.Ringtone),
    Tone("Cascade", R.raw.rt_cascade, ToneKind.Ringtone),
    Tone("S7R-d Aurora", R.raw.pc_aurora, ToneKind.Ringtone),
    Tone("S7R-d Grid Runner", R.raw.pc_grid_runner, ToneKind.Ringtone),
    Tone("S7R-d Neon Pulse", R.raw.pc_neon_pulse, ToneKind.Ringtone),
    Tone("S7R-d Pulse", R.raw.s7rd_pulse, ToneKind.Ringtone),
    Tone("Classic Ring", R.raw.rt_classic_ring, ToneKind.Ringtone, "Ringing"),
    Tone("Ringing", R.raw.rt_ringing, ToneKind.Ringtone, "Ringing"),
    Tone("Tri-Spark", R.raw.msg_tri_spark, ToneKind.Notification, "Message tones"),
    Tone("Note", R.raw.msg_note, ToneKind.Notification, "Message tones"),
    Tone("Pop", R.raw.msg_pop, ToneKind.Notification, "Message tones"),
    Tone("Glass", R.raw.msg_glass, ToneKind.Notification, "Message tones"),
    Tone("Chord", R.raw.msg_chord, ToneKind.Notification, "Message tones"),
    Tone("S7R-d Chime", R.raw.pc_chime, ToneKind.Notification, "Message tones"),
    Tone("S7R-d Midnight Notify", R.raw.pc_midnight_notify, ToneKind.Notification, "Message tones"),
    Tone("S7R-d Ping", R.raw.s7rd_ping, ToneKind.Notification, "Message tones"),
    Tone("Warning", R.raw.alert_warning, ToneKind.Notification, "Alerts & warnings"),
    Tone("Soft Alert", R.raw.alert_soft, ToneKind.Notification, "Alerts & warnings"),
    Tone("Urgent", R.raw.alert_urgent, ToneKind.Alarm, "Alerts & warnings"),
    Tone("S7R-d Bolt Strike", R.raw.pc_bolt_strike, ToneKind.Alarm),
    Tone("S7R-d Rise", R.raw.s7rd_rise, ToneKind.Alarm),
)

/** Every S7R-d sound carries the S7RD name (also used as the file name when saved to the phone). */
val TONES = BASE_TONES.map { it.copy(title = "S7RD " + it.title.removePrefix("S7RD").removePrefix("S7R-d").trim()) }

object Sounds {
    private var player: MediaPlayer? = null

    fun preview(ctx: Context, tone: Tone) {
        stop()
        player = MediaPlayer.create(ctx, tone.res)?.apply { setOnCompletionListener { stop() }; start() }
    }

    fun stop() { player?.release(); player = null }

    /**
     * Copies the sound into the phone's Ringtones/Notifications/Alarms folder so it shows up in
     * the system sound pickers (and in the Clock app's alarm sounds). Returns its media Uri.
     */
    fun install(ctx: Context, tone: Tone): Uri? = runCatching {
        val fileName = tone.title.replace(' ', '_') + ".ogg"
        val cr = ctx.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val coll = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            cr.query(coll, arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME}=? AND ${MediaStore.Audio.Media.RELATIVE_PATH}=?",
                arrayOf(fileName, tone.kind.dir + "/"), null)?.use { c ->
                if (c.moveToFirst()) return@runCatching Uri.withAppendedPath(coll, c.getLong(0).toString())
            }
            val v = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, tone.title)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/ogg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, tone.kind.dir + "/")
                put(MediaStore.Audio.Media.IS_RINGTONE, tone.kind == ToneKind.Ringtone)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, tone.kind == ToneKind.Notification)
                put(MediaStore.Audio.Media.IS_ALARM, tone.kind == ToneKind.Alarm)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = cr.insert(coll, v) ?: return@runCatching null
            cr.openOutputStream(uri)?.use { out -> ctx.resources.openRawResource(tone.res).use { it.copyTo(out) } }
            cr.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(tone.kind.dir).apply { mkdirs() }
            val f = File(dir, fileName)
            if (!f.exists()) f.outputStream().use { out -> ctx.resources.openRawResource(tone.res).use { it.copyTo(out) } }
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.path), arrayOf("audio/ogg"), null)
            Uri.fromFile(f)
        }
    }.getOrNull()

    fun canSetDefault(ctx: Context) = SysSettings.System.canWrite(ctx)

    fun writeSettingsIntent(ctx: Context) =
        Intent(SysSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))

    /** Installs and makes it the phone's default ringtone / notification / alarm sound. */
    fun setDefault(ctx: Context, tone: Tone): Boolean {
        val uri = install(ctx, tone) ?: return false
        return runCatching { RingtoneManager.setActualDefaultRingtoneUri(ctx, tone.kind.rmType, uri) }.isSuccess
    }
}
