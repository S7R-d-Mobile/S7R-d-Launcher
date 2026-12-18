package com.s7rd.launcher.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The S7RD intro played when the phone is unlocked. */
object Intro {
    val pending = MutableStateFlow(false)
    fun request() { pending.value = true }
}

@Composable
fun IntroOverlay(enabled: Boolean, lite: Boolean, onShown: () -> Unit) {
    val want by Intro.pending.collectAsState()
    if (!want) return
    if (!enabled) { Intro.pending.value = false; return }
    val p = remember { Animatable(0f) }
    val out = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    fun finish() { scope.launch { out.animateTo(0f, tween(220)); Intro.pending.value = false } }
    LaunchedEffect(Unit) {
        onShown()
        p.animateTo(1f, tween(if (lite) 600 else 1300, easing = FastOutSlowInEasing))
        out.animateTo(0f, tween(if (lite) 180 else 320))
        Intro.pending.value = false
    }
    val v = p.value
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = out.value }.background(Color(0xF005030A))
            .clickable(remember { MutableInteractionSource() }, null) { finish() },
        contentAlignment = Alignment.Center,
    ) {
        val c = Purple
        Canvas(Modifier.size(260.dp)) {
            val cx = size.width / 2; val cy = size.height / 2; val m = size.minDimension
            // expanding rings
            for (i in 0 until 3) {
                val k = ((v * 1.4f) - i * 0.18f).coerceIn(0f, 1f)
                if (k > 0f) drawCircle(c.copy(alpha = (1 - k) * 0.7f), m * 0.2f + k * m * 0.45f, Offset(cx, cy), style = Stroke(3.dp.toPx() * (1 - k) + 1f))
            }
            // glow
            val g = (v * 2f).coerceAtMost(1f)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f * g), Color.Transparent), Offset(cx, cy), m * 0.42f), m * 0.42f, Offset(cx, cy))
            // bolt, growing with a little overshoot
            val sc = (if (v < 0.5f) v / 0.5f * 1.12f else 1.12f - (v - 0.5f) / 0.5f * 0.12f).coerceAtLeast(0.01f)
            val s = m * 0.55f * sc
            val q = floatArrayOf(0.59f, 0.09f, 0.25f, 0.56f, 0.47f, 0.56f, 0.40f, 0.93f, 0.78f, 0.41f, 0.545f, 0.41f, 0.65f, 0.09f)
            val path = Path().apply {
                for (i in 0 until 7) { val x = cx + (q[i * 2] - 0.5f) * s; val y = cy + (q[i * 2 + 1] - 0.5f) * s; if (i == 0) moveTo(x, y) else lineTo(x, y) }
                close()
            }
            drawPath(path, Brush.verticalGradient(listOf(Color.White, PurpleLight, c), cy - s / 2, cy + s / 2))
        }
        val wm = ((v - 0.45f) / 0.4f).coerceIn(0f, 1f)
        Column(Modifier.align(Alignment.Center).padding(top = 330.dp).graphicsLayer { alpha = wm; translationY = (1 - wm) * 40f },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Wordmark(size = 40)
            Text("B U I L T   D I F F E R E N T", color = PurpleLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
