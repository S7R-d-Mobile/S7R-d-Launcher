package com.s7rd.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings as SysSettings

/** What a typed or spoken command should do. */
sealed class Command(val label: String) {
    class OpenApp(val app: AppEntry) : Command("Open ${app.label}")
    class Call(val who: String, val number: String) : Command("Call $who")
    class Message(val who: String, val number: String) : Command("Message $who")
    class WhatsApp(val who: String, val number: String) : Command("WhatsApp $who")
    class Web(val q: String) : Command("Search the web for \"$q\"")
    class Torch(val on: Boolean?) : Command("Torch ${if (on == false) "off" else "on"}")
    class Alarm(val h: Int, val m: Int) : Command("Set alarm for %d:%02d".format(h, m))
    class Timer(val seconds: Int) : Command("Timer for ${if (seconds >= 60) "${seconds / 60} min" else "$seconds s"}")
    class System(val intent: Intent, l: String) : Command(l)
    class Tool(val name: String, l: String) : Command(l)
    class Theme(val t: ThemePreset) : Command("Theme: ${t.name}")
    class Accent(val a: AccentColor) : Command("Colour: ${a.label}")
    class Skin(val k: com.s7rd.launcher.Skin) : Command("Look: ${k.label}")
    object NextWallpaper : Command("Next wallpaper")
    object SpeedUp : Command("Speed up phone")
    class Calc(val expr: String, val value: Double) : Command("$expr = ${fmtNum(value)}")
}

fun fmtNum(v: Double) = if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else "%.6f".format(v).trimEnd('0').trimEnd('.')

/**
 * English plus common Roman Urdu / Hindi words ("kholo", "karo", "lagao", "band").
 * Returns null when the text isn't a command (then search treats it as normal search).
 */
object Commands {
    private val OPEN = Regex("^(open|launch|start|run|kholo|khol|खोलो|चलाओ)\\s+(.+)$|^(.+)\\s+(kholo|khol do|open karo|खोलो)$")
    private val CALL = Regex("^(call|phone|ring|dial|call karo)\\s+(.+)$|^(.+)\\s+(ko call karo|ko call|को कॉल करो|ko phone karo)$")
    private val MSG = Regex("^(message|text|sms|msg)\\s+(.+)$|^(.+)\\s+(ko message karo|ko msg karo)$")
    private val WA = Regex("^(whatsapp|wa)\\s+(.+)$")
    private val SEARCH = Regex("^(search|google|find|look up|dhundo)\\s+(.+)$")
    private val ALARM = Regex("(alarm|wake me)\\D*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?")
    private val TIMER = Regex("timer\\D*(\\d+)\\s*(sec|second|seconds|s|min|minute|minutes|m|hour|hours|h)?")

