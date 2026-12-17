package com.s7rd.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.s7rd.launcher.DeviceCare
import com.s7rd.launcher.Meters
import com.s7rd.launcher.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Seconds since first composition, updated every frame. Read it only inside draw lambdas. */
@Composable
fun rememberTime(): State<Float> {
    val lite = LocalLite.current || LocalPaused.current
    val last = remember { floatArrayOf(1.7f) }
    return produceState(last[0], lite) {
        if (lite) return@produceState
        val base = value // Lite mode: draw one still frame, no per-frame work.
        val start = withFrameMillis { it }
        while (true) withFrameMillis { value = base + (it - start) / 1000f; last[0] = value }
    }
}

/** True on slow / low-RAM phones (or when the user turns Lite mode on): animations stand still. */
val LocalLite = androidx.compose.runtime.staticCompositionLocalOf { false }

/** True while a page (drawer, settings, feed…) covers home: background animation pauses. */
val LocalPaused = androidx.compose.runtime.compositionLocalOf { false }

private data class Particle(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

/** Animated S7R-d backdrop: starfield particles, ghosted portrait, horizon grid and equaliser. */
@Composable
fun HudBackground(modifier: Modifier = Modifier, animated: Boolean = true) {
    val t = rememberTime()
    val particles = remember { List(70) { Random(it).let { r -> Particle(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.8f, 0.004f + r.nextFloat() * 0.012f, r.nextFloat() * 6f) } } }
    Box(modifier.fillMaxSize()) {
        // Dim the wallpaper a little so the HUD reads clearly on any image.
        Canvas(Modifier.fillMaxSize()) { drawRect(Brush.verticalGradient(listOf(Color(0x990B0811), Color(0x550B0811), Color(0xCC0B0811)))) }
        // Ghosted portrait, faded out at the edges.
        Image(
            painterResource(R.drawable.portrait_ghost), null,
            contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.tint(PurpleDeep, BlendMode.Color),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.75f)
                .fillMaxHeight(0.62f)
                .graphicsLayer { alpha = 0.28f; compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.radialGradient(listOf(Color.Black, Color.Transparent), center = Offset(size.width * 0.6f, size.height * 0.45f), radius = size.minDimension * 0.62f), blendMode = BlendMode.DstIn)
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val time = t.value
            val accent = Purple
            // Particles drift upward and twinkle.
            particles.forEach { p ->
                val y = ((p.y - time * p.speed) % 1f + 1f) % 1f
                val tw = 0.35f + 0.65f * abs(sin(time * 1.3f + p.phase))
                drawCircle(lerp(accent, Color.White, 0.5f).copy(alpha = 0.55f * tw), p.r * density, Offset(p.x * size.width, y * size.height))
            }
            // Horizon band with perspective lines.
            val hy = size.height * 0.80f
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.16f), Color.Transparent), startY = hy - 60 * density, endY = hy + 80 * density),
                topLeft = Offset(0f, hy - 60 * density), size = Size(size.width, 140 * density))
            for (i in 0..6) {
                val y = hy + (i * i) * 3.2f * density
                drawLine(accent.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            // Equaliser at the very bottom.
            val bars = 48; val bw = size.width / bars
            for (i in 0 until bars) {
                val h = (0.25f + 0.75f * abs(sin(time * 2.1f + i * 0.45f) * sin(time * 0.7f + i * 0.13f))) * 26 * density
                drawRect(accent.copy(alpha = 0.22f), Offset(i * bw + bw * 0.2f, size.height - h), Size(bw * 0.6f, h))
            }
        }
    }
}

/** Small top-left clock block, as in the S7R-d preview. */
@Composable
fun HudClock(time: String, date: String, greeting: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(time, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light, letterSpacing = 2.sp)
        Text(date.uppercase(), color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, letterSpacing = 2.sp, fontFamily = FontFamily.Monospace)
        Text(buildAnnotatedString {
            append(greeting.uppercase()); append("  ·  ")
            withStyle(SpanStyle(color = PurpleLight)) { append("S7R-D") }
        }, color = Purple, fontSize = 10.sp, letterSpacing = 2.sp, fontFamily = FontFamily.Monospace)
    }
}

