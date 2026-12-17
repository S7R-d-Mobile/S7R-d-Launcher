package com.s7rd.launcher.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.s7rd.launcher.Actions
import com.s7rd.launcher.Contact
import com.s7rd.launcher.Contacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun rememberContacts(): Pair<List<Contact>, () -> Unit> {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val list by produceState(emptyList<Contact>(), granted) { if (granted) value = withContext(Dispatchers.IO) { Contacts.load(ctx) } }
    return list to { if (!granted) perm.launch(Manifest.permission.READ_CONTACTS) }
}

@Composable
private fun PadHeader(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Wordmark(size = 22); Text(title, color = PurpleLight, fontSize = 14.sp) }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
    }
}

/** S7R-d phone pad: T9 contact search and calling. The call itself runs in the phone's own call screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerPad(initial: String = "", onClose: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var number by remember { mutableStateOf(initial) }
    val (contacts, askContacts) = rememberContacts()
    LaunchedEffect(Unit) { askContacts() }
    val matches = remember(number, contacts) { Contacts.match(contacts, number) }
    var pending by remember { mutableStateOf<String?>(null) }
    val callPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        pending?.let { n -> Actions.startOrToast(ctx, Intent(if (ok) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n)))) }
        pending = null
    }
    fun call(n: String) {
        if (n.isBlank()) return
        // No CALL_PHONE permission: hand the number to the phone app, which places the call.
        Actions.startOrToast(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))
    }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding().padding(16.dp),
    ) {
        PadHeader("Phone", onClose)
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            matches.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { number = c.digits }.padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(PurpleDeep), contentAlignment = Alignment.Center) {
                        Text(c.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.number, color = PurpleLight, fontSize = 12.sp)
                    }
                    IconButton(onClick = { call(c.number) }) { Icon(Icons.Default.Call, "Call ${c.name}", tint = Purple) }
                }
            }
            Text(
                number.ifEmpty { " " }, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )
        }
        val keys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (k, letters) ->
                    Column(
                        Modifier.padding(6.dp).size(76.dp).clip(CircleShape).background(Color(0x1FFFFFFF))
                            .combinedClickable(
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); number += k },
                                onLongClick = { if (k == "0") number += "+" else if (k == "1") Actions.startOrToast(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("voicemail:"))) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(k, color = Color.White, fontSize = 28.sp)
                        if (letters.isNotEmpty()) Text(letters, color = PurpleLight, fontSize = 9.sp, letterSpacing = 2.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onMessage(number) }, enabled = number.isNotEmpty()) { Text("💬 Message") }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF22C55E), Color(0xFF16A34A))))
                    .clickable { call(number) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Call, "Call", tint = Color.White, modifier = Modifier.size(32.dp)) }
            TextButton(onClick = { number = number.dropLast(1) }, enabled = number.isNotEmpty()) { Text("⌫ Delete") }
        }
    }
}

/** S7R-d message pad: write once, send by SMS (your messaging app opens ready to send) or WhatsApp. */
@Composable
fun MessagePad(initialNumber: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var to by remember { mutableStateOf(initialNumber) }
    var text by remember { mutableStateOf("") }
    val (contacts, askContacts) = rememberContacts()
    LaunchedEffect(Unit) { askContacts() }
    val matches = remember(to, contacts) { if (to.length >= 2) Contacts.search(contacts, to).filter { it.digits != to } else emptyList() }
    val quick = listOf("On my way 🚗", "Call you back soon", "Busy right now, text me", "Running 10 min late", "👍 OK")

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding().imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PadHeader("New message", onClose)
        OutlinedTextField(to, { to = it }, label = { Text("To (name or number)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text), shape = RoundedCornerShape(18.dp))
        matches.forEach { c ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { to = c.digits }.padding(8.dp)) {
                Text(c.name, color = Color.White, modifier = Modifier.weight(1f)); Text(c.number, color = PurpleLight, fontSize = 12.sp)
            }
        }
        OutlinedTextField(text, { text = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp), shape = RoundedCornerShape(18.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { q -> AssistChip(onClick = { text = q }, label = { Text(q) }) }
        }
        Spacer(Modifier.weight(1f))
        val num = to.filter { it.isDigit() || it == '+' }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(enabled = num.isNotEmpty(), modifier = Modifier.weight(1f), onClick = {
                Actions.startOrToast(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))).putExtra("sms_body", text))
            }) { Text("Send SMS") }
            Button(enabled = num.isNotEmpty(), modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)), onClick = {
                val e = Contacts.e164(ctx, num).removePrefix("+")
                Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$e?text=" + Uri.encode(text))), "WhatsApp isn't installed")
            }) { Text("WhatsApp") }
        }
        Text("SMS opens your messaging app with the text ready, then tap send. (Android only lets the default SMS app send directly.)",
            color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
    }
}
