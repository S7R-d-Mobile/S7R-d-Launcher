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
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (Intent.ACTION_MAIN == intent.action) homePressed.tryEmit(Unit)
    }

    override fun onStart() { super.onStart(); runCatching { Widgets.host.startListening() } }
    override fun onStop() { super.onStop(); runCatching { Widgets.host.stopListening() } }

    override fun onResume() {
        super.onResume()
        vm.refreshIfStale()
        PcLink.nudge()
    }
}
