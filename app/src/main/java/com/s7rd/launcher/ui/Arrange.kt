package com.s7rd.launcher.ui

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
 * Arrange mode for home icons: icons wiggle; drag any icon up, down, left or right to a new spot.
 * Other icons slide out of the way while you drag.
 */
@Composable
fun ArrangeGrid(vm: LauncherViewModel, home: List<AppEntry>, s: Settings, columns: Int, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    var cell by remember { mutableStateOf(IntSize(1, 1)) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    val wiggle by rememberInfiniteTransition(label = "wiggle").animateFloat(-2.2f, 2.2f, infiniteRepeatable(tween(140), RepeatMode.Reverse), label = "w")

    fun target(): Int {
        if (dragIndex < 0) return -1
        val col = dragIndex % columns + (drag.x / cell.width).roundToInt()
        val row = dragIndex / columns + (drag.y / cell.height).roundToInt()
        return (row * columns + col.coerceIn(0, columns - 1)).coerceIn(0, home.size - 1)
    }
    val tgt = target()

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Drag icons to move them", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("Done", color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Purple).clickable { onDone() }.padding(horizontal = 18.dp, vertical = 8.dp))
        }
        Box(Modifier.fillMaxWidth()) {
            val rows = (home.size + columns - 1) / columns
            Column {
                repeat(rows) { r ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(columns) { c ->
                            val i = r * columns + c
                            Box(Modifier.weight(1f).padding(vertical = 4.dp).let { if (r == 0 && c == 0) it.onSizeChanged { sz -> cell = IntSize(sz.width.coerceAtLeast(1), sz.height.coerceAtLeast(1) + 8) } else it }, contentAlignment = Alignment.Center) {
                                if (i < home.size) {
                                    val app = home[i]
                                    // While dragging, neighbours shift by one cell toward the gap.
                                    val shift = when {
                                        dragIndex < 0 || i == dragIndex -> 0
                                        dragIndex < tgt && i in (dragIndex + 1)..tgt -> -1
                                        dragIndex > tgt && i in tgt until dragIndex -> 1
                                        else -> 0
                                    }
                                    val dest = i + shift
                                    val dx by animateFloatAsState(((dest % columns) - (i % columns)) * cell.width.toFloat(), label = "dx")
                                    val dy by animateFloatAsState(((dest / columns) - (i / columns)) * cell.height.toFloat(), label = "dy")
                                    Box(
                                        Modifier
                                            .zIndex(if (i == dragIndex) 1f else 0f)
                                            .graphicsLayer {
                                                if (i == dragIndex) { translationX = drag.x; translationY = drag.y; scaleX = 1.15f; scaleY = 1.15f }
                                                else { translationX = dx; translationY = dy; rotationZ = if (i % 2 == 0) wiggle else -wiggle }
                                            }
                                            .pointerInput(i, home.size) {
                                                detectDragGestures(
                                                    onDragStart = { dragIndex = i; drag = Offset.Zero; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                                    onDrag = { ch, d -> ch.consume(); drag += d },
                                                    onDragEnd = { val t = target(); if (t >= 0 && t != dragIndex) vm.moveHome(dragIndex, t); dragIndex = -1; drag = Offset.Zero },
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
