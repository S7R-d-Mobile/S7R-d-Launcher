package com.s7rd.launcher.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.AppLock
import com.s7rd.launcher.LockMethod
import kotlinx.coroutines.launch

/** Full-screen S7R-d lock for a locked app: PIN keypad or password, with fingerprint / face button. */
@Composable
fun LockScreen(r: AppLock.Request) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var entry by remember(r) { mutableStateOf("") }
    val pinLen = remember(r) { AppLock.length(ctx, LockMethod.Pin) }
    var error by remember(r) { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val act = ctx as? androidx.fragment.app.FragmentActivity
    val bio = { act?.let { AppLock.biometric(it, r.title) { AppLock.pending.value = null; r.onOk() } } }
    LaunchedEffect(r) { if (r.allowBio) bio() }
    androidx.activity.compose.BackHandler { AppLock.cancel() }

    fun submit() {
        val e = AppLock.submit(ctx, entry)
        if (e != null) {
            error = e; entry = ""
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch { for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) shake.animateTo(x, tween(45)) }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xF21A0E2B), Color(0xFA0B0811))))
            .clickable(enabled = false) {}
            .systemBarsPadding().imePadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(0.6f))
        Box(Modifier.size(84.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Purple.copy(alpha = 0.55f), Color.Transparent))), contentAlignment = Alignment.Center) {
            Text("🔒", fontSize = 38.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text(r.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(if (r.method == LockMethod.Pin) "Enter your PIN" else "Enter your password", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
        Spacer(Modifier.height(22.dp))

        Box(Modifier.graphicsLayer { translationX = shake.value * density }) {
            if (r.method == LockMethod.Pin) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(if (pinLen > 0) pinLen else maxOf(4, entry.length)) { i ->
                        Box(Modifier.size(16.dp).clip(CircleShape).then(
                            if (i < entry.length) Modifier.background(Brush.linearGradient(listOf(PurpleLight, Purple))) else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                        ))
                    }
                }
            } else {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                Box(Modifier.width(280.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x22FFFFFF)).border(1.dp, Purple.copy(alpha = 0.5f), RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 14.dp)) {
                    if (entry.isEmpty()) Text("Password", color = Color.White.copy(alpha = 0.4f), fontSize = 16.sp)
                    BasicTextField(
                        entry, { entry = it; error = null }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 18.sp, letterSpacing = 3.sp),
                        cursorBrush = SolidColor(PurpleLight), visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
        }
        Text(error ?: " ", color = Color(0xFFFF8A8A), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.weight(0.4f))

        if (r.method == LockMethod.Pin) {
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del")
            keys.chunked(3).forEach { row ->
                Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    row.forEach { k ->
                        val show = k != "bio" || r.allowBio
                        Box(
                            Modifier.size(74.dp).clip(CircleShape)
                                .background(if (k.length == 1) Color(0x1FFFFFFF) else Color.Transparent)
                                .clickable(enabled = show) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); error = null
                                    when (k) {
                                        "del" -> entry = entry.dropLast(1)
                                        "bio" -> bio()
                                        else -> if (entry.length < 8) { entry += k; if (entry.length == pinLen) submit() }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                when (k) { "del" -> "⌫"; "bio" -> if (show) "☝" else ""; else -> k },
                                color = Color.White, fontSize = if (k.length == 1) 28.sp else 24.sp, fontWeight = FontWeight.Light,
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 6.dp)) {
                Text("Cancel", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { AppLock.cancel() }.padding(12.dp))
                if (entry.length >= 4) Text("OK", color = PurpleLight, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { submit() }.padding(12.dp))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Cancel", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { AppLock.cancel() }.padding(horizontal = 20.dp, vertical = 12.dp))
                if (r.allowBio) Text("☝ Fingerprint / face", color = Color.White, modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0x22FFFFFF)).clickable { bio() }.padding(horizontal = 20.dp, vertical = 12.dp))
                Text("Unlock", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Purple).clickable { submit() }.padding(horizontal = 22.dp, vertical = 12.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
        Text("Forgot ${if (r.method == LockMethod.Pin) "PIN" else "password"}? Use phone lock", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 18.dp).clip(RoundedCornerShape(12.dp)).clickable { act?.let { AppLock.recover(it) } }.padding(8.dp))
        Spacer(Modifier.height(12.dp))
        Wordmark(size = 14)
    }
}
