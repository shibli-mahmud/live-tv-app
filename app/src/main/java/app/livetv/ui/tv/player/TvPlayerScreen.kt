package app.livetv.ui.tv.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import app.livetv.data.isRadio
import app.livetv.player.PlayerPort

/** TV player: the video plus the overlays. Remote keys reach [TvKeyHandler] from MainActivity.dispatchKeyEvent. */
@Composable
fun TvPlayerScreen(machine: TvPlayerMachine, port: PlayerPort, video: @Composable (aspect: Int) -> Unit) {
    val ui by machine.ui.collectAsState()
    val ps by port.state.collectAsState()
    val sig by port.signal.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier.fillMaxSize().background(Color.Black)

            .focusRequester(focus).focusable(),
    ) {
        if (ui.current?.channel?.isRadio != true) video(ui.aspect)
        TvOverlays(
            OverlayModel(
                ui = ui,
                lineup = machine.lineup,
                link = ps.link,
                linkCount = ps.linkCount,
                height = ps.height,
                signal = sig.toUi(),
                qualityLabel = ui.quality.label,
                infoItems = machine.infoItems(),
                linkSignal = machine::linkSignal,
                numberPreview = machine::numberPreview,
                stats = port::stats,
            )
        )
    }
}

/**
 * Android key codes -> [RKey] (HANDOVER §4.1 remote map). OK acts on key-up so a long press (≥500 ms or the
 * system long-press flag) becomes HOLD (toggle favorite) instead.
 */
class TvKeyHandler(val machine: TvPlayerMachine) {
    private val m get() = machine
    private var okDownAt = -1L
    private var held = false

    fun handle(e: KeyEvent): Boolean {
        val code = e.keyCode
        val down = e.action == KeyEvent.ACTION_DOWN
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (down) {
                if (e.repeatCount == 0) { okDownAt = e.eventTime; held = false }
                else if (!held && (e.isLongPress || e.eventTime - okDownAt >= LONG_PRESS_MS)) { held = true; m.onKey(RKey.HOLD) }
            } else if (e.action == KeyEvent.ACTION_UP && okDownAt >= 0) {
                if (!held) m.onKey(if (e.eventTime - okDownAt >= LONG_PRESS_MS) RKey.HOLD else RKey.OK)
                okDownAt = -1; held = false
            }
            return true
        }
        val digit = when (code) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
            else -> -1
        }
        val key = when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> RKey.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> RKey.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> RKey.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> RKey.RIGHT
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> RKey.CH_UP
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> RKey.CH_DOWN
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> RKey.BACK
            else -> null
        }
        val ignored = code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code == KeyEvent.KEYCODE_MEDIA_PLAY ||
            code == KeyEvent.KEYCODE_MEDIA_PAUSE || code in KeyEvent.KEYCODE_PROG_RED..KeyEvent.KEYCODE_PROG_BLUE
        if (key == null && digit < 0) return ignored
        if (down) {
            if (digit >= 0) { if (e.repeatCount == 0) m.onDigit(digit) }
            else if (key == RKey.BACK) { if (e.repeatCount == 0) m.onKey(key) }
            else if (key != null) m.onKey(key)
        }
        return true
    }

    companion object { const val LONG_PRESS_MS = 500L }
}
