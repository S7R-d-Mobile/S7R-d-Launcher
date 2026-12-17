package com.s7rd.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import com.s7rd.launcher.BarStyle

/**
 * Themed top bar (status bar) and navigation bar backgrounds. A launcher can paint behind the
 * system bars of its own screens; the bar icons and buttons themselves belong to Android.
 */
@Composable
fun SystemBars(style: BarStyle) {
    if (style == BarStyle.Clear) return
    Box(Modifier.fillMaxSize()) {
        BarStrip(style, top = true, modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars))
        BarStrip(style, top = false, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun BarStrip(style: BarStyle, top: Boolean, modifier: Modifier) {
    val accent = Purple
    val px = with(LocalDensity.current) { 1f * density }
    Canvas(modifier) {
        when (style) {
            BarStyle.Solid -> drawRect(Ink)
            BarStyle.Glow -> drawRect(Brush.verticalGradient(
                if (top) listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.12f)) else listOf(accent.copy(alpha = 0.12f), accent.copy(alpha = 0.55f))))
            BarStyle.Pattern -> {
                drawRect(Ink.copy(alpha = 0.85f))
                val step = 10 * px
                var x = 0f
                while (x < size.width + size.height) {
                    drawLine(accent.copy(alpha = 0.22f), Offset(x, 0f), Offset(x - size.height, size.height), strokeWidth = px)
                    x += step
                }
            }
            BarStyle.Clear -> {}
        }
        // Thin accent edge on the side facing the content, like the dock outline.
        val y = if (top) size.height - px else 0f
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent)), Offset(0f, y), Offset(size.width, y), strokeWidth = px)
    }
}
