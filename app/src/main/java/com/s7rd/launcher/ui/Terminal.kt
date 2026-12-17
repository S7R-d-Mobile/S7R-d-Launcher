package com.s7rd.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.Commands
import com.s7rd.launcher.Contacts
import com.s7rd.launcher.DeviceCare
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Terminal colour themes. */
class TermTheme(val name: String, val fg: Color, val dim: Color, val accent: Color, val out: Color, val bg: Color)
val TERM_THEMES = listOf(
    TermTheme("matrix", Color(0xFF39FF88), Color(0xFF1E9E58), Color(0xFF5CE1E6), Color(0xFFD7E3DA), Color(0xFA000000)),
    TermTheme("s7rd", Color(0xFFC084FC), Color(0xFF8B5CF6), Color(0xFFF0ABFC), Color(0xFFE9E3F5), Color(0xFA0B0612)),
    TermTheme("amber", Color(0xFFFFB000), Color(0xFFB37A00), Color(0xFFFFD580), Color(0xFFFFE9C2), Color(0xFA0A0600)),
    TermTheme("ice", Color(0xFF7DD3FC), Color(0xFF3B82F6), Color(0xFFA5F3FC), Color(0xFFE0F2FE), Color(0xFA020812)),
    TermTheme("mono", Color(0xFFF5F5F5), Color(0xFF9CA3AF), Color(0xFFFFFFFF), Color(0xFFE5E5E5), Color(0xFA000000)),
    TermTheme("dracula", Color(0xFF50FA7B), Color(0xFF6272A4), Color(0xFFFF79C6), Color(0xFFF8F8F2), Color(0xFA1E1F29)),
)
private val termTheme = mutableStateOf(TERM_THEMES[0])
private val termFont = mutableStateOf(12f)
private val TGreen get() = termTheme.value.fg
private val TDim get() = termTheme.value.dim
private val TCyan get() = termTheme.value.accent
private val TOut get() = termTheme.value.out

/** Turns ANSI colour codes (ls --color, pkg, git, python…) into real colours; drops cursor codes. */
private val ANSI_16 = listOf(
    Color(0xFF4B5563), Color(0xFFFF5F5F), Color(0xFF5FFF87), Color(0xFFFFD75F), Color(0xFF5FAFFF), Color(0xFFFF5FD7), Color(0xFF5FFFFF), Color(0xFFE5E5E5),
    Color(0xFF9CA3AF), Color(0xFFFF8787), Color(0xFF87FFAF), Color(0xFFFFFF87), Color(0xFF87CEFF), Color(0xFFFF87FF), Color(0xFF87FFFF), Color(0xFFFFFFFF),
)
private val ANSI_RE = Regex("\u001B\\[([0-9;?]*)([A-Za-z])|\u001B[()][A-Z0-9]|\u001B[=>]")
fun ansi(raw: String, base: Color): androidx.compose.ui.text.AnnotatedString {
    val text = raw.substringAfterLast('\r')
    if ('\u001B' !in text) return androidx.compose.ui.text.AnnotatedString(text)
    val b = androidx.compose.ui.text.AnnotatedString.Builder()
    var color: Color? = null; var bold = false; var last = 0
    fun push(seg: String) {
        if (seg.isEmpty()) return
        b.pushStyle(androidx.compose.ui.text.SpanStyle(color = color ?: base, fontWeight = if (bold) FontWeight.Bold else null)); b.append(seg); b.pop()
    }
    for (m in ANSI_RE.findAll(text)) {
        push(text.substring(last, m.range.first)); last = m.range.last + 1
        if (m.groupValues[2] != "m") continue
        val codes = m.groupValues[1].split(';').map { it.toIntOrNull() ?: 0 }.ifEmpty { listOf(0) }
        var i = 0
        while (i < codes.size) {
            when (val c = codes[i]) {
                0 -> { color = null; bold = false }
                1 -> bold = true
                22 -> bold = false
                in 30..37 -> color = ANSI_16[c - 30]
                in 90..97 -> color = ANSI_16[c - 90 + 8]
                39 -> color = null
                38 -> if (codes.getOrNull(i + 1) == 5) { val n = codes.getOrNull(i + 2) ?: 7; color = if (n < 16) ANSI_16[n] else Color.hsv((n * 37 % 360).toFloat(), 0.5f, 1f); i += 2 }
                    else if (codes.getOrNull(i + 1) == 2) { color = Color((codes.getOrNull(i + 2) ?: 255), (codes.getOrNull(i + 3) ?: 255), (codes.getOrNull(i + 4) ?: 255)); i += 4 }
            }
            i++
        }
    }
    push(text.substring(last))
    return b.toAnnotatedString()
}
private val TBg = Color(0xF2050807)
private val Mono get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = termFont.value.sp, color = TGreen, lineHeight = (termFont.value * 1.42f).sp)