/** CPU / RAM / NET / BAT meters, top-right. */
@Composable
fun HudMeters(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var cpu by remember { mutableStateOf<Float?>(null) }
    var ram by remember { mutableFloatStateOf(0f) }
    var net by remember { mutableLongStateOf(0L) }
    var bat by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            cpu = Meters.cpuLoad()
            DeviceCare.memory(ctx).let { ram = it.usedBytes.toFloat() / it.totalBytes }
            net = Meters.netRate()
            bat = DeviceCare.battery(ctx).percent
            delay(1500)
        }
    }
    val netFrac = (net / (5f * 1024 * 1024)).coerceIn(0.02f, 1f)
    Column(modifier.width(150.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        cpu?.let { MeterRow("CPU", it, "${(it * 100).toInt()}%") }
        MeterRow("RAM", ram, "${(ram * 100).toInt()}%")
        MeterRow("NET", netFrac, DeviceCare.fmt(net) + "/S")
        MeterRow("BAT", bat / 100f, "$bat%")
    }
}

@Composable
private fun MeterRow(label: String, frac: Float, value: String) {
    val anim by androidx.compose.animation.core.animateFloatAsState(frac, label = label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = PurpleLight, fontSize = 9.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(28.dp))
        Canvas(Modifier.weight(1f).height(3.dp)) {
            drawRect(Color(0x26FFFFFF))
            drawRect(Brush.horizontalGradient(listOf(Purple.copy(alpha = 0.6f), lerp(Purple, Color.White, 0.3f))), size = Size(size.width * anim, size.height))
        }
        Text(value, color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(58.dp).padding(start = 6.dp))
    }
}

/** Swinging 3D lightning bolt inside rotating orbit rings, with the S7R-d wordmark below. */
@Composable
fun HudHero(modifier: Modifier = Modifier, boltSize: Dp = 170.dp, showWordmark: Boolean = true) {
    val t = rememberTime()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(boltSize * 1.5f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val time = t.value
                val c = center; val r = size.minDimension / 2
                // glow
                drawCircle(Brush.radialGradient(listOf(Purple.copy(alpha = 0.35f), Color.Transparent), c, r), r)
                // orbit rings
                listOf(Triple(0.95f, 0.38f, 18f), Triple(0.82f, 0.55f, -24f), Triple(0.70f, 0.70f, 0f)).forEachIndexed { i, (w, h, speed) ->
                    rotate(time * speed + i * 60f, c) {
                        drawOval(lerp(Purple, Color.White, 0.4f).copy(alpha = 0.45f), Offset(c.x - r * w, c.y - r * h), Size(2 * r * w, 2 * r * h), style = Stroke(1.2f * density))
                    }
                }
            }
            Canvas(
                Modifier.size(boltSize).graphicsLayer {
                    rotationY = 32f * sin(t.value * 0.9f)
                    cameraDistance = 14f * density
                },
            ) { drawBolt(sin(t.value * 0.9f)) }
        }
        if (showWordmark) {
            HeroWordmark((boltSize.value * 0.42f).coerceIn(40f, 72f))
            Text("BUILT DIFFERENT", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp, letterSpacing = 6.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

private fun DrawScope.drawBolt(swing: Float) {
    val s = size.minDimension / 108f
    fun path() = Path().apply {
        moveTo(60f * s, 22f * s); lineTo(32f * s, 60f * s); lineTo(50f * s, 60f * s); lineTo(42f * s, 90f * s)
        lineTo(76f * s, 46f * s); lineTo(57f * s, 46f * s); lineTo(66f * s, 22f * s); close()
    }
    val p = path()
    // Extrusion: stacked copies shifted opposite to the swing give a solid 3D edge.
    val depth = 8 * s
    val steps = 10
    for (i in steps downTo 1) {
        translate(-swing * depth * i / steps + depth * 0.3f * i / steps, depth * 0.35f * i / steps) {
            drawPath(p, lerp(PurpleDeep, Purple, 0.4f * (1f - i.toFloat() / steps)))
        }
    }
    drawPath(p, Brush.linearGradient(listOf(Color(0xFFFFF0FF), lerp(Purple, Color(0xFFF0ABFC), 0.5f), Purple), Offset(40 * s, 22 * s), Offset(70 * s, 90 * s)))
    // Specular streak
    drawPath(p, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f * (0.5f + 0.5f * swing)), Color.Transparent), Offset(30 * s, 20 * s), Offset(60 * s, 55 * s)))
}

@Composable
fun HeroWordmark(size: Float) {
    val text = buildAnnotatedString {
        append("S7R"); withStyle(SpanStyle(color = Purple)) { append("-") }; append("d")
    }
    Box {
        for (i in 4 downTo 1) {
            Text(text, color = lerp(PurpleDeep, Purple, 0.25f * (4 - i)), fontSize = size.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.offset(x = (i * 1.2f).dp, y = (i * 1.5f).dp))
        }
        Text(text, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.Black,
            style = TextStyle(shadow = Shadow(Purple.copy(alpha = 0.8f), blurRadius = 30f)))
    }
}
