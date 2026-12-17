package com.s7rd.launcher.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.s7rd.launcher.Actions
import com.s7rd.launcher.Command
import com.s7rd.launcher.Commands
import com.s7rd.launcher.Contacts

/** Runs typed/spoken commands and starts voice input. Provided once by LauncherRoot. */
class CommandRunner(
    val run: (Command) -> Unit,
    val runText: (String) -> Unit,
    val voice: () -> Unit,
)

val LocalCommands = compositionLocalOf { CommandRunner({}, {}, {}) }

/**
 * Voice uses the phone's own speech recogniser through RecognizerIntent, so the launcher never
 * needs the microphone permission and never records audio itself.
 */
@Composable
fun rememberCommandRunner(host: Commands.Host, onUnknown: (String) -> Unit): CommandRunner {
    val ctx = LocalContext.current
    val runText: (String) -> Unit = { text ->
        val apps = host.vm.apps.value
        val c = Commands.parse(ctx, text, apps) { Contacts.load(ctx) }
        if (c != null) Commands.run(ctx, c, host) else onUnknown(text)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) runText(text)
    }
    return remember(host) {
        CommandRunner(
            run = { Commands.run(ctx, it, host) },
            runText = runText,
            voice = {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "S7R-d: say a command, e.g. \"open camera\", \"call Ali\", \"torch on\"")
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                runCatching { launcher.launch(i) }.onFailure { Actions.toast(ctx, "No voice input on this phone. Install Google app or Speech Services.") }
            },
        )
    }
}
