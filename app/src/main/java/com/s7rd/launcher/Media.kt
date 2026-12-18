package com.s7rd.launcher

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class MediaItem(val uri: Uri, val title: String, val artist: String, val durationMs: Long, val video: Boolean)

/** Reads the phone's own music and videos (MediaStore) and plays music in the background of the launcher. */
object Media {
    fun permissions(video: Boolean): Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(if (video) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_MEDIA_AUDIO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    fun granted(ctx: Context, video: Boolean) = permissions(video).all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

    fun load(ctx: Context, video: Boolean): List<MediaItem> = runCatching {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val cols = if (video) arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION)
                   else arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ARTIST)
        val sel = if (video) null else "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val out = ArrayList<MediaItem>()
        ctx.contentResolver.query(base, cols, sel, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext() && out.size < 2000) {
                val id = c.getLong(0)
                out += MediaItem(ContentUris.withAppendedId(base, id), c.getString(1) ?: "?", if (video) "" else (c.getString(3)?.takeIf { it != "<unknown>" } ?: ""), c.getLong(2), video)
            }
        }
        out
    }.getOrDefault(emptyList())
}

/** Simple music player. One instance for the whole launcher so music keeps playing while you use other screens. */
object MusicPlayer {
    data class State(val queue: List<MediaItem> = emptyList(), val index: Int = -1, val playing: Boolean = false, val shuffle: Boolean = false, val repeat: Boolean = false) {
        val current get() = queue.getOrNull(index)
    }
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var mp: MediaPlayer? = null
    private lateinit var app: Context

    fun position(): Int = runCatching { mp?.currentPosition ?: 0 }.getOrDefault(0)
    fun duration(): Int = runCatching { mp?.duration ?: 0 }.getOrDefault(0)
    fun seek(ms: Int) { runCatching { mp?.seekTo(ms) } }

    fun play(ctx: Context, queue: List<MediaItem>, index: Int) {
        app = ctx.applicationContext
        _state.value = _state.value.copy(queue = queue, index = index)
        start()
    }
    private fun start() {
        val item = _state.value.current ?: return
        runCatching { mp?.release() }
        mp = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(app, item.uri)
                setOnCompletionListener { if (_state.value.repeat) { seekTo(0); start() } else next() }
                prepare(); start()
            }
        }.getOrNull()
        _state.value = _state.value.copy(playing = mp != null)
    }
    fun toggle() {
        val p = mp ?: return start()
        if (p.isPlaying) p.pause() else p.start()
        _state.value = _state.value.copy(playing = p.isPlaying)
    }
    fun pause() { runCatching { if (mp?.isPlaying == true) mp?.pause() }; _state.value = _state.value.copy(playing = false) }
    fun next() {
        val s = _state.value; if (s.queue.isEmpty()) return
        val n = if (s.shuffle) s.queue.indices.random() else (s.index + 1) % s.queue.size
        _state.value = s.copy(index = n); start()
    }
    fun prev() {
        val s = _state.value; if (s.queue.isEmpty()) return
        if (position() > 3000) { seek(0); return }
        _state.value = s.copy(index = (s.index - 1 + s.queue.size) % s.queue.size); start()
    }
    fun setShuffle(v: Boolean) { _state.value = _state.value.copy(shuffle = v) }
    fun setRepeat(v: Boolean) { _state.value = _state.value.copy(repeat = v) }
    fun stop() { runCatching { mp?.release() }; mp = null; _state.value = State() }
}
