package com.s7rd.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.Actions
import com.s7rd.launcher.Chat
import com.s7rd.launcher.ChatHub
import com.s7rd.launcher.LauncherViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** S7R-d Chats: one inbox for WhatsApp, Telegram, SMS… with reply from here. */
@Composable
fun ChatsScreen(vm: LauncherViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val chats by ChatHub.chats.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    var enabled by remember { mutableStateOf(ChatHub.enabled(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { enabled = ChatHub.enabled(ctx) }
    var openKey by rememberSaveableString()
    var filter by remember { mutableStateOf<String?>(null) }
    val open = chats.firstOrNull { it.key == openKey }
    androidx.activity.compose.BackHandler(open != null) { openKey = null }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Color(0xFF0B0811)))).systemBarsPadding().imePadding(),
    ) {
        // Compact header
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 28.sp, modifier = Modifier.clip(CircleShape).clickable { if (open != null) openKey = null else onClose() }.padding(horizontal = 10.dp))
            if (open == null) {
                Wordmark(size = 18)
                Text("  Chats", color = PurpleLight, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val total = chats.sumOf { it.unread }
                if (total > 0) Badge(total)
            } else {
                val app = apps.firstOrNull { it.packageName == open.pkg }
                if (app != null) AppIconImage(app, s, 30)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(open.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(open.appName, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                }
                Text("Open app", color = PurpleLight, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { ChatHub.open(ctx, open) }.padding(8.dp))
            }
        }

        when {
            !ChatHub.AVAILABLE -> Column(Modifier.fillMaxWidth().padding(20.dp)) {
                S7rdCard("Chats is paused in this version") {
                    Text(
                        "Google Play Protect blocks apps installed outside the Play Store if they can read notifications, so this version of S7R-d doesn't include that part.\n\n" +
                            "Chats (read & reply to WhatsApp, Telegram, SMS) and icon badges will return when S7R-d is published on the Play Store, where Google reviews it.\n\n" +
                            "Everything else works as before.",
                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, lineHeight = 19.sp,
                    )
                }
            }
            !enabled -> Column(Modifier.fillMaxWidth().padding(20.dp)) {
                S7rdCard("Read & reply to messages here") {
                    Text(
                        "Turn on \"S7R-d Chats & badges\" so S7R-d can show your WhatsApp, Telegram, SMS and other message notifications here, " +
                            "let you reply without opening the app, and put unread counts on app icons.\n\n" +
                            "• Works through Android's notification access (like a smartwatch).\n" +
                            "• Messages stay on this phone, in memory only. Nothing is uploaded or saved.\n" +
                            "• You can turn it off any time in the same place.",
                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Turn on", color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Purple).clickable { Actions.startOrToast(ctx, ChatHub.settingsIntent(ctx)) }.padding(horizontal = 22.dp, vertical = 10.dp),
                    )
                }
            }
            open != null -> Conversation(open)
            else -> {
                val appsWithChats = chats.map { it.appName }.distinct()
                if (appsWithChats.size > 1) androidx.compose.foundation.lazy.LazyRow(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Chip("All", filter == null) { filter = null } }
                    items(appsWithChats) { a -> Chip(a, filter == a) { filter = a } }
                }
                val shown = chats.filter { filter == null || it.appName == filter }
                if (shown.isEmpty()) Text(
                    "No messages yet. New WhatsApp, Telegram and SMS messages will appear here.\n\nNote: only messages that arrive as notifications show here (Android doesn't let other apps read old chat history).",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(24.dp),
                )
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shown, key = { it.key }) { c ->
                        val app = apps.firstOrNull { it.packageName == c.pkg }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF))
                                .clickable { openKey = c.key; ChatHub.markRead(c.key) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple, PurpleDeep))), contentAlignment = Alignment.Center) {
                                Text(c.title.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                                if (app != null) Box(Modifier.align(Alignment.BottomEnd)) { AppIconImage(app, s, 18) }
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(time(c.updated), color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val last = c.messages.lastOrNull()
                                    Text(
                                        (if (last?.mine == true) "You: " else "") + (last?.text ?: ""),
                                        color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                    )
                                    if (c.unread > 0) Badge(c.unread)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Conversation(c: Chat) {
    val ctx = LocalContext.current
    var text by remember(c.key) { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(c.messages.size) { if (c.messages.isNotEmpty()) list.animateScrollToItem(c.messages.size - 1) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(c.messages) { m ->
            Box(Modifier.fillMaxWidth(), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Column(
                    Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (m.mine) 18.dp else 4.dp, bottomEnd = if (m.mine) 4.dp else 18.dp))
                        .background(if (m.mine) Brush.linearGradient(listOf(Purple, PurpleDeep)) else Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x22FFFFFF))))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (!m.mine && m.sender != c.title) Text(m.sender, color = PurpleLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(m.text, color = Color.White, fontSize = 14.sp)
                    Text(time(m.time), color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }
    if (!c.canReply) Text("Reply isn't available for this chat right now (the app didn't offer a Reply button). Tap Open app.", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color(0x22FFFFFF)).border(1.dp, Purple.copy(alpha = 0.4f), RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 11.dp)) {
            if (text.isEmpty()) Text("Message ${c.title}…", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
            BasicTextField(
                text, { text = it }, textStyle = TextStyle(color = Color.White, fontSize = 14.sp), cursorBrush = SolidColor(PurpleLight),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank()) { ChatHub.reply(ctx, c.key, text.trim())?.let { Actions.toast(ctx, it) } ?: run { text = "" } } }),
                modifier = Modifier.fillMaxWidth(), maxLines = 4,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (text.isBlank()) Color(0x33FFFFFF) else Purple)
                .clickable(enabled = text.isNotBlank()) { ChatHub.reply(ctx, c.key, text.trim())?.let { Actions.toast(ctx, it) } ?: run { text = "" } },
            contentAlignment = Alignment.Center,
        ) { Text("➤", color = Color.White, fontSize = 18.sp) }
    }
}

@Composable
fun Badge(n: Int, modifier: Modifier = Modifier) {
    Box(modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).clip(CircleShape).background(Color(0xFFEF4444)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Text(if (n > 99) "99+" else n.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (on) Color.White else Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Purple else Color(0x1AFFFFFF)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun rememberSaveableString() = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

private fun time(t: Long): String {
    val d = Date(t); val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) == SimpleDateFormat("yyyyMMdd", Locale.US).format(d)
    return SimpleDateFormat(if (today) "HH:mm" else "d MMM", Locale.getDefault()).format(d)
}
