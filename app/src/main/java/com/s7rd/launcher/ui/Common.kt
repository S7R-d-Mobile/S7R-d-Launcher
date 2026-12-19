package com.s7rd.launcher.ui

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.LauncherViewModel
import android.content.pm.ShortcutInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.s7rd.launcher.IconShape
import com.s7rd.launcher.Settings
import com.s7rd.launcher.AccentColor
import com.s7rd.launcher.IconPack
import com.s7rd.launcher.IconPackMap
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import kotlin.math.cos
import kotlin.math.sin

// S7R-d palette, matched to the wallpapers and animated logo. Accent is user-selectable;
// these getters read Compose state so the whole UI recolours instantly.
val accentState = mutableStateOf(AccentColor.Purple)
val Purple: Color get() = Color(accentState.value.argb)
val PurpleLight: Color get() = lerp(Purple, Color.White, 0.68f)
val PurpleDeep: Color get() = lerp(Purple, Color.Black, 0.55f)
val Ink = Color(0xFF0B0811)
val Glass = Color(0x33FFFFFF)
val CardBg = Color(0xCC17101F)

fun s7rdColors() = darkColorScheme(
    primary = Purple, onPrimary = Color.White,
    secondary = PurpleLight, tertiary = Color(0xFF6366F1),
    background = Ink, surface = Color(0xFF15101D), surfaceVariant = Color(0xFF241A30),
    surfaceContainer = Color(0xFF1B1424), surfaceContainerHigh = Color(0xFF221A2C),
    onSurface = Color.White, onSurfaceVariant = lerp(PurpleLight, Color.Gray, 0.3f), outline = lerp(Purple, Color.Black, 0.4f),
)

/** Maps an image's brightness onto one colour, keeping alpha: turns any icon into a single-hue S7R-d icon. */
fun duotone(c: Color, gain: Float = 1.35f): ColorFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0.299f * gain * c.red, 0.587f * gain * c.red, 0.114f * gain * c.red, 0f, 18f * c.red,
    0.299f * gain * c.green, 0.587f * gain * c.green, 0.114f * gain * c.green, 0f, 18f * c.green,
    0.299f * gain * c.blue, 0.587f * gain * c.blue, 0.114f * gain * c.blue, 0f, 18f * c.blue,
    0f, 0f, 0f, 1f, 0f,
)))

/** Recolours the purple S7R-d icon art to the chosen accent (hue rotation or greyscale). */
fun accentFilter(a: AccentColor): ColorFilter? = when {
    a.hue == null -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    a.hue == 0f -> null
    else -> ColorFilter.colorMatrix(hueMatrix(a.hue))
}

private fun hueMatrix(deg: Float): ColorMatrix {
    val r = Math.toRadians(deg.toDouble()); val c = cos(r).toFloat(); val s = sin(r).toFloat()
    val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
    return ColorMatrix(floatArrayOf(
        lr + c * (1 - lr) + s * (-lr), lg + c * (-lg) + s * (-lg), lb + c * (-lb) + s * (1 - lb), 0f, 0f,
        lr + c * (-lr) + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb + c * (-lb) + s * (-0.283f), 0f, 0f,
        lr + c * (-lr) + s * (-(1 - lr)), lg + c * (-lg) + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))
}

