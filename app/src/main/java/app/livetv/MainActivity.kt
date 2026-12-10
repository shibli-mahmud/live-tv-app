package app.livetv

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import app.livetv.ui.AppRoot
import app.livetv.ui.AppViewModel
import app.livetv.ui.Screen
import app.livetv.ui.tv.player.KeyTarget
import app.livetv.ui.tv.player.TvKeyHandler

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var keys: TvKeyHandler? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot(vm, onExit = { finish() }) }
    }

    /** On the TV player and TV Home every remote key goes to that screen's state machine, whatever has focus. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val target: KeyTarget? = if (!vm.graph.isTv) null else when (vm.screen.value) {
            Screen.PLAYER -> vm.machine.value
            Screen.HOME -> vm.home
            else -> null
        }
        if (target != null) {
            val h = keys?.takeIf { it.target === target } ?: TvKeyHandler(target).also { keys = it }
            if (h.handle(event)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() { super.onStart(); vm.onForeground() }
    override fun onStop() { super.onStop(); vm.onBackground() }
}
