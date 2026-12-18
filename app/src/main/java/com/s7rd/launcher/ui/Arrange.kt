package com.s7rd.launcher.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.Settings
import kotlin.math.roundToInt

/**
 * Arrange mode for home icons: icons wiggle; drag any icon anywhere on the screen, left, right, up or down,
 * including into empty spaces. Dropping on another icon swaps the two.
 */
@Composable
fun ArrangeGrid(vm: LauncherViewModel, slots: List<AppEntry?>, s: Settings, columns: Int, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    var cell by remember { mutableStateOf(IntSize(1, 1)) }
    var area by remember { mutableStateOf(IntSize(1, 1)) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    val wiggle by rememberInfiniteTransition(label = "wiggle").animateFloat(-2.2f, 2.2f, infiniteRepeatable(tween(140), RepeatMode.Reverse), label = "w")
    // Enough rows to fill the screen, so there is free space to drop icons into.
    val cellH = (s.iconSize + 38)
    val rows = maxOf((slots.size + columns - 1) / columns + 1, (area.height / (cellH * LocalDensity.current.density)).toInt().coerceAtLeast(4))
    val total = rows * columns

    fun target(): Int {
        if (dragIndex < 0) return -1
        val col = (dragIndex % columns + (drag.x / cell.width).roundToInt()).coerceIn(0, columns - 1)
        val row = (dragIndex / columns + (drag.y / cell.height).roundToInt()).coerceIn(0, rows - 1)
        return row * columns + col
    }
    val tgt = target()

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Drag icons anywhere. Drop on an icon to swap.", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("Done", color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Purple).clickable { onDone() }.padding(horizontal = 18.dp, vertical = 8.dp))
        }
        Box(Modifier.fillMaxWidth().weight(1f).onSizeChanged { area = it }) {
            Column {
                repeat(rows) { r ->
                    Row(Modifier.fillMaxWidth().height(cellH.dp)) {
                        repeat(columns) { c ->
                            val i = r * columns + c
                            val app = slots.getOrNull(i)
                            val isTarget = dragIndex >= 0 && i == tgt && i != dragIndex
                            Box(
                                Modifier.weight(1f).fillMaxHeight().padding(3.dp)
                                    .let { if (r == 0 && c == 0) it.onSizeChanged { sz -> cell = IntSize(sz.width.coerceAtLeast(1) + 6, sz.height.coerceAtLeast(1) + 6) } else it }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isTarget) Purple.copy(alpha = 0.35f) else if (dragIndex >= 0) Color(0x14FFFFFF) else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (app != null) {
                                    // The icon in the target cell slides to the dragged icon's old spot (swap preview).
                                    val swapping = isTarget
                                    val dx by animateFloatAsState(if (swapping) ((dragIndex % columns) - c) * cell.width.toFloat() else 0f, label = "dx")
                                    val dy by animateFloatAsState(if (swapping) ((dragIndex / columns) - r) * cell.height.toFloat() else 0f, label = "dy")
                                    Box(
                                        Modifier
                                            .zIndex(if (i == dragIndex) 1f else 0f)
                                            .graphicsLayer {
                                                if (i == dragIndex) { translationX = drag.x; translationY = drag.y; scaleX = 1.15f; scaleY = 1.15f }
                                                else { translationX = dx; translationY = dy; rotationZ = if (i % 2 == 0) wiggle else -wiggle }
                                            }
                                            .pointerInput(i, slots.size) {
                                                detectDragGestures(
                                                    onDragStart = { dragIndex = i; drag = Offset.Zero; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                                    onDrag = { ch, d -> ch.consume(); drag += d },
                                                    onDragEnd = { val t = target(); if (t in 0 until total && t != dragIndex) vm.moveSlot(dragIndex, t); dragIndex = -1; drag = Offset.Zero },
                                                    onDragCancel = { dragIndex = -1; drag = Offset.Zero },
                                                )
                                            },
                                    ) { AppIconImage(app, s) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