    fun parse(ctx: Context, raw: String, apps: List<AppEntry>, contacts: () -> List<Contact> = { emptyList() }): Command? {
        val t = raw.trim().lowercase().removePrefix(">").trim().removeSuffix(".")
        if (t.isEmpty()) return null
        Calc.eval(t)?.let { return Command.Calc(raw.trim(), it) }
        fun app(name: String) = apps.firstOrNull { it.label.equals(name, true) } ?: apps.firstOrNull { it.label.lowercase().startsWith(name) }
            ?: apps.firstOrNull { name in it.label.lowercase() }
        fun person(name: String): Pair<String, String>? {
            val digits = name.filter { it.isDigit() || it == '+' }
            if (digits.count { it.isDigit() } >= 3) return name to digits
            val c = contacts().firstOrNull { it.name.equals(name, true) } ?: contacts().firstOrNull { it.name.lowercase().startsWith(name) }
                ?: contacts().firstOrNull { name in it.name.lowercase() }
            return c?.let { it.name to it.digits }
        }
        OPEN.find(t)?.let { m -> val n = (m.groupValues[2].ifEmpty { m.groupValues[3] }).trim(); app(n)?.let { return Command.OpenApp(it) } }
        CALL.find(t)?.let { m -> val n = (m.groupValues[2].ifEmpty { m.groupValues[3] }).trim(); person(n)?.let { return Command.Call(it.first, it.second) } }
        MSG.find(t)?.let { m -> val n = (m.groupValues[2].ifEmpty { m.groupValues[3] }).trim(); person(n)?.let { return Command.Message(it.first, it.second) } }
        WA.find(t)?.let { m -> person(m.groupValues[2].trim())?.let { return Command.WhatsApp(it.first, it.second) } }
        SEARCH.find(t)?.let { return Command.Web(it.groupValues[2]) }
        ALARM.find(t)?.let { m ->
            var h = m.groupValues[2].toInt(); val mm = m.groupValues[3].toIntOrNull() ?: 0; val ap = m.groupValues[4]
            if (ap.startsWith("p") && h < 12) h += 12; if (ap.startsWith("a") && h == 12) h = 0
            if (h in 0..23 && mm in 0..59) return Command.Alarm(h, mm)
        }
        TIMER.find(t)?.let { m ->
            val n = m.groupValues[1].toInt(); val u = m.groupValues[2]
            return Command.Timer(when { u.startsWith("h") -> n * 3600; u.startsWith("s") -> n; else -> n * 60 })
        }
        val words = t.split(Regex("\\s+")).toSet()
        when {
            "torch" in t || "flashlight" in t || "टॉर्च" in t -> return Command.Torch(!(words.contains("off") || "band" in words || "बंद" in t))
            "wallpaper" in t && ("next" in t || "change" in t || "badlo" in t) -> return Command.NextWallpaper
            "network" in t || "speed test" in t || "internet" in t -> return Command.Tool("network", "Network")
            "player" in t || "music" in t || "video" in t || "gaana" in t -> return Command.Tool("player", "Player")
            "activity" in t || "history" in t -> return Command.Tool("activity", "My activity")
            "speed up" in t || "boost" in t || "clean" in t || "safai" in t -> return Command.SpeedUp
            "wifi" in t || "wi-fi" in t -> return Command.System(Intent(SysSettings.ACTION_WIFI_SETTINGS), "Wi-Fi settings")
            "bluetooth" in t -> return Command.System(Intent(SysSettings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth settings")
            "battery" in t -> return Command.System(Actions.batterySettings(), "Battery")
            "storage" in t -> return Command.System(Actions.storageSettings(), "Storage")
            "navigation" in t -> return Command.Tool("navigation", "Navigation settings")
            ("phone settings" in t) || t == "settings" -> return Command.System(Intent(SysSettings.ACTION_SETTINGS), "Phone settings")
            "launcher settings" in t || "s7r-d settings" in t || "s7rd settings" in t -> return Command.Tool("settings", "S7R-d settings")
            "scan" in t || words.contains("qr") -> return Command.Tool("qr", "QR scanner")
            "dial" in t || "phone pad" in t || "keypad" in t -> return Command.Tool("dialer", "Phone pad")
            "chats" in t || "inbox" in t || "whatsapp messages" in t || "messages" == t -> return Command.Tool("chats", "Open Chats")
            "new message" in t -> return Command.Tool("messages", "New message")
            "my pc" in t || "link pc" in t || words.contains("pc") -> return Command.Tool("link", "Link to PC")
            "alarms" in t || words.contains("clock") -> return Command.System(Intent(AlarmClock.ACTION_SHOW_ALARMS), "Alarms")
            "volume" in t -> return Command.System(Intent(SysSettings.ACTION_SOUND_SETTINGS), "Sound settings")
        }
        if ("theme" in words) THEMES.firstOrNull { it.name.lowercase().split(' ').any { w -> w in words } }?.let { return Command.Theme(it) }
        if ("colour" in words || "color" in words || "rang" in words) AccentColor.entries.firstOrNull { it.label.lowercase() in words }?.let { return Command.Accent(it) }
        if (t == "terminal" || t == "linux") return Command.Skin(Skin.Term)
        if ("look" in words || "style" in words || "mode" in words) {
            when {
                "iphone" in t || "ios" in t -> return Command.Skin(Skin.Glass)
                "linux" in t || "kali" in t || "terminal" in t || "hacker" in t -> return Command.Skin(Skin.Term)
                "windows" in t || "desktop" in t || "pc" in words -> return Command.Skin(Skin.Desk)
                "android" in t || "pixel" in t -> return Command.Skin(Skin.Pure)
                "s7r" in t || "default" in t -> return Command.Skin(Skin.S7rd)
            }
        }
        return null
    }

    /** Runs a command. [host] supplies the launcher's own screens and app launching (which respects App lock). */
    fun run(ctx: Context, c: Command, host: Host) {
        when (c) {
            is Command.OpenApp -> host.launch(c.app)
            is Command.Call -> host.call(c.number)
            is Command.Message -> host.message(c.number)
            is Command.WhatsApp -> Actions.startOrToast(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + Contacts.e164(ctx, c.number).removePrefix("+"))), "WhatsApp isn't installed")
            is Command.Web -> Actions.startOrToast(ctx, Actions.webSearch(c.q))
            is Command.Torch -> Torch.toggle(ctx)
            is Command.Alarm -> Actions.startOrToast(ctx, Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, c.h).putExtra(AlarmClock.EXTRA_MINUTES, c.m).putExtra(AlarmClock.EXTRA_MESSAGE, "S7R-d"))
            is Command.Timer -> Actions.startOrToast(ctx, Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, c.seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, false))
            is Command.System -> Actions.startOrToast(ctx, c.intent)
            is Command.Tool -> if (c.name == "navigation") openSystemNavigation(ctx) else host.tool(c.name)
            is Command.Theme -> host.vm.applyTheme(c.t)
            is Command.Accent -> host.vm.updateSettings { it.copy(accent = c.a) }
            is Command.Skin -> host.vm.updateSettings { it.withSkin(c.k) }
            Command.NextWallpaper -> WallpaperChanger.nextAsync(ctx)
            Command.SpeedUp -> host.tool("care")
            is Command.Calc -> {
                ctx.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Result", fmtNum(c.value)))
                Actions.toast(ctx, "${fmtNum(c.value)} copied")
            }
        }
    }

    interface Host {
        val vm: LauncherViewModel
        fun launch(app: AppEntry)
        fun call(number: String)
        fun message(number: String)
        fun tool(name: String)
    }
}