fun IconShape.shape(): Shape = when (this) {
    IconShape.Circle -> CircleShape
    IconShape.Squircle -> RoundedCornerShape(32)
    IconShape.Rounded -> RoundedCornerShape(20)
    IconShape.Square -> RoundedCornerShape(6)
    IconShape.Teardrop -> RoundedCornerShape(50, 50, 50, 14)
    IconShape.Hexagon -> GenericShape { sz, _ ->
        val w = sz.width; val h = sz.height
        moveTo(w * 0.5f, 0f); lineTo(w * 0.95f, h * 0.25f); lineTo(w * 0.95f, h * 0.75f); lineTo(w * 0.5f, h); lineTo(w * 0.05f, h * 0.75f); lineTo(w * 0.05f, h * 0.25f); close()
    }
    IconShape.Diamond -> GenericShape { sz, _ ->
        val w = sz.width; val h = sz.height; val t = 0.14f
        val pts = listOf(w * 0.5f to 0f, w to h * 0.5f, w * 0.5f to h, 0f to h * 0.5f)
        fun lerp(a: Pair<Float, Float>, b: Pair<Float, Float>) = (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
        val start = lerp(pts[0], pts[3]); moveTo(start.first, start.second)
        for (i in 0 until 4) {
            val c = pts[i]; val n = pts[(i + 1) % 4]
            val o = lerp(c, n); quadraticTo(c.first, c.second, o.first, o.second)
            val e = lerp(n, c); lineTo(e.first, e.second)
        }
        close()
    }
    IconShape.Shield -> GenericShape { sz, _ ->
        val w = sz.width; val h = sz.height
        moveTo(w * 0.5f, 0f); cubicTo(w * 0.7f, h * 0.08f, w * 0.88f, h * 0.08f, w, h * 0.06f); lineTo(w, h * 0.5f)
        cubicTo(w, h * 0.78f, w * 0.75f, h * 0.92f, w * 0.5f, h); cubicTo(w * 0.25f, h * 0.92f, 0f, h * 0.78f, 0f, h * 0.5f); lineTo(0f, h * 0.06f)
        cubicTo(w * 0.12f, h * 0.08f, w * 0.3f, h * 0.08f, w * 0.5f, 0f); close()
    }
    IconShape.Leaf -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 8, bottomEndPercent = 50, bottomStartPercent = 8)
    IconShape.Pebble -> GenericShape { sz, _ ->
        val w = sz.width; val h = sz.height
        moveTo(w * 0.5f, 0f); cubicTo(w * 0.9f, 0f, w, h * 0.2f, w, h * 0.48f); cubicTo(w, h * 0.85f, w * 0.8f, h, w * 0.48f, h)
        cubicTo(w * 0.15f, h, 0f, h * 0.82f, 0f, h * 0.5f); cubicTo(0f, h * 0.15f, w * 0.15f, 0f, w * 0.5f, 0f); close()
    }
}

/** 3D depth and animation layered on top of any icon: glossy highlight, rim light, shine sweep, float or pulse. */
@Composable
fun IconFx(s: Settings, size: Int, content: @Composable () -> Unit) {
    val shape = s.iconShape.shape()
    val lite = LocalLite.current || LocalPaused.current
    val anim = if (lite) com.s7rd.launcher.IconAnim.Off else s.iconAnim
    val t = if (anim == com.s7rd.launcher.IconAnim.Off) 0f else rememberInfiniteTransition(label = "iconfx").animateFloat(0f, 1f,
        infiniteRepeatable(tween(when (anim) { com.s7rd.launcher.IconAnim.Shine -> 4200; com.s7rd.launcher.IconAnim.Float -> 3000; else -> 2200 }, easing = LinearEasing)), label = "t").value
    val phase = remember { (Math.random() * 1000).toFloat() / 1000f }
    val tt = (t + phase) % 1f
    Box(Modifier.size(size.dp).graphicsLayer {
        if (anim == com.s7rd.launcher.IconAnim.Float) translationY = kotlin.math.sin(tt * 6.283f) * size * 0.05f * density
        if (anim == com.s7rd.launcher.IconAnim.Pulse) { val k = 1f + 0.035f * kotlin.math.sin(tt * 6.283f); scaleX = k; scaleY = k }
    }, contentAlignment = Alignment.Center) {
        if (s.icon3D) Box(Modifier.matchParentSize().graphicsLayer { translationY = size * 0.06f * density }.clip(shape).background(Color(0x66000000)))
        if (anim == com.s7rd.launcher.IconAnim.Pulse) Box(Modifier.matchParentSize().graphicsLayer { val k = 1.08f + 0.06f * kotlin.math.sin(tt * 6.283f); scaleX = k; scaleY = k; alpha = 0.45f + 0.35f * kotlin.math.sin(tt * 6.283f) }.clip(shape).background(Purple.copy(alpha = 0.5f)))
        content()
        if (s.icon3D) Box(Modifier.matchParentSize().clip(shape).background(Brush.verticalGradient(0f to Color(0x55FFFFFF), 0.45f to Color(0x08FFFFFF), 1f to Color(0x33000000))))
        if (anim == com.s7rd.launcher.IconAnim.Shine && tt < 0.35f) {
            val x = tt / 0.35f
            Box(Modifier.matchParentSize().clip(shape).drawWithContent {
                val w = this.size.width; val cx = -w * 0.6f + x * w * 2.2f
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x88FFFFFF), Color.Transparent), start = androidx.compose.ui.geometry.Offset(cx - w * 0.25f, 0f), end = androidx.compose.ui.geometry.Offset(cx + w * 0.25f, this.size.height)))
            })
        }
    }
}

