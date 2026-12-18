package com.s7rd.launcher.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.PcLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Full-screen live view of the PC screen, opened automatically when the PC starts sharing. */
@Composable
fun PcScreenOverlay() {
    val share by PcLink.screen.collectAsStateWithLifecycle()
    val sh = share ?: return
    androidx.activity.compose.BackHandler { PcLink.screenClosed() }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("Connecting to PC screen…") }
    var area by remember { mutableStateOf(IntSize(1, 1)) }
    var keyboard by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    LaunchedEffect(sh) {
        withContext(Dispatchers.IO) {
            var tries = 0
            while (isActive && tries < 5) {
                val ok = PcLink.streamScreen(sh.path, 15, 1280) { b -> frame = b; status = "" }
                if (!isActive) break
                tries++; status = if (ok) "Reconnecting…" else "Couldn't open the PC screen"
                kotlinx.coroutines.delay(1500)
            }
        }
    }
    DisposableEffect(sh) { onDispose { PcLink.stopStream() } }

    // Map a touch on the letterboxed image to 0..1 of the PC screen.
    fun norm(o: Offset): Pair<Double, Double>? {
        val f = frame ?: return null
        val sc = minOf(area.width / f.width.toFloat(), area.height / f.height.toFloat())
        val w = f.width * sc; val h = f.height * sc
        val x0 = (area.width - w) / 2; val y0 = (area.height - h) / 2
        val x = (o.x - x0) / w; val y = (o.y - y0) / h
        return if (x in 0f..1f && y in 0f..1f) x.toDouble() to y.toDouble() else null
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier.fillMaxSize().onSizeChanged { area = it }
                .then(if (!sh.control) Modifier else Modifier
                    .pointerInput(sh) {
                        detectTapGestures(
                            onTap = { o -> norm(o)?.let { (x, y) -> PcLink.pcInput("click", "x" to x, "y" to y, "button" to "left") } },
                            onDoubleTap = { o -> norm(o)?.let { (x, y) -> PcLink.pcInput("dblclick", "x" to x, "y" to y) } },
                            onLongPress = { o -> norm(o)?.let { (x, y) -> PcLink.pcInput("click", "x" to x, "y" to y, "button" to "right") } },
                        )
                    }
                    .pointerInput(sh) {
                        // Two-finger drag = scroll wheel
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var acc = 0f
                            do {
                                val ev = awaitPointerEvent()
                                if (ev.changes.count { it.pressed } >= 2) {
                                    acc += ev.changes.first().positionChange().y
                                    val notches = (acc / 40f).toInt()
                                    if (notches != 0) { PcLink.pcInput("scroll", "dy" to (-notches).coerceIn(-20, 20), "dx" to 0); acc -= notches * 40f }
                                    ev.changes.forEach { it.consume() }
                                }
                            } while (ev.changes.any { it.pressed })
                        }
                    }),
            contentAlignment = Alignment.Center,
        ) {
            frame?.let { Image(it.asImageBitmap(), "PC screen", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (status.isNotEmpty()) Text(status, color = Color.White)
        }
        Row(Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("● LIVE", color = Color(0xFFF87171), fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 4.dp))
            if (sh.control) Text("⌨", color = Color.White, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).clickable { keyboard = !keyboard }.padding(horizontal = 10.dp, vertical = 4.dp))
            IconButton(onClick = { PcLink.screenClosed() }, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x99000000))) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        }
        if (keyboard && sh.control) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().background(Color(0xEE0B0811)).padding(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Esc" to "Escape", "Tab" to "Tab", "⌫" to "Backspace", "⏎" to "Enter", "←" to "ArrowLeft", "↑" to "ArrowUp", "↓" to "ArrowDown", "→" to "ArrowRight", "⊞" to "Win").forEach { (l, k) ->
                    Text(l, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x33FFFFFF)).clickable { PcLink.pcInput("key", "key" to k) }.padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = text,
                onValueChange = { v ->
                    if (v.length > text.length && v.startsWith(text)) PcLink.pcInput("text", "text" to v.substring(text.length))
                    else if (v.length < text.length) repeat(text.length - v.length) { PcLink.pcInput("key", "key" to "Backspace") }
                    text = v.takeLast(200)
                },
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Purple),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x22FFFFFF)).padding(10.dp).focusRequester(focus),
            )
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
    }
}