/** Small calculator for the search box: + - * / % ^ and brackets, e.g. "12*(3+4)". */
object Calc {
    fun eval(s: String): Double? {
        val e = s.replace(" ", "").replace("x", "*").replace("×", "*").replace("÷", "/")
        if (e.length < 3 || !e.any { it in "+-*/^%" } || !e.all { it.isDigit() || it in "+-*/^%()." }) return null
        if (!e.first().let { it.isDigit() || it == '(' || it == '-' }) return null
        return runCatching { P(e).parse() }.getOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    }
    private class P(val s: String) {
        var i = 0
        fun parse(): Double { val v = expr(); require(i == s.length); return v }
        fun expr(): Double { var v = term(); while (i < s.length && s[i] in "+-") { val o = s[i++]; val r = term(); v = if (o == '+') v + r else v - r }; return v }
        fun term(): Double { var v = pow(); while (i < s.length && s[i] in "*/%") { val o = s[i++]; val r = pow(); v = when (o) { '*' -> v * r; '/' -> v / r; else -> v % r } }; return v }
        fun pow(): Double { val b = unary(); return if (i < s.length && s[i] == '^') { i++; Math.pow(b, pow()) } else b }
        fun unary(): Double = if (i < s.length && s[i] == '-') { i++; -unary() } else atom()
        fun atom(): Double {
            if (s[i] == '(') { i++; val v = expr(); require(s[i] == ')'); i++; return v }
            val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
    }
}