/** Original S7R-d ASCII mark (a lightning bolt), not any distro's logo. */
private val BOLT = listOf(
    "     _____ ",
    "    /    / ",
    "   /    /  ",
    "  /    /__ ",
    " /____   / ",
    "     /  /  ",
    "    / /    ",
    "   //      ",
    "  /        ",
)

/** Terminal apps we know of, best first. Any other app with "terminal"/"shell" in its name also counts. */
private val TERMINAL_PKGS = listOf("com.termux", "com.offsec.nethunter.kex", "com.offsec.nethunter", "jackpal.androidterm", "com.termoneplus", "yarolegovich.materialterminal", "com.server.auditor.ssh.client", "org.connectbot", "juicessh.app", "com.sonelli.juicessh")

fun findTerminalApp(apps: List<AppEntry>): AppEntry? =
    TERMINAL_PKGS.firstNotNullOfOrNull { p -> apps.firstOrNull { it.packageName == p } }
        ?: apps.firstOrNull { val l = it.label.lowercase(); "terminal" in l || "termux" in l || l.endsWith("shell") }

private enum class K { Prompt, Out, Err, Info, Accent }
private data class TLine(val text: String, val kind: K)

private val BUILTINS = listOf("help", "clear", "history", "cd", "pwd", "exit", "neofetch", "apps", "open", "termux", "battery", "ip", "voice", "date", "whoami", "s7rd", "mode", "t", "phone", "theme", "font", "alias", "unalias", "save", "unsave", "shortcuts", "dev", "gh", "git", "rclone", "python", "node", "pip", "npm")
private val VERBS = listOf("open", "call", "message", "whatsapp", "torch", "alarm", "timer", "wifi", "bluetooth", "theme", "colour", "color", "look", "scan", "speed", "next", "search", "settings", "storage", "battery", "launcher")
private val BINS = listOf("ls", "cat", "echo", "ps", "top", "df", "du", "uname", "id", "getprop", "ping", "date", "uptime", "mkdir", "rm", "cp", "mv", "touch", "grep", "find", "head", "tail", "wc", "sort", "which", "env", "pm", "am", "settings", "dumpsys", "logcat", "toybox")

