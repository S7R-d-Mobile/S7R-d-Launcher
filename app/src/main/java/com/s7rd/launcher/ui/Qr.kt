package com.s7rd.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.s7rd.launcher.Actions
import com.s7rd.launcher.PcLink

fun encodeQr(text: String): BitMatrix? = runCatching {
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H, EncodeHintType.MARGIN to 2))
}.getOrNull()

/** Scanner + maker. Scan uses Google's code scanner (no camera permission for this app). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrScreen(onClose: () -> Unit, onOpenLink: () -> Unit) {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<Barcode?>(null) }
    var kind by remember { mutableStateOf("Link") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val payload = when (kind) {
        "Phone" -> if (a.isBlank()) "" else "tel:" + a.filter { it.isDigit() || it == '+' }
        "Wi-Fi" -> if (a.isBlank()) "" else "WIFI:T:" + (if (b.isEmpty()) "nopass" else "WPA") + ";S:" + esc(a) + ";P:" + esc(b) + ";;"
        "Contact" -> if (a.isBlank()) "" else "MECARD:N:${esc(a)};TEL:${b};;"
        "WhatsApp" -> if (a.isBlank()) "" else "https://wa.me/" + a.filter { it.isDigit() }
        else -> a
    }
    val matrix = remember(payload) { if (payload.isBlank()) null else encodeQr(payload) }

    fun scan() {
        GmsBarcodeScanning.getClient(ctx, GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).enableAutoZoom().build())
            .startScan()
            .addOnSuccessListener { bc ->
                if (bc.rawValue?.let(PcLink::parseQr) != null) { onOpenLink(); Actions.toast(ctx, "That's an S7R-d PC code: opening Link to PC") }
                else result = bc
            }
            .addOnFailureListener { Actions.toast(ctx, "Scanner unavailable: ${it.message}") }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A0E2B), Ink))).systemBarsPadding().imePadding(),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Wordmark(size = 22); Text("QR codes", color = PurpleLight, fontSize = 14.sp) }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            }
        }
        item {
            S7rdCard("Scan") {
                Button(onClick = { scan() }, modifier = Modifier.fillMaxWidth()) { Text("Scan a QR or barcode") }
                result?.let { r -> ScanResult(r) }
            }
        }
        item {
            S7rdCard("Make an S7R-d QR") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Link", "Text", "Phone", "WhatsApp", "Wi-Fi", "Contact").forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k; a = ""; b = "" }, label = { Text(k) })
                    }
                }
                val (la, lb) = when (kind) {
                    "Wi-Fi" -> "Network name" to "Password (empty if open)"
                    "Contact" -> "Name" to "Phone number"
                    "Phone", "WhatsApp" -> "Phone number" to null
                    "Link" -> "https://…" to null
                    else -> "Text" to null
                }
                OutlinedTextField(a, { a = it }, label = { Text(la) }, modifier = Modifier.fillMaxWidth(), singleLine = kind != "Text")
                if (lb != null) OutlinedTextField(b, { b = it }, label = { Text(lb) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(12.dp))
                if (matrix != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { S7rdQr(matrix, Modifier.size(260.dp)) }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { shareQr(ctx, matrix, payload) }) { Text("Share") }
                        OutlinedButton(onClick = { Actions.toast(ctx, if (saveQr(ctx, matrix) != null) "Saved to Pictures/S7R-d" else "Couldn't save") }) { Text("Save to gallery") }
                    }
                }
            }
        }
    }
}

private fun esc(s: String): String { val bs = "\\"; return s.replace(bs, bs + bs).replace(";", bs + ";").replace(",", bs + ",").replace(":", bs + ":") }

@Composable
private fun ScanResult(r: Barcode) {
    val ctx = LocalContext.current
    val raw = r.rawValue.orEmpty()
    Spacer(Modifier.height(10.dp))
    Text(raw, color = Color.White, fontSize = 14.sp, maxLines = 6)
    Spacer(Modifier.height(6.dp))
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (r.valueType) {
            Barcode.TYPE_URL -> Button(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(r.url?.url ?: raw))) }) { Text("Open link") }
            Barcode.TYPE_PHONE -> Button(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + r.phone?.number))) }) { Text("Call") }
            Barcode.TYPE_SMS -> Button(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + r.sms?.phoneNumber)).putExtra("sms_body", r.sms?.message)) }) { Text("Message") }
            Barcode.TYPE_EMAIL -> Button(onClick = { Actions.startOrToast(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + r.email?.address))) }) { Text("Email") }
            Barcode.TYPE_WIFI -> {
                val w = r.wifi
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 30 && w?.ssid != null) {
                        val sug = WifiNetworkSuggestion.Builder().setSsid(w.ssid!!).apply {
                            if (!w.password.isNullOrEmpty()) setWpa2Passphrase(w.password!!)
                        }.build()
                        Actions.startOrToast(ctx, Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(sug)))
                    } else {
                        copy(ctx, w?.password.orEmpty()); Actions.toast(ctx, "Password copied. Pick ${w?.ssid} in Wi-Fi settings.")
                        Actions.startOrToast(ctx, Intent(Settings.ACTION_WIFI_SETTINGS))
                    }
                }) { Text("Join ${w?.ssid ?: "Wi-Fi"}") }
            }
            Barcode.TYPE_CONTACT_INFO -> Button(onClick = {
                val c = r.contactInfo
                Actions.startOrToast(ctx, Intent(Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI)
                    .putExtra(android.provider.ContactsContract.Intents.Insert.NAME, c?.name?.formattedName)
                    .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, c?.phones?.firstOrNull()?.number))
            }) { Text("Save contact") }
            else -> Button(onClick = { Actions.startOrToast(ctx, Actions.webSearch(raw)) }) { Text("Search web") }
        }
        OutlinedButton(onClick = { copy(ctx, raw); Actions.toast(ctx, "Copied") }) { Text("Copy") }
        OutlinedButton(onClick = { Actions.startOrToast(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, raw), "Share")) }) { Text("Share") }
    }
}

private fun copy(ctx: android.content.Context, t: String) =
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("QR", t))

/** QR drawn as rounded modules in the accent gradient with the S7R-d bolt in the middle. */
@Composable
fun S7rdQr(m: BitMatrix, modifier: Modifier = Modifier) {
    val accent = Purple; val light = PurpleLight
    Canvas(modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) { drawQr(this, m, accent, light) }
}

