package com.s7rd.launcher

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.s7rd.launcher.ui.LauncherRoot
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : FragmentActivity() {
    private val vm: LauncherViewModel by viewModels()

    /** Fires when Home is pressed while the launcher is already in front. */
    private val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LauncherRoot(vm, homePressed) }
        androidx.core.content.ContextCompat.registerReceiver(this, unlockReceiver, android.content.IntentFilter(android.content.Intent.ACTION_USER_PRESENT), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("tool")?.let { vm.openTool.tryEmit(it) }
        if (Intent.ACTION_MAIN == intent.action) homePressed.tryEmit(Unit)
    }

    /** Phone unlocked: play the S7RD intro the next time the home screen shows (or right away if it is showing). */
    private val unlockReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: android.content.Intent) { com.s7rd.launcher.ui.Intro.request() }
    }

    override fun onStart() { super.onStart(); runCatching { Widgets.host.startListening() } }
    override fun onDestroy() { runCatching { unregisterReceiver(unlockReceiver) }; super.onDestroy() }

    override fun onStop() { super.onStop(); runCatching { Widgets.host.stopListening() } }

    override fun onResume() {
        super.onResume()
        vm.refreshIfStale()
        PcLink.nudge()
    }
}