/** Termux-style full-screen terminal: real shell, extra-keys row, history, Tab completion. */
@Composable
fun TermHome(c: SkinCtx) {
    val ctx = LocalContext.current
    val commands = LocalCommands.current
    val scope = rememberCoroutineScope()
    val apps by c.vm.apps.collectAsStateWithLifecycle()
    val term = remember(apps) { findTerminalApp(apps) }
    val shell = remember { com.s7rd.launcher.S7rdShell(ctx) }
    val openTerm = {
        if (term != null) c.onLaunch(term)
        else com.s7rd.launcher.Actions.startOrToast(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://f-droid.org/packages/com.termux/")))
    }
    val log = remember { mutableStateListOf<TLine>() }
    val history = remember { mutableStateListOf<String>() }
    var hIndex by remember { mutableIntStateOf(-1) }
    var input by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val tprefs = remember { ctx.getSharedPreferences("terminal", android.content.Context.MODE_PRIVATE) }
    var mode by remember { mutableStateOf(tprefs.getString("mode", "auto")!!) }
    var tCwd by remember { mutableStateOf(com.s7rd.launcher.TermuxBridge.HOME) }
    var termuxReady by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        termuxReady = com.s7rd.launcher.TermuxBridge.installed(ctx) && com.s7rd.launcher.TermuxBridge.permitted(ctx); onPauseOrDispose { }
    }
    val useTermux = termuxReady && mode != "phone"
    LaunchedEffect(Unit) {
        termTheme.value = TERM_THEMES.firstOrNull { it.name == tprefs.getString("theme", "matrix") } ?: TERM_THEMES[0]
        termFont.value = tprefs.getFloat("font", 12f)
        if (history.isEmpty()) history.addAll(tprefs.getString("history", "")!!.split('\n').filter { it.isNotBlank() })
    }
    val aliases = remember { mutableStateMapOf<String, String>().apply {
        tprefs.getString("aliases", "ll=ls -la\nla=ls -a\nupdate=pkg update && pkg upgrade")!!.split('\n').forEach { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { put(it[0], it[1]) } }
    } }
    val shortcuts = remember { mutableStateListOf<String>().apply {
        addAll(tprefs.getString("shortcuts", "neofetch\nls -la\nclear\npkg update\nhtop\nip\nbattery")!!.split('\n').filter { it.isNotBlank() })
    } }
    fun saveAliases() = tprefs.edit().putString("aliases", aliases.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply()
    fun saveShortcuts() = tprefs.edit().putString("shortcuts", shortcuts.joinToString("\n")).apply()
    fun setTheme(t: TermTheme) { termTheme.value = t; tprefs.edit().putString("theme", t.name).apply() }
    fun setFont(f: Float) { termFont.value = f.coerceIn(8f, 22f); tprefs.edit().putFloat("font", termFont.value).apply() }
    var phonePrompt by remember { mutableStateOf(shell.prompt()) }
    val prompt = if (useTermux) "termux:" + (if (tCwd == com.s7rd.launcher.TermuxBridge.HOME) "~" else tCwd.replace(com.s7rd.launcher.TermuxBridge.HOME, "~")) else phonePrompt
    val listState = rememberLazyListState()
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val now by produceState(Date()) { while (true) { value = Date(); delay(15_000) } }

    fun out(t: String, k: K = K.Out) { t.split('\n').forEach { log += TLine(it, k) }; while (log.size > 1500) log.removeAt(0) }
    fun neofetch() {
        val mem = DeviceCare.memory(ctx); val sto = DeviceCare.storage()
        val info = listOf(
            "s7rd@phone" to "", "──────────" to "",
            "OS" to "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
            "Device" to "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
            "Shell" to "S7R-d sh · v1.8",
            "Memory" to "${DeviceCare.fmt(mem.usedBytes)} / ${DeviceCare.fmt(mem.totalBytes)}",
            "Disk" to "${DeviceCare.fmt(sto.usedBytes)} / ${DeviceCare.fmt(sto.totalBytes)}",
            "Battery" to "${c.battery}%${if (c.charging) " (charging)" else ""}",
            "Apps" to "${apps.size}",
        )
        for (i in 0 until maxOf(BOLT.size, info.size)) {
            val art = BOLT.getOrElse(i) { " ".repeat(11) }
            val (k, v) = info.getOrElse(i) { "" to "" }
            log += TLine(art + "  " + if (v.isEmpty()) k else "${k.padEnd(8)}$v", if (i < 2) K.Accent else K.Out)
        }
    }
    LaunchedEffect(Unit) {
        if (log.isEmpty()) {
            out("Welcome to S7R-d shell · Built Different", K.Accent)
            out("")
            neofetch()
            out("")
            out("Real phone shell (no root). Try:  ls /system/bin · getprop ro.product.model · ps -A · ping -c 3 1.1.1.1", K.Info)
            out(
                if (com.s7rd.launcher.TermuxBridge.installed(ctx) && com.s7rd.launcher.TermuxBridge.permitted(ctx)) "Termux linked ✓ — all Termux commands run right here (pkg, python, git…). 'mode phone' to switch."
                else "Want every Termux command here (pkg install python, git, nmap…)? Type  termux setup  once.", K.Info)
            out("Type  help  for all commands.", K.Info)
        }
    }
    LaunchedEffect(log.size) { if (log.isNotEmpty()) listState.scrollToItem(log.size) }

    fun completions(t: String): List<String> {
        val parts = t.split(' ')
        return if (parts.size <= 1) (BUILTINS + VERBS + BINS).distinct().filter { it.startsWith(t) }.sorted()
        else if (parts[0] == "open") apps.map { it.label.lowercase().replace(' ', '_') }.filter { it.startsWith(parts.drop(1).joinToString(" ")) }
            .map { "open $it" }
        else {
            val last = parts.last(); val dirPart = last.substringBeforeLast('/', ""); val namePart = last.substringAfterLast('/')
            val dir = if (dirPart.isEmpty() && !last.startsWith("/")) shell.cwd else java.io.File(if (last.startsWith("/")) "/$dirPart".replace("//", "/") else java.io.File(shell.cwd, dirPart).path)
            (dir.list()?.toList() ?: emptyList()).filter { it.startsWith(namePart) }.sorted().map { n ->
                (parts.dropLast(1) + ((if (dirPart.isNotEmpty() || last.startsWith("/")) "$dirPart/" else "") + n + if (java.io.File(dir, n).isDirectory) "/" else "")).joinToString(" ")
            }
        }
    }
    fun tab() {
        val t = input.text; val m = completions(t)
        when {
            m.size == 1 -> { val v = m[0] + if (m[0].endsWith("/")) "" else " "; input = androidx.compose.ui.text.input.TextFieldValue(v, androidx.compose.ui.text.TextRange(v.length)) }
            m.size > 1 -> {
                val common = m.reduce { a, b -> a.commonPrefixWith(b) }
                out("$prompt \$ $t", K.Prompt); out(m.joinToString("  ") { it.substringAfterLast(' ') }.take(1200))
                if (common.length > t.length) input = androidx.compose.ui.text.input.TextFieldValue(common, androidx.compose.ui.text.TextRange(common.length))
            }
        }
    }
    fun interrupt() { if (job != null) { shell.interrupt(); job?.cancel(); job = null; out("^C", K.Err) } else { out("$prompt \$ ${input.text}^C", K.Prompt); input = androidx.compose.ui.text.input.TextFieldValue("") } }

    // Shell runs on IO; lines are posted back to the log in order.
    fun runShell(t: String) {
        job = scope.launch {
            val code = shell.run(t) { l -> scope.launch { out(l) } }
            if (code != 0 && code != 143) out("[exit $code]", K.Err)
            job = null
        }
    }

    fun termuxSetup() {
        val tb = com.s7rd.launcher.TermuxBridge
        if (!tb.installed(ctx)) { out("Step 1: install Termux (free, F-Droid). Opening the download…", K.Info); openTerm(); return }
        if (!tb.permitted(ctx)) {
            out("Step 1: tap Allow for \"Run commands in Termux environment\".", K.Info)
            (ctx as? android.app.Activity)?.requestPermissions(arrayOf(tb.PERMISSION), 77)
        }
        ctx.getSystemService(android.content.ClipboardManager::class.java)
            .setPrimaryClip(android.content.ClipData.newPlainText("S7R-d setup", tb.SETUP))
        out("Step 2: Termux will open. Long-press › Paste, then press Enter (setup command is copied):", K.Info)
        out("  " + tb.SETUP, K.Accent)
        out("Step 3: come back here. The prompt shows  termux:~ \$  when the link works.", K.Info)
        out("", K.Info)
        scope.launch { delay(1200); openTerm() }
    }

    fun runTermux(raw: String) {
        val tb = com.s7rd.launcher.TermuxBridge
        if ("allow-external-apps" in raw || "termux.properties" in raw) {
            out("This line must be run inside the Termux app itself. Copied it — opening Termux: paste, Enter, then Exit Termux.", K.Info)
            ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("S7R-d setup", tb.SETUP))
            scope.launch { delay(1200); openTerm() }
            return
        }
        if (!tb.installed(ctx) || !tb.permitted(ctx)) { out("Termux link not set up. Type:  termux setup", K.Err); return }
        // apt/pkg can't ask "Y/n?" here, so answer yes automatically.
        val cmd = Regex("^(pkg|apt|apt-get)\\s+(install|upgrade|remove|uninstall|reinstall)\\b(?!.*\\s-y\\b)").replace(raw.trim()) { "${it.value} -y" }
        if (tb.isInteractive(cmd)) {
            out("→ opening in a Termux window (full-screen program)", K.Info)
            tb.runInWindow(ctx, cmd, tCwd)?.let { out("termux: $it", K.Err) }
            return
        }
        val long = Regex("^(pkg|apt|apt-get|pip3?|npm|git|cargo|go|make|curl|wget)\\b").containsMatchIn(cmd)
        out("… running in Termux" + if (long) " (installs can take a few minutes)" else "", K.Info)
        job = scope.launch {
            val r = tb.run(ctx, cmd, tCwd, if (long) 15 * 60_000L else 120_000L)
            if (r.stdout.isNotEmpty()) out(r.stdout.trimEnd().take(60_000))
            if (r.stderr.isNotBlank()) out(r.stderr.trimEnd().take(20_000), K.Err)
            r.error?.let { e ->
                if ("allow-external-apps" in e) {
                    out("Termux link is off. One step left: paste the copied line INSIDE the Termux app and press Enter, then Exit Termux and come back.", K.Err)
                    out("  " + tb.SETUP, K.Accent)
                    ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("S7R-d setup", tb.SETUP))
                    scope.launch { delay(1500); openTerm() }
                } else out("termux: $e", K.Err)
            }
            if (r.exitCode != null && r.exitCode != 0) out("[exit ${r.exitCode}]", K.Err)
            job = null
        }
    }

    fun execExpanded(t: String) {
        val first = t.substringBefore(' ').lowercase(); val rest = t.substringAfter(' ', "").trim()
        when (first) {
            "theme" -> if (rest.isEmpty()) out("themes: " + TERM_THEMES.joinToString("  ") { (if (it == termTheme.value) "*" else "") + it.name } + "   (theme <name>)", K.Info)
                else TERM_THEMES.firstOrNull { it.name == rest.lowercase() }?.let { setTheme(it); out("theme: ${it.name}", K.Info) } ?: out("no theme '$rest'", K.Err)
            "font" -> { when (rest) { "+", "up" -> setFont(termFont.value + 1); "-", "down" -> setFont(termFont.value - 1); else -> rest.toFloatOrNull()?.let { setFont(it) } }; out("font: ${termFont.value.toInt()}  (font +, font -, font 14 · or pinch)", K.Info) }
            "alias" -> when {
                rest.isEmpty() -> out(aliases.entries.sortedBy { it.key }.joinToString("\n") { "alias ${it.key}='${it.value}'" }.ifEmpty { "(no aliases)" })
                '=' in rest -> { val (k, v) = rest.split('=', limit = 2); aliases[k.trim()] = v.trim().trim('\'', '"'); saveAliases(); out("alias ${k.trim()} saved", K.Info) }
                else -> out(aliases[rest]?.let { "alias $rest='$it'" } ?: "alias: $rest not found", K.Info)
            }
            "unalias" -> { if (aliases.remove(rest) != null) { saveAliases(); out("removed $rest", K.Info) } else out("unalias: $rest not found", K.Err) }
            "save" -> if (rest.isNotEmpty()) { if (rest !in shortcuts) shortcuts += rest; saveShortcuts(); out("shortcut saved: $rest", K.Info) } else out("usage: save <command>   (adds a one-tap button)", K.Info)
            "unsave" -> { val r = rest.toIntOrNull()?.let { shortcuts.getOrNull(it - 1) } ?: rest; if (shortcuts.remove(r)) { saveShortcuts(); out("removed: $r", K.Info) } else out("unsave: '$rest' not found", K.Err) }
            "shortcuts" -> out(shortcuts.mapIndexed { i, x -> "${(i + 1).toString().padStart(3)}  $x" }.joinToString("\n").ifEmpty { "(none) — save <command>" })
            "help" -> out(
                "S7R-d shell built-ins:\n" +
                    "  help · clear · history · cd <dir> · pwd · exit (back to S7R-d look)\n" +
                    "  neofetch · apps · open <app> · termux · battery · ip · date · voice\n" +
                    "Dev & cloud: dev (help) · dev setup · gh … · git … · rclone … · ssh …\n" +
                    "Style: theme <matrix|s7rd|amber|ice|mono|dracula> · font +|-|14 · pinch to zoom\n" +
                    "Shortcuts: save <cmd> · unsave <cmd|n> · shortcuts · alias ll='ls -la' · unalias ll\n" +
                    "Termux: termux setup (one time) · mode termux|phone|auto · t <cmd> (Termux) · phone <cmd> (phone shell)\n" +
                    "  After setup every Termux command works here: pkg install python git nmap · python app.py · git clone…\n" +
                    "Launcher commands: torch on|off · call <name> · whatsapp <name> · alarm 7 am · timer 5 min\n" +
                    "  wifi · bluetooth · theme <name> · colour green · iphone look · speed up · scan qr · next wallpaper\n" +
                    "Anything else runs in the phone's shell (/system/bin/sh): ls, cat, ps, df, getprop, ping, uname…\n" +
                    "Keys: TAB completes · ↑↓ history · CTRL+C stops · CTRL+L clears",
                K.Info,
            )
            "clear", "cls" -> log.clear()
            "history" -> history.forEachIndexed { i, h -> out("${(i + 1).toString().padStart(4)}  $h") }
            "cd" -> if (useTermux) {
                job = scope.launch {
                    val r = com.s7rd.launcher.TermuxBridge.run(ctx, "cd ${rest.ifEmpty { "~" }} && pwd", tCwd, 20_000)
                    val d = r.stdout.trim().lines().lastOrNull().orEmpty()
                    if (r.error == null && d.startsWith("/")) tCwd = d else out(r.stderr.ifBlank { r.error ?: "cd: failed" }.trim(), K.Err)
                    job = null
                }
            } else { shell.cd(rest.ifEmpty { null })?.let { out(it, K.Err) }; phonePrompt = shell.prompt() }
            "mode" -> {
                when (rest) { "termux", "phone", "auto" -> { mode = rest; tprefs.edit().putString("mode", rest).apply() } }
                out("mode: ${if (useTermux || (rest != "phone" && termuxReady)) "termux" else "phone"}" + (if (!termuxReady) "  (Termux link not set up — type: termux setup)" else ""), K.Info)
            }
            "pwd" -> out(if (useTermux) tCwd else shell.cwd.absolutePath)
            "exit", "logout" -> c.vm.updateSettings { it.copy(skin = com.s7rd.launcher.Skin.S7rd) }
            "neofetch" -> neofetch()
            "apps" -> out(apps.joinToString("\n") { "  ${it.label.lowercase().replace(' ', '_').padEnd(22)} ${it.packageName}" }.ifEmpty { "(no apps)" })
            "termux" -> when {
                rest == "setup" -> termuxSetup()
                rest.isNotEmpty() -> runTermux(rest)
                else -> { out(if (term != null) "→ opening ${term.label}" else "Termux not installed → opening the free download (F-Droid)", K.Info); openTerm() }
            }
            "dev" -> when (rest) {
                "setup", "install" -> if (com.s7rd.launcher.TermuxBridge.installed(ctx) && com.s7rd.launcher.TermuxBridge.permitted(ctx)) {
                    out("Installing git, gh, ssh, python, node, rclone in a Termux window (takes a few minutes)…", K.Info)
                    com.s7rd.launcher.TermuxBridge.runInWindow(ctx, com.s7rd.launcher.TermuxBridge.DEV_SETUP)?.let { out("termux: $it", K.Err) }
                } else out("First link Termux: type  termux setup", K.Err)
                else -> out(
                    "Developer & cloud (via Termux):\n" +
                        "  dev setup                 install git, gh, ssh, python, node, rclone (one time)\n" +
                        "  gh auth login             sign in to GitHub (opens Termux)\n" +
                        "  gh repo list · gh repo clone <user/repo> · git status · git pull · git push\n" +
                        "  rclone config             add Google Drive / OneDrive / Dropbox / S3 (opens Termux)\n" +
                        "  rclone ls gdrive:  · rclone copy file.txt gdrive:backup/\n" +
                        "  ssh user@host             remote servers (opens Termux)\n" +
                        "  python app.py · node app.js · pip install <pkg> · npm i <pkg>",
                    K.Info,
                )
            }
            "t" -> if (rest.isNotEmpty()) runTermux(rest) else out("usage: t <command>   (runs in Termux)", K.Info)
            "phone" -> if (rest.isNotEmpty()) runShell(rest) else out("usage: phone <command>   (runs in the phone shell)", K.Info)
            "bash", "zsh" -> { out(if (term != null) "→ opening ${term.label}" else "Termux not installed → opening the free download (F-Droid)", K.Info); openTerm() }
            "battery" -> out("${c.battery}%${if (c.charging) " · charging" else " · on battery"}")
            "ip" -> if (rest.isEmpty()) out(runCatching {
                java.net.NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { n -> n.inetAddresses.toList().map { "${n.name.padEnd(8)} ${it.hostAddress?.substringBefore('%')}" } }.joinToString("\n")
            }.getOrDefault("").ifEmpty { "no network" }) else runShell(t)
            "voice" -> commands.voice()
            "whoami" -> out("s7rd")
            else -> {
                val bare = t.removePrefix("sudo ").removePrefix("s7rd ").removePrefix("./").trim()
                val launcherCmd = if (first in VERBS || first == "s7rd" || first == "./" || t.startsWith("./")) com.s7rd.launcher.Commands.parse(ctx, bare, apps) { Contacts.load(ctx) }
                    ?: apps.firstOrNull { it.label.equals(bare.replace('_', ' '), true) }?.let { com.s7rd.launcher.Command.OpenApp(it) }
                    else null
                val calc = com.s7rd.launcher.Calc.eval(t)
                when {
                    calc != null -> out(com.s7rd.launcher.fmtNum(calc))
                    launcherCmd != null -> { out("[ok] ${launcherCmd.label}", K.Info); commands.run(launcherCmd) }
                    t.startsWith("sudo ") || first == "su" -> out("s7rd: no root here (and none needed for this shell).", K.Err)
                    useTermux -> runTermux(t)
                    first in setOf("pkg", "apt", "pip", "pip3", "python", "python3", "git", "gh", "rclone", "dev", "node", "npm", "nmap", "curl", "wget", "ssh", "vim", "nano", "gcc", "clang", "php", "ruby", "go") && !java.io.File("/system/bin/$first").exists() ->
                        out("$first is a Termux package. Type  termux setup  once, then commands run in Termux automatically.", K.Err)
                    else -> runShell(t)
                }
            }
        }
    }

    fun exec(raw: String) {
        val t = raw.trim()
        out("$prompt \$ $raw", K.Prompt)
        if (t.isEmpty()) return
        if (history.lastOrNull() != t) { history += t; while (history.size > 300) history.removeAt(0); tprefs.edit().putString("history", history.takeLast(300).joinToString("\n")).apply() }
        hIndex = -1
        val w0 = t.substringBefore(' ')
        if (w0 in aliases && w0 != "alias") { val ex = aliases[w0]!! + t.removePrefix(w0); return execExpanded(ex) }
        execExpanded(t)
    }

    // Keyboard open: push the prompt, shortcuts and extra keys up above it (like Termux) and jump to the bottom.
    val imeBottom = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    LaunchedEffect(imeBottom) { if (imeBottom > 0) listState.scrollToItem(log.size) }
    Column(Modifier.fillMaxSize().imePadding().padding(vertical = 4.dp).background(termTheme.value.bg)) {
        // Slim status line
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("S7R-d sh", style = Mono.copy(color = TCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp))
            Text("  ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)}  ${c.battery}%", style = Mono.copy(color = TDim, fontSize = 11.sp), modifier = Modifier.weight(1f))
            Text("◐  ", style = Mono.copy(color = TCyan, fontSize = 13.sp),
                modifier = Modifier.clickable { setTheme(TERM_THEMES[(TERM_THEMES.indexOf(termTheme.value) + 1) % TERM_THEMES.size]) })
            Text(if (useTermux) "⚙ termux  " else "⚙ phone  ", style = Mono.copy(color = if (useTermux) TGreen else TDim, fontSize = 11.sp),
                modifier = Modifier.clickable { val m = if (useTermux) "phone" else "termux"; exec("mode $m") })
            if (job != null) Text("● running  ", style = Mono.copy(color = Color(0xFFFFBD2E), fontSize = 11.sp))
            Text(
                if (term != null) "▶ ${term.label}" else "▶ get Termux",
                style = Mono.copy(color = TGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, TDim, RoundedCornerShape(4.dp)).clickable { openTerm() }.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                // Two-finger pinch changes font size; one-finger scroll is left to the list.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var acc = 1f
                    do {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2) {
                            acc *= ev.calculateZoom()
                            if (acc > 1.12f || acc < 0.89f) { setFont(termFont.value + if (acc > 1f) 1 else -1); acc = 1f }
                            ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            },
        ) { androidx.compose.foundation.text.selection.SelectionContainer {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 6.dp)
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { runCatching { focus.requestFocus() } },
                state = listState,
            ) {
                items(log.size) { i ->
                    val l = log[i]
                    Text(
                        ansi(l.text.ifEmpty { " " }, when (l.kind) { K.Prompt -> TGreen; K.Out -> TOut; K.Err -> Color(0xFFFF6B6B); K.Info -> TDim; K.Accent -> TCyan }),
                        style = Mono.copy(color = when (l.kind) { K.Prompt -> TGreen; K.Out -> TOut; K.Err -> Color(0xFFFF6B6B); K.Info -> TDim; K.Accent -> TCyan }),
                        softWrap = true,
                    )
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$prompt \$ ", style = Mono.copy(color = TCyan, fontWeight = FontWeight.Bold))
                        BasicTextField(
                            value = input,
                            onValueChange = { v ->
                                if (ctrl && v.text.length == input.text.length + 1) {
                                    ctrl = false
                                    when (v.text.getOrNull(v.selection.start - 1)?.lowercaseChar()) {
                                        'c' -> interrupt(); 'l' -> log.clear(); 'd' -> c.vm.updateSettings { it.copy(skin = com.s7rd.launcher.Skin.S7rd) }
                                        'u' -> input = androidx.compose.ui.text.input.TextFieldValue("")
                                    }
                                } else input = v
                            },
                            singleLine = true,
                            textStyle = Mono.copy(color = TGreen),
                            cursorBrush = SolidColor(TGreen),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii),
                            keyboardActions = KeyboardActions(onSend = { val t = input.text; input = androidx.compose.ui.text.input.TextFieldValue(""); exec(t) }),
                            modifier = Modifier.weight(1f).focusRequester(focus),
                        )
                    }
                }
            }
        } }
        // One-tap saved commands (long-press to remove)
        androidx.compose.foundation.lazy.LazyRow(
            Modifier.fillMaxWidth().background(termTheme.value.bg).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(shortcuts.size) { i ->
                val cmd = shortcuts[i]
                Text(
                    cmd, style = Mono.copy(color = TGreen, fontSize = 12.sp),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, TDim, RoundedCornerShape(12.dp))
                        .pointerInput(cmd) { detectTapGestures(onTap = { exec(cmd) }, onLongPress = { shortcuts.remove(cmd); saveShortcuts(); out("removed shortcut: $cmd", K.Info) }) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            item {
                Text("＋ save", style = Mono.copy(color = TDim, fontSize = 12.sp),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, TDim.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable { val last = input.text.ifBlank { history.lastOrNull().orEmpty() }; if (last.isNotBlank()) exec("save $last") else out("type a command first, then tap ＋ save", K.Info) }
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        // Termux-style extra keys
        @Composable fun RowScope.key(label: String, on: Boolean = false, w: Float = 1f, act: () -> Unit) {
            Box(
                Modifier.weight(w).height(38.dp).clickable { act() }.background(if (on) TGreen.copy(alpha = 0.25f) else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = Mono.copy(color = if (on) TGreen else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)) }
        }
        fun ins(s: String) { val t = input.text; val p = input.selection.start; input = androidx.compose.ui.text.input.TextFieldValue(t.substring(0, p) + s + t.substring(p), androidx.compose.ui.text.TextRange(p + s.length)) }
        fun move(to: Int) { input = input.copy(selection = androidx.compose.ui.text.TextRange(to.coerceIn(0, input.text.length))) }
        fun hist(d: Int) {
            if (history.isEmpty()) return
            hIndex = if (hIndex == -1) (if (d < 0) history.size - 1 else -1) else (hIndex + d).let { if (it >= history.size) -1 else it.coerceAtLeast(0) }
            val v = if (hIndex == -1) "" else history[hIndex]
            input = androidx.compose.ui.text.input.TextFieldValue(v, androidx.compose.ui.text.TextRange(v.length))
        }
        Column(Modifier.fillMaxWidth().background(Color(0xFF0B0B0B))) {
            Row(Modifier.fillMaxWidth()) {
                key("ESC") { input = androidx.compose.ui.text.input.TextFieldValue("") }
                key("/") { ins("/") }; key("-") { ins("-") }
                key("HOME") { move(0) }; key("↑") { hist(-1) }; key("END") { move(input.text.length) }
                key("PGUP") { scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex - 15).coerceAtLeast(0)) } }
            }
            Row(Modifier.fillMaxWidth()) {
                key("TAB") { tab() }; key("CTRL", ctrl) { ctrl = !ctrl }; key("ALT", alt) { alt = !alt }
                key("←") { move(input.selection.start - 1) }; key("↓") { hist(1) }; key("→") { move(input.selection.start + 1) }
                key("|") { ins("|") }
            }
        }
    }
}
