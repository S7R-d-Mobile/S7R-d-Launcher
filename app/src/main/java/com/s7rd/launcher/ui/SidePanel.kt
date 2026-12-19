package com.s7rd.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.SidePanelSide

/**
 * S7R-d side panel: a glowing handle on the screen edge. Tap it or drag it inward to slide out a panel
 * with every S7R-d page (Feed, Phone, Messages, Player, Network, Activity, Device Care…) and your recent apps.
 */
@Composable
fun SidePanel(vm: LauncherViewModel, side: SidePanelSide, visible: Boolean, openRequest: Int, onTool: (String) -> Unit, onLaunch: (AppEntry) -> Unit, onSettings: () -> Unit) {
    if (!visible) return
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(openRequest) { if (openRequest > 0) open = true }
    if (side == SidePanelSide.Off && !open) return
    val right = side != SidePanelSide.Left
    val s by vm.settings.collectAsStateWithLifecycle()
    val recents by vm.recents.collectAsStateWithLifecycle()
    val glow by rememberInfiniteTransition(label = "h").animateFloat(0.5f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "g")
    Box(Modifier.fillMaxSize()) {
        if (!open) Box(
            Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart).offset(y = (-80).dp)
                .width(22.dp).height(120.dp)
                .pointerInput(right) { var dx = 0f; detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if ((right && dx < -30f) || (!right && dx > 30f)) open = true }) { _, d -> dx += d } }
                .clickable { open = true },
            contentAlignment = if (right) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.width(6.dp).height(90.dp).clip(RoundedCornerShape(3.dp)).background(Purple.copy(alpha = glow)))
        }
        AnimatedVisibility(open, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
            Box(Modifier.fillMaxSize().background(Color(0x88000000)).clickable { open = false })
        }
        AnimatedVisibility(open, modifier = Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart),
            enter = slideInHorizontally(spring(0.75f, 400f)) { if (right) it else -it } + fadeIn(),
            exit = slideOutHorizontally(tween(180)) { if (right) it else -it } + fadeOut()) {
            BackHandler { open = false }
            Column(
                Modifier.padding(horizontal = 8.dp).width(118.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xF0241336), Color(0xF00E0818))))
                    .pointerInput(right) { var dx = 0f; detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if ((right && dx > 40f) || (!right && dx < -40f)) open = false }) { _, d -> dx += d } }
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Wordmark(size = 16)
                val items = listOf("📰" to "feed", "📞" to "dialer", "💬" to "messages", "▶" to "player", "📶" to "network", "🕘" to "activity", "✦" to "care", "⌗" to "qr")
                val labels = mapOf("feed" to "My Feed", "dialer" to "Phone", "messages" to "Messages", "player" to "Player", "network" to "Network", "activity" to "Activity", "care" to "Care", "qr" to "QR")
                items.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (ic, t) ->
                            Column(Modifier.width(48.dp).clip(RoundedCornerShape(14.dp)).clickable { open = false; onTool(t) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(40.dp).clip(CircleShape).background(Purple.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) { Text(ic, fontSize = 18.sp) }
                                Text(labels[t]!!, color = Color.White, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (recents.isNotEmpty()) {
                    Text("Recent", color = PurpleLight, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                    recents.take(4).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { a -> Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { open = false; onLaunch(a) }) { AppIconImage(a, s, 40) } }
                        }
                    }
                }
                Text("⚙", fontSize = 18.sp, color = Color.White, modifier = Modifier.clip(CircleShape).clickable { open = false; onSettings() }.padding(6.dp))
            }
        }
    }
}