@Composable
fun AppIconImage(app: AppEntry, s: Settings, size: Int = s.iconSize) = IconFx(s, size) { AppIconRaw(app, s, size) }

@Composable
private fun AppIconRaw(app: AppEntry, s: Settings, size: Int) {
    val shape = s.iconShape.shape()
    val m = Modifier.size(size.dp)
    val tile = Brush.linearGradient(listOf(lerp(PurpleDeep, Color(0xFF2A1D45), 0.5f), Color(0xFF161224)))
    val packRes = if (s.iconPack == IconPack.S7rd) IconPackMap.match(app) else null
    when {
        s.iconPack == IconPack.External ->
            if (app.packIcon != null) Image(app.packIcon, app.label, m)
            else if (app.adaptive) Image(app.icon, app.label, m.clip(shape)) else Image(app.icon, app.label, m)
        packRes != null -> Box(
            m.clip(shape).background(tile).border(1.dp, Purple.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(packRes), app.label, Modifier.fillMaxSize(0.8f), colorFilter = accentFilter(s.accent))
        }
        s.iconPack == IconPack.S7rd -> Box(
            m.clip(shape).background(tile).border(1.dp, Purple.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center,
        ) {
            // Auto-generated S7R-d icon: the app's own artwork recoloured into the accent (duotone).
            val art = app.fg ?: app.icon
            Image(art, app.label, Modifier.fillMaxSize(if (app.fg != null) 1f else 0.72f).clip(shape), colorFilter = duotone(PurpleLight))
        }
        s.iconPack == IconPack.Mono -> Box(m.clip(shape).background(tile), contentAlignment = Alignment.Center) {
            if (app.mono != null) Image(app.mono, app.label, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(PurpleLight))
            else Image(app.fg ?: app.icon, app.label, Modifier.fillMaxSize(if (app.fg != null) 1f else 0.72f).clip(shape), colorFilter = duotone(Color.White))
        }
        app.adaptive -> Image(app.icon, app.label, m.clip(shape))
        else -> Image(app.icon, app.label, m)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: AppEntry,
    s: Settings,
    showLabel: Boolean,
    onClick: () -> Unit,
    labelColor: Color = Color.White,
    vm: LauncherViewModel? = null,
    row: Boolean = false,
    menu: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var shortcuts by remember { mutableStateOf<List<ShortcutInfo>>(emptyList()) }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "press")
    val rootView = androidx.compose.ui.platform.LocalView.current
    var tapRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    val tileMod = Modifier
        .onGloballyPositioned { c -> val p = c.positionInWindow(); tapRect = android.graphics.Rect(p.x.toInt(), p.y.toInt(), (p.x + c.size.width).toInt(), (p.y + c.size.height).toInt()) }
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(16.dp))
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = { if (s.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); tapRect?.let { com.s7rd.launcher.LaunchFx.tapped(rootView, it) }; onClick() },
            onLongClick = {
                if (s.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                shortcuts = vm?.repo?.shortcuts(app).orEmpty()
                open = true
            },
        )
    Box {
        if (row) Row(tileMod.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIconImage(app, s, (s.iconSize * 0.8f).toInt())
            Spacer(Modifier.width(14.dp))
            Text(app.label, color = labelColor, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (vm?.isLocked(app) == true) Text("🔒", fontSize = 12.sp)
            val badge = com.s7rd.launcher.ChatHub.badges.collectAsState().value[app.packageName] ?: 0
            if (badge > 0 && s.badges) Badge(badge)
        } else Column(
            Modifier
                .onGloballyPositioned { c -> val p = c.positionInWindow(); tapRect = android.graphics.Rect(p.x.toInt(), p.y.toInt(), (p.x + c.size.width).toInt(), (p.y + c.size.height).toInt()) }
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { if (s.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); tapRect?.let { com.s7rd.launcher.LaunchFx.tapped(rootView, it) }; onClick() },
                    onLongClick = {
                        if (s.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        shortcuts = vm?.repo?.shortcuts(app).orEmpty()
                        open = true
                    },
                )
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (s.iconGlow && !LocalLite.current) IconGlow(s.iconSize, pressed)
                AppIconImage(app, s)
                if (app.isWork) Box(
                    Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape)
                        .background(Purple).border(1.dp, Ink, CircleShape),
                )
                val badge = com.s7rd.launcher.ChatHub.badges.collectAsState().value[app.packageName] ?: 0
                if (badge > 0 && s.badges) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
            }
            if (showLabel) {
                Spacer(Modifier.height(4.dp))
                Text(
                    app.label, color = labelColor, fontSize = s.labelSize.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.width((s.iconSize + 22).dp),
                    style = LocalTextStyle.current.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)),
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            shortcuts.forEach { sc ->
                DropdownMenuItem(
                    text = { Text((sc.shortLabel ?: sc.longLabel ?: "").toString(), color = PurpleLight) },
                    onClick = { open = false; vm?.repo?.startShortcut(sc) },
                )
            }
            if (shortcuts.isNotEmpty()) HorizontalDivider()
            menu { open = false }
        }
    }
}

