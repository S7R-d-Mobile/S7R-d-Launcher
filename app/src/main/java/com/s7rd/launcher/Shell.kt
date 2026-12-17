package com.s7rd.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs ordinary commands with the phone's own /system/bin/sh, as this app's normal user
 * (no root, no extra permissions), the same way terminal apps do. Output streams line by line.
 */
class S7rdShell(ctx: Context) {
    val home: File = File(ctx.filesDir, "home").apply { mkdirs() }
    var cwd: File = home
        private set
    @Volatile private var proc: Process? = null

    fun prompt(): String {
        val c = cwd.absolutePath; val h = home.absolutePath
        return if (c == h) "~" else if (c.startsWith("$h/")) "~/" + c.removePrefix("$h/") else c
    }

    fun cd(arg: String?): String? {
        val target = when {
            arg.isNullOrBlank() || arg == "~" -> home
            arg.startsWith("~/") -> File(home, arg.removePrefix("~/"))
            arg.startsWith("/") -> File(arg)
            else -> File(cwd, arg)
        }.canonicalFile
        return if (target.isDirectory) { cwd = target; null } else "cd: $arg: No such directory"
    }

    /** Ctrl+C */
    fun interrupt() { proc?.destroy() }

    suspend fun run(cmd: String, onLine: (String) -> Unit): Int = withContext(Dispatchers.IO) {
        val pb = ProcessBuilder("/system/bin/sh", "-c", cmd).directory(cwd).redirectErrorStream(true)
        pb.environment().apply { put("HOME", home.absolutePath); put("TERM", "dumb"); put("PS1", "$ ") }
        val p = runCatching { pb.start() }.getOrElse { onLine("sh: ${it.message}"); return@withContext 127 }
        proc = p
        runCatching { p.outputStream.close() } // no stdin: interactive programs end instead of hanging
        var lines = 0
        try {
            p.inputStream.bufferedReader().useLines { seq ->
                for (l in seq) {
                    if (!currentCoroutineContext().isActive) break
                    if (++lines > 2000) { onLine("… (output cut at 2000 lines)"); break }
                    onLine(l)
                }
            }
        } finally {
            p.destroy(); proc = null
        }
        runCatching { p.waitFor() }.getOrDefault(1)
    }
}
