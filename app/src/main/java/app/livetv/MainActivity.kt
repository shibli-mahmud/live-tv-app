package app.livetv

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import app.livetv.ui.AppRoot
import app.livetv.ui.AppViewModel
import app.livetv.ui.Screen
import app.livetv.ui.tv.player.TvKeyHandler

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var keys: TvKeyHandler? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot(vm, onExit = { finish() }) }
    }

    /** In the player every remote key goes to the overlay state machine, whatever has focus. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (vm.screen.value == Screen.PLAYER) {
            val m = vm.machine.value
            if (m != null) {
                val h = keys?.takeIf { it.machine === m } ?: TvKeyHandler(m).also { keys = it }
                if (h.handle(event)) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() { super.onStart(); vm.onForeground() }
    override fun onStop() { super.onStop(); vm.onBackground() }
}
