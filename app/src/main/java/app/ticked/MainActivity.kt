package app.ticked

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.ticked.ui.TickedApp
import app.ticked.ui.TickedTheme

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) handle(intent)
        setContent {
            TickedTheme {
                TickedApp(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent == null || intent.action != ACTION_EMERGENCY) return
        // Reopening the task from Recents replays its first intent; only a fresh tap on Evacuate starts a run.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        vm.openEmergency()
    }

    companion object {
        const val ACTION_EMERGENCY = "app.ticked.EMERGENCY"
    }
}
