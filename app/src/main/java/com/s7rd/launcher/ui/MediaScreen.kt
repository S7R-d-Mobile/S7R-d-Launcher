package com.s7rd.launcher.ui

import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.Media
import com.s7rd.launcher.MediaItem
import com.s7rd.launcher.MusicPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sin

private fun fmtMs(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

/** S7R-d Player: music and videos from this phone. */
@Composable
fun MediaScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val video = tab == 1
    var granted by remember(tab) { mutableStateOf(Media.granted(ctx, video)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = Media.granted(ctx, video) }
    var items by remember(tab) { mutableStateOf<List<MediaItem>?>(null) }
    var query by remember { mutableStateOf("") }
    var playingVideo by remember { mutableStateOf<MediaItem?>(null) }
    LaunchedEffect(tab, granted) { items = if (granted) withContext(Dispatchers.IO) { Media.load(ctx, video) } else emptyList() }
    val st by MusicPlayer.state.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1E0B33), Ink)))) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Column(Modifier.weight(1f)) { Wordmark(size = 24); Text("Player", color = PurpleLight, fontSize = 14.sp) }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("🎵 Music") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("🎬 Videos") })
            }
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Purple))
            Spacer(Modifier.height(8.dp))
            if (!granted) {
                Text(if (video) "Allow S7R-d to see the videos on this phone." else "Allow S7R-d to see the music on this phone.", color = Color.White)
                Button(onClick = { ask.launch(Media.permissions(video)) }, modifier = Modifier.padding(top = 8.dp)) { Text("Allow") }
            } else {
                val list = items
                when {
                    list == null -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple)
                    list.isEmpty() -> Text(if (video) "No videos found." else "No music found.", color = Color.White.copy(alpha = 0.6f))
                    else -> {
                        val shown = remember(list, query) { if (query.isBlank()) list else list.filter { it.title.contains(query, true) || it.artist.contains(query, true) } }
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 120.dp)) {
                            itemsIndexed(shown, key = { _, it -> it.uri.toString() }) { i, it ->
                                val active = st.current?.uri == it.uri
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(if (active) Purple.copy(alpha = 0.18f) else Color.Transparent)
                                    .clickable { if (video) { MusicPlayer.pause(); playingVideo = it } else MusicPlayer.play(ctx, shown, i) }
                                    .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Purple, PurpleDeep))), contentAlignment = Alignment.Center) {
                                        if (active && st.playing) Bars(Modifier.size(22.dp)) else Text(if (video) "▶" else "♪", color = Color.White)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(it.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(listOf(it.artist, fmtMs(it.durationMs)).filter { s -> s.isNotBlank() }.joinToString(" · "), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (st.current != null) NowPlaying(st, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
        playingVideo?.let { v -> VideoPlayer(v) { playingVideo = null } }
    }
}

/** Animated equaliser bars (decorative; no microphone needed). */
@Composable
fun Bars(modifier: Modifier, color: Color = Color.White) {
    val t by rememberInfiniteTransition(label = "bars").animateFloat(0f, 6.283f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "t")
    Canvas(modifier) {
        val n = 4; val w = size.width / (n * 2 - 1)
        for (i in 0 until n) {
            val h = size.height * (0.3f + 0.7f * abs(sin(t + i * 1.3f)))
            drawRoundRect(color, Offset(i * 2 * w, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
private fun NowPlaying(st: MusicPlayer.State, modifier: Modifier) {
    val cur = st.current ?: return
    var pos by remember { mutableIntStateOf(0) }; var dur by remember { mutableIntStateOf(1) }
    LaunchedEffect(cur, st.playing) { while (true) { pos = MusicPlayer.position(); dur = MusicPlayer.duration().coerceAtLeast(1); delay(500) } }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xEE1A1026)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.sweepGradient(listOf(Purple, PurpleDeep, Purple))), contentAlignment = Alignment.Center) {
                if (st.playing) Bars(Modifier.size(22.dp)) else Text("♪", color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(cur.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(cur.artist.ifBlank { "S7R-d Player" }, color = PurpleLight, fontSize = 12.sp, maxLines = 1)
            }
        }
        Slider(value = pos.toFloat() / dur, onValueChange = { MusicPlayer.seek((it * dur).toInt()); pos = (it * dur).toInt() },
            colors = SliderDefaults.colors(thumbColor = Purple, activeTrackColor = Purple))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { MusicPlayer.setShuffle(!st.shuffle) }) { Text("🔀", color = if (st.shuffle) Purple else Color.White.copy(alpha = 0.5f), fontSize = 18.sp) }
            TextButton(onClick = { MusicPlayer.prev() }) { Text("⏮", color = Color.White, fontSize = 24.sp) }
            Box(Modifier.size(54.dp).clip(CircleShape).background(Purple).clickable { MusicPlayer.toggle() }, contentAlignment = Alignment.Center) {
                Text(if (st.playing) "⏸" else "▶", color = Color.White, fontSize = 24.sp)
            }
            TextButton(onClick = { MusicPlayer.next() }) { Text("⏭", color = Color.White, fontSize = 24.sp) }
            TextButton(onClick = { MusicPlayer.setRepeat(!st.repeat) }) { Text("🔁", color = if (st.repeat) Purple else Color.White.copy(alpha = 0.5f), fontSize = 18.sp) }
        }
        Text("${fmtMs(pos.toLong())} / ${fmtMs(dur.toLong())}", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun VideoPlayer(item: MediaItem, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            VideoView(c).apply {
                val mc = MediaController(c); mc.setAnchorView(this); setMediaController(mc)
                setVideoURI(item.uri); setOnPreparedListener { start(); mc.show(3000) }
            }
        }, onRelease = { it.stopPlayback() }, modifier = Modifier.align(Alignment.Center).fillMaxWidth())
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent))).statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            Text(item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
