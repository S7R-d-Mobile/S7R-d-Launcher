package com.s7rd.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.Actions
import com.s7rd.launcher.CallerId
import com.s7rd.launcher.Hub
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class SimInfo(val subId: Int, val label: String)

/** Calls and SMS go through S7R-d Link when it's allowed (so the SIM can be chosen); otherwise the phone's own app finishes the step. */
object PhoneActions {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pads", Context.MODE_PRIVATE)
    fun sim(ctx: Context) = prefs(ctx).getInt("sim", -1)
    fun setSim(ctx: Context, id: Int) = prefs(ctx).edit().putInt("sim", id).apply()
    fun call(ctx: Context, number: String) {
        if (number.isBlank()) return
        com.s7rd.launcher.Contacts.addRecent(ctx, number)
        if (Hub.companionCanPhone(ctx)) {
            val j = JSONObject().put("t", "dial").put("number", number); sim(ctx).takeIf { it > 0 }?.let { j.put("sim", it) }
            Hub.request(ctx, j)
        } else Actions.startOrToast(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
    }
}

@Composable
private fun rememberSims(): List<SimInfo> {
    val ctx = LocalContext.current
    var sims by remember { mutableStateOf(emptyList<SimInfo>()) }
    LaunchedEffect(Unit) {
        if (Hub.companionCanPhone(ctx)) Hub.request(ctx, JSONObject().put("t", "getSims"))
        Hub.events.collect { j ->
            if (j.optString("t") == "sims") {
                val a = j.optJSONArray("items") ?: return@collect
                sims = (0 until a.length()).map { a.getJSONObject(it) }.map { SimInfo(it.optInt("subId"), "SIM ${it.optInt("slot") + 1} · ${it.optString("carrier")}") }
            }
        }
    }
    return sims
}

@Composable
fun SimChips(sims: List<SimInfo>) {
    val ctx = LocalContext.current
    if (sims.size < 2) return
    var sel by remember { mutableIntStateOf(PhoneActions.sim(ctx)) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        FilterChip(selected = sel <= 0, onClick = { sel = -1; PhoneActions.setSim(ctx, -1) }, label = { Text("Default SIM", fontSize = 12.sp) })
        sims.forEach { s -> FilterChip(selected = sel == s.subId, onClick = { sel = s.subId; PhoneActions.setSim(ctx, s.subId) }, label = { Text(s.label, fontSize = 12.sp) }) }
    }
}

@Composable
private fun LinkNeeded(what: String) {
    val ctx = LocalContext.current
    S7rdCard("Needs S7R-d Link") {
        Text("$what come from the S7R-d Link add-on, so the launcher itself stays Play Protect friendly. Install S7R-d Link, open it and turn on ${if (what.startsWith("Messages")) "SMS" else "Calls"}.",
            color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        if (Hub.companionInstalled(ctx)) TextButton(onClick = { ctx.packageManager.getLaunchIntentForPackage(Hub.COMPANION)?.let { Actions.startOrToast(ctx, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text("Open S7R-d Link") }
    }
}

private fun timeLabel(t: Long): String {
    val d = System.currentTimeMillis() - t
    return when { d < 86_400_000L -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t)); d < 7 * 86_400_000L -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(t)); else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(t)) }
}

/** S7R-d Phone: Recents (from S7R-d Link), Keypad and Contacts, with SIM choice and caller tags. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneApp(initial: String, onClose: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(if (initial.isNotEmpty() || !Hub.companionHasCalls(ctx)) 1 else 0) }
    val sims = rememberSims()
    var calls by remember { mutableStateOf<List<JSONObject>?>(null) }
    var tagFor by remember { mutableStateOf<String?>(null) }
    var ver by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        if (Hub.companionHasCalls(ctx)) Hub.request(ctx, JSONObject().put("t", "getCallLog")) else calls = emptyList()
        Hub.events.collect { j ->
            when (j.optString("t")) {
                "callLog" -> calls = j.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
                "call" -> if (j.optString("state") == "ended") Hub.request(ctx, JSONObject().put("t", "getCallLog"))
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink)))) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        Column(Modifier.weight(1f)) { Wordmark(size = 24); Text("Recents", color = PurpleLight, fontSize = 14.sp) }
                        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
                    }
                    SimChips(sims)
                    val list = calls
                    when {
                        !Hub.companionHasCalls(ctx) -> LinkNeeded("Your recent calls")
                        list == null -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple)
                        list.isEmpty() -> Text("No calls yet.", color = Color.White.copy(alpha = 0.6f))
                        else -> LazyColumn(Modifier.weight(1f)) {
                            items(list) { c ->
                                val num = c.optString("number"); val type = c.optString("type")
                                val tag = remember(num, ver) { CallerId.tag(ctx, num) }
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(onClick = { PhoneActions.call(ctx, num) }, onLongClick = { tagFor = num })
                                    .padding(vertical = 8.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(when (type) { "in" -> "↙"; "out" -> "↗"; else -> "✕" }, fontSize = 18.sp,
                                        color = when (type) { "in" -> Color(0xFF34D399); "out" -> PurpleLight; else -> Color(0xFFF87171) }, modifier = Modifier.width(26.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(c.optString("name").ifBlank { num }, color = if (type == "missed") Color(0xFFF87171) else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(listOfNotNull(tag?.let { "🏷 $it" }, num.takeIf { c.optString("name") != it }, timeLabel(c.optLong("time"))).joinToString(" · "),
                                            color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1)
                                    }
                                    IconButton(onClick = { onMessage(num) }) { Text("💬") }
                                    IconButton(onClick = { tagFor = num }) { Text("🏷") }
                                }
                            }
                        }
                    }
                }
                1 -> Column(Modifier.fillMaxSize()) {
                    if (sims.size > 1) Box(Modifier.statusBarsPadding().padding(horizontal = 16.dp)) { SimChips(sims) }
                    Box(Modifier.weight(1f)) { DialerPad(initial = initial, onClose = onClose, onMessage = onMessage) }
                }
                else -> ContactsTab(onClose, onMessage)
            }
        }
        NavigationBar(containerColor = Color(0xFF120A1E)) {
            listOf("🕘" to "Recents", "⌨" to "Keypad", "👥" to "Contacts").forEachIndexed { i, (ic, l) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(ic, fontSize = 20.sp) }, label = { Text(l) })
            }
        }
    }
    tagFor?.let { n ->
        var custom by remember { mutableStateOf(CallerId.tag(ctx, n) ?: "") }
        AlertDialog(onDismissRequest = { tagFor = null }, title = { Text("Tag $n") },
            text = {
                Column {
                    Text("Shown when this number calls you. Kept only on this phone.", fontSize = 12.sp)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("⚠ Spam", "Delivery", "Bank", "Work", "Family", "Friend").forEach { t -> AssistChip(onClick = { custom = t }, label = { Text(t) }) }
                    }
                    OutlinedTextField(custom, { custom = it }, singleLine = true, label = { Text("Tag") })
                }
            },
            confirmButton = { TextButton(onClick = { CallerId.setTag(ctx, n, custom); ver++; tagFor = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { CallerId.setTag(ctx, n, null); ver++; tagFor = null }) { Text("Remove tag") } })
    }
}

@Composable
private fun ContactsTab(onClose: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val (contacts, ask) = rememberContacts()
    LaunchedEffect(Unit) { ask() }
    var q by remember { mutableStateOf("") }
    val shown = remember(q, contacts) { if (q.isBlank()) contacts else com.s7rd.launcher.Contacts.search(contacts, q, 500) }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Column(Modifier.weight(1f)) { Wordmark(size = 24); Text("Contacts · ${contacts.size}", color = PurpleLight, fontSize = 14.sp) }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        }
        OutlinedTextField(q, { q = it }, placeholder = { Text("Search name or number") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown.size) { i -> val c = shown[i]
                val head = c.name.take(1).uppercase()
                if (i == 0 || shown[i - 1].name.take(1).uppercase() != head) Text(head, color = Purple, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, start = 6.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { PhoneActions.call(ctx, c.number) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple, PurpleDeep))), contentAlignment = Alignment.Center) {
                        Text(head, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text((if (c.starred) "★ " else "") + c.name, color = Color.White, maxLines = 1); Text(c.number, color = PurpleLight, fontSize = 12.sp) }
                    IconButton(onClick = { onMessage(c.digits) }) { Text("💬") }
                    IconButton(onClick = { PhoneActions.call(ctx, c.number) }) { Icon(Icons.Default.Call, "Call", tint = Purple) }
                }
            }
        }
    }
}

/** S7R-d Messages: your SMS conversations (from S7R-d Link), shown and answered inside the launcher. */
@Composable
fun MessagesApp(initialTo: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val sims = rememberSims()
    var threads by remember { mutableStateOf<List<JSONObject>?>(null) }
    var open by remember { mutableStateOf<JSONObject?>(null) }
    var msgs by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var compose by remember { mutableStateOf(initialTo.isNotEmpty() || !Hub.companionHasSms(ctx)) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (Hub.companionHasSms(ctx)) Hub.request(ctx, JSONObject().put("t", "getThreads")) else threads = emptyList()
        Hub.events.collect { j ->
            when (j.optString("t")) {
                "threads" -> threads = j.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
                "messages" -> if (j.optString("thread") == open?.optString("id")) msgs = j.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
                "sms" -> {
                    val it = j.optJSONObject("item") ?: return@collect
                    if (it.optString("thread") == open?.optString("id")) msgs = msgs + it
                    Hub.request(ctx, JSONObject().put("t", "getThreads"))
                }
            }
        }
    }
    if (compose) { MessagePad(initialTo, onClose = { if (Hub.companionHasSms(ctx) && initialTo.isEmpty()) compose = false else onClose() }); return }
    val th = open
    if (th != null) {
        BackHandler { open = null; msgs = emptyList() }
        var text by remember { mutableStateOf("") }
        val listState = rememberLazyListState()
        LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1) }
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding().imePadding().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                TextButton(onClick = { open = null; msgs = emptyList() }) { Text("‹", color = Color.White, fontSize = 26.sp) }
                Column(Modifier.weight(1f)) {
                    Text(th.optString("name"), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(th.optString("address"), color = PurpleLight, fontSize = 12.sp)
                }
                IconButton(onClick = { PhoneActions.call(ctx, th.optString("address")) }) { Icon(Icons.Default.Call, "Call", tint = Purple) }
            }
            LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(msgs) { m ->
                    val mine = m.optString("type") == "out"
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Column(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                            .background(if (mine) Brush.linearGradient(listOf(Purple, PurpleDeep)) else Brush.linearGradient(listOf(Color(0x26FFFFFF), Color(0x1AFFFFFF)))).padding(10.dp)) {
                            Text(m.optString("body"), color = Color.White, fontSize = 15.sp)
                            Text(timeLabel(m.optLong("time")), color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                        }
                    }
                }
            }
            SimChips(sims)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                OutlinedTextField(text, { text = it }, placeholder = { Text("Message") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp), maxLines = 4)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(50.dp).clip(CircleShape).background(Purple).clickable(enabled = text.isNotBlank()) {
                    val j = JSONObject().put("t", "sendSms").put("to", th.optString("address")).put("text", text).put("thread", th.optString("id"))
                    PhoneActions.sim(ctx).takeIf { it > 0 }?.let { j.put("sim", it) }
                    Hub.request(ctx, j)
                    msgs = msgs + JSONObject().put("body", text).put("type", "out").put("time", System.currentTimeMillis())
                    text = ""
                }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White) }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Column(Modifier.weight(1f)) { Wordmark(size = 24); Text("Messages", color = PurpleLight, fontSize = 14.sp) }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        }
        OutlinedTextField(q, { q = it }, placeholder = { Text("Search conversations") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
        val list = threads
        Box(Modifier.weight(1f)) {
            when {
                list == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Purple)
                list.isEmpty() -> Text("No conversations yet.", color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 12.dp))
                else -> {
                    val shown = list.filter { q.isBlank() || it.optString("name").contains(q, true) || it.optString("snippet").contains(q, true) || it.optString("address").contains(q) }
                    LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 90.dp)) {
                        items(shown, key = { it.optString("id") }) { t ->
                            val unread = t.optInt("unread")
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                open = t; msgs = emptyList(); Hub.request(ctx, JSONObject().put("t", "getMessages").put("thread", t.optString("id")))
                            }.padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple, PurpleDeep))), contentAlignment = Alignment.Center) {
                                    Text(t.optString("name").take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.optString("name"), color = Color.White, fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                                    Text(t.optString("snippet"), color = Color.White.copy(alpha = if (unread > 0) 0.9f else 0.55f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(timeLabel(t.optLong("time")), color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                                    if (unread > 0) Box(Modifier.padding(top = 4.dp).clip(CircleShape).background(Purple).padding(horizontal = 7.dp, vertical = 1.dp)) { Text("$unread", color = Color.White, fontSize = 11.sp) }
                                }
                            }
                        }
                    }
                }
            }
            ExtendedFloatingActionButton(onClick = { compose = true }, containerColor = Purple, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("✎  New message", color = Color.White) }
        }
    }
}