private fun drawQr(ds: androidx.compose.ui.graphics.drawscope.DrawScope, m: BitMatrix, accent: Color, light: Color) = with(ds) {
    val n = m.width; val cell = size.minDimension / n
    val brush = Brush.linearGradient(listOf(lerpC(accent, Color.Black, 0.35f), accent), Offset.Zero, Offset(size.width, size.height))
    val logo = n * 0.22f; val lo = (n - logo) / 2; val hi = lo + logo
    // Finder "eyes" (the three corner squares) are drawn solid so every scanner locks on.
    val q = 2 // MARGIN used when encoding
    val eyes = listOf(q to q, n - q - 7 to q, q to n - q - 7)
    fun inEye(x: Int, y: Int) = eyes.any { (ex, ey) -> x >= ex && x < ex + 7 && y >= ey && y < ey + 7 }
    for (y in 0 until n) for (x in 0 until n) {
        if (!m[x, y] || inEye(x, y)) continue
        if (x >= lo && x < hi && y >= lo && y < hi) continue // leave room for the logo (error correction H covers it)
        drawRoundRect(brush, Offset(x * cell + cell * 0.04f, y * cell + cell * 0.04f), Size(cell * 0.92f, cell * 0.92f), CornerRadius(cell * 0.3f))
    }
    eyes.forEach { (ex, ey) ->
        val o = Offset(ex * cell, ey * cell)
        drawRoundRect(brush, o + Offset(cell / 2, cell / 2), Size(cell * 6, cell * 6), CornerRadius(cell * 1.6f), style = androidx.compose.ui.graphics.drawscope.Stroke(cell))
        drawRoundRect(brush, o + Offset(cell * 2, cell * 2), Size(cell * 3, cell * 3), CornerRadius(cell * 0.9f))
    }
    val c = Offset(n * cell / 2, n * cell / 2); val r = logo * cell / 2
    drawCircle(Color(0xFF0B0811), r, c)
    val s = r / 30f
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(c.x + 4 * s, c.y - 24 * s); lineTo(c.x - 14 * s, c.y + 4 * s); lineTo(c.x - 2 * s, c.y + 4 * s); lineTo(c.x - 6 * s, c.y + 24 * s)
        lineTo(c.x + 15 * s, c.y - 6 * s); lineTo(c.x + 3 * s, c.y - 6 * s); lineTo(c.x + 9 * s, c.y - 24 * s); close()
    }
    drawPath(p, Brush.linearGradient(listOf(Color.White, light, accent), Offset(c.x, c.y - r), Offset(c.x, c.y + r)))
}

private fun lerpC(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

private fun renderBitmap(m: BitMatrix, px: Int = 1024): android.graphics.Bitmap {
    val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(bmp).drawColor(android.graphics.Color.WHITE)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp.asImageBitmap())
    canvas.translate(40f, 40f)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
        androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, canvas, Size(px - 80f, px - 80f),
    ) { drawQr(this, m, Purple, PurpleLight) }
    return bmp
}

private fun saveQr(ctx: android.content.Context, m: BitMatrix): Uri? = runCatching {
    if (Build.VERSION.SDK_INT < 29) return null
    val v = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "S7R-d-QR-${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/S7R-d")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
    ctx.contentResolver.openOutputStream(uri)!!.use { renderBitmap(m).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    uri
}.getOrNull()

private fun shareQr(ctx: android.content.Context, m: BitMatrix, text: String) {
    val uri = saveQr(ctx, m)
    val i = if (uri != null) Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    else Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    Actions.startOrToast(ctx, Intent.createChooser(i, "Share QR"))
}
