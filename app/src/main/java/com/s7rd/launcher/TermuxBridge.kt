package com.s7rd.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Runs commands inside the user's installed Termux through Termux's official RUN_COMMAND intent,
 * so every Termux package (python, git, nmap, node, ssh…) works from the S7R-d terminal.
 * Needs: Termux installed, "allow-external-apps=true" in ~/.termux/termux.properties,
 * and the user allowing the "Run commands in Termux environment" permission.
 */
object TermuxBridge {
    const val PKG = "com.termux"
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val BIN = "/data/data/com.termux/files/usr/bin"
    const val HOME = "/data/data/com.termux/files/home"
    const val SETUP = "mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings && echo S7R-d link ready"

    /** Full-screen programs need a real Termux window instead of captured output. */
    private val INTERACTIVE = setOf("vim", "vi", "nano", "htop", "top", "less", "more", "man", "ssh", "mc", "tmux", "screen", "bash", "zsh", "fish", "sh", "python", "python3", "node", "irb", "lua", "msfconsole", "w3m", "lynx", "cmatrix")
    private val ids = AtomicInteger(1000)

    fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)
    fun permitted(ctx: Context) = ContextCompat.checkSelfPermission(ctx, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Commands that ask questions / log in: they need a real Termux window. */
    private val INTERACTIVE_PREFIX = listOf(
        "gh auth", "gh repo create", "gh pr create", "rclone config", "ssh ", "sftp ", "ftp ", "mysql", "psql", "sqlite3",
        "gcloud init", "gcloud auth", "az login", "aws configure", "firebase login", "vercel login", "netlify login", "npm login",
        "git commit\n", "termux-setup-storage", "pkg install", "apt install", "s7rd-dev-setup",
    )

    /** One-time developer toolkit: GitHub, cloud, SSH, Python, Node. Runs in a Termux window so you can watch it. */
    const val DEV_SETUP = "pkg update -y && pkg install -y git gh openssh python nodejs-lts rclone curl wget nano vim jq zip unzip && " +
        "git config --global init.defaultBranch main && echo && echo '✓ S7R-d dev toolkit ready: git, gh, ssh, python, node, rclone' && " +
        "echo 'Next: gh auth login   (GitHub)   ·   rclone config   (Google Drive / OneDrive / Dropbox)'"

    fun isInteractive(cmd: String): Boolean {
        val c = cmd.trim()
        if (INTERACTIVE_PREFIX.any { c.startsWith(it.trimEnd('\n')) && (it.endsWith("\n").not() || c == it.trimEnd('\n')) }) return true
        val w = c.split(Regex("\\s+"))
        val first = w.firstOrNull()?.substringAfterLast('/') ?: return false
        // "python script.py" is fine in background; bare "python" is a REPL.
        return first in INTERACTIVE && (w.size == 1 || first in setOf("vim", "vi", "nano", "htop", "less", "more", "man", "ssh", "tmux", "screen", "mc", "w3m", "lynx", "cmatrix", "msfconsole"))
    }

    private fun baseIntent(cmd: String, workdir: String, background: Boolean) = Intent("com.termux.RUN_COMMAND")
        .setClassName(PKG, "com.termux.app.RunCommandService")
        .putExtra("com.termux.RUN_COMMAND_PATH", "$BIN/bash")
        .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", cmd))
        .putExtra("com.termux.RUN_COMMAND_WORKDIR", workdir)
        .putExtra("com.termux.RUN_COMMAND_BACKGROUND", background)
        .putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0") // open the new session in front

    /** Opens a visible Termux session running [cmd] (for vim, htop, python REPL…). */
    fun runInWindow(ctx: Context, cmd: String, workdir: String = HOME): String? = runCatching {
        ctx.startService(baseIntent(cmd, workdir, false)); null
    }.getOrElse { it.message ?: "could not reach Termux" }

    data class Result(val stdout: String, val stderr: String, val exitCode: Int?, val error: String?)

    /** Runs [cmd] in the background in Termux and returns its output. */
    suspend fun run(ctx: Context, cmd: String, workdir: String = HOME, timeoutMs: Long = 120_000): Result {
        val id = ids.incrementAndGet()
        val action = "${ctx.packageName}.TERMUX_RESULT.$id"
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val rx = object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) {
                        runCatching { ctx.unregisterReceiver(this) }
                        val b: Bundle? = i.getBundleExtra("result") ?: i.extras?.keySet()?.firstNotNullOfOrNull { k -> i.extras?.getBundle(k) }
                        val r = if (b == null) Result("", "", null, "Termux sent no result")
                        else Result(
                            b.getString("stdout").orEmpty(), b.getString("stderr").orEmpty(),
                            if (b.containsKey("exitCode")) b.getInt("exitCode") else null,
                            b.getString("errmsg")?.takeIf { it.isNotBlank() && b.getInt("err", -1) > 0 },
                        )
                        if (cont.isActive) cont.resume(r)
                    }
                }
                ContextCompat.registerReceiver(ctx, rx, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
                cont.invokeOnCancellation { runCatching { ctx.unregisterReceiver(rx) } }
                val flags = PendingIntent.FLAG_ONE_SHOT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pi = PendingIntent.getBroadcast(ctx, id, Intent(action).setPackage(ctx.packageName), flags)
                val err = runCatching { ctx.startService(baseIntent(cmd, workdir, true).putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pi)) }.exceptionOrNull()
                if (err != null && cont.isActive) { runCatching { ctx.unregisterReceiver(rx) }; cont.resume(Result("", "", null, err.message ?: "could not reach Termux")) }
            }
        } ?: Result("", "", null, "no reply from Termux after ${timeoutMs / 1000}s. Open Termux once and check: allow-external-apps=true (type: termux setup)")
    }
}