@Composable
fun S7rdCard(title: String?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CardBg)
            .border(1.dp, Color(0x33A855F7), RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title.uppercase(), color = PurpleLight, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                action?.invoke()
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

/** The S7R-d wordmark: bolt + "S7R-d", with a purple hyphen like the logo. */
@Composable
fun Wordmark(size: Int = 22, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("⚡", fontSize = (size * 0.9).sp, color = PurpleLight)
        Spacer(Modifier.width(4.dp))
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("S7R")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = Purple)); append("-"); pop()
                append("d")
            },
            fontSize = size.sp, fontWeight = FontWeight.Black, color = Color.White,
        )
    }
}

@Composable
fun UsageBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x22FFFFFF))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF6366F1), Purple, Color(0xFFE879F9)))),
        )
    }
}

/** One-line, compact search pill (44 dp) used in the drawer and settings. */
@Composable
fun CompactSearch(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focus: androidx.compose.ui.focus.FocusRequester? = null,
    onGo: () -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Color(0x1FFFFFFF))
            .border(1.dp, Purple.copy(alpha = 0.35f), RoundedCornerShape(22.dp)).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⌕", color = PurpleLight, fontSize = 18.sp)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            androidx.compose.foundation.text.BasicTextField(
                value, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(PurpleLight),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { onGo() }),
                modifier = Modifier.fillMaxWidth().let { m -> if (focus != null) m.focusRequester(focus) else m },
            )
        }
        if (value.isNotEmpty()) Text("✕", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.clip(CircleShape).clickable { onChange("") }.padding(8.dp))
        trailing()
    }
}


/** Soft breathing S7R-d glow behind an icon; brighter while pressed. */
@Composable
fun IconGlow(size: Int, pressed: Boolean) {
    val inf = rememberInfiniteTransition(label = "glow")
    val breathe by inf.animateFloat(0.18f, 0.32f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val a by animateFloatAsState(if (pressed) 0.7f else breathe, tween(160), label = "a")
    val c = Purple
    Canvas(Modifier.size((size * 1.35f).dp)) {
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), center, this.size.minDimension / 2), this.size.minDimension / 2)
    }
}
