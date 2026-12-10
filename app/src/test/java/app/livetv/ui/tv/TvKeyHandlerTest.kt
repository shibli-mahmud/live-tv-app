package app.livetv.ui.tv

import android.view.KeyEvent
import app.livetv.data.Channel
import app.livetv.data.ChannelList
import app.livetv.data.Lineup
import app.livetv.data.Stream
import app.livetv.ui.ShotPort
import app.livetv.ui.tv.player.Overlay
import app.livetv.ui.tv.player.TvKeyHandler
import app.livetv.ui.tv.player.TvPlayerMachine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TvKeyHandlerTest {
    private val lineup = Lineup(
        ChannelList(
            categories = listOf("Bangla News"),
            channels = (1..3).map { Channel("c$it", "Ch $it", "Bangla News", number = 300 + it, streams = listOf(Stream("http://x/$it"))) },
        )
    )
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val m = TvPlayerMachine(scope, ShotPort(), lineup, onHome = {}).also { it.tune(lineup.byNumber(302)!!) }
    private val h = TvKeyHandler(m)

    private fun ev(action: Int, code: Int, t: Long, repeat: Int = 0, flags: Int = 0) =
        KeyEvent(0, t, action, code, repeat, 0, 0, 0, flags)

    private fun tap(code: Int, t: Long = 0) { h.handle(ev(KeyEvent.ACTION_DOWN, code, t)); h.handle(ev(KeyEvent.ACTION_UP, code, t + 50)) }

    @Test fun shortOkTogglesBannerAndOpensSwitcher() {
        tap(KeyEvent.KEYCODE_BACK)                    // close the banner shown on tune
        tap(KeyEvent.KEYCODE_DPAD_CENTER, 1000)
        assertEquals(Overlay.Banner, m.ui.value.overlay)
        tap(KeyEvent.KEYCODE_ENTER, 2000)
        assertTrue(m.ui.value.overlay is Overlay.Switcher)
    }

    @Test fun longOkIsFavoriteNotOk() {
        tap(KeyEvent.KEYCODE_BACK)
        h.handle(ev(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        h.handle(ev(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 520, repeat = 1, flags = KeyEvent.FLAG_LONG_PRESS))
        h.handle(ev(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 560, repeat = 2))
        h.handle(ev(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 600))
        assertEquals("Added to Favorites", m.ui.value.toast)
        assertEquals(Overlay.None, m.ui.value.overlay)
    }

    @Test fun longOkWithoutRepeatsStillCounts() {
        h.handle(ev(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        h.handle(ev(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 700))
        assertEquals("Added to Favorites", m.ui.value.toast)
    }

    @Test fun digitsChannelKeysAndArrows() {
        tap(KeyEvent.KEYCODE_3); tap(KeyEvent.KEYCODE_NUMPAD_0); tap(KeyEvent.KEYCODE_1)
        assertEquals(Overlay.Number("301"), m.ui.value.overlay)
        tap(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(301, m.ui.value.current?.number)
        tap(KeyEvent.KEYCODE_CHANNEL_UP)
        assertEquals(302, (m.ui.value.overlay as Overlay.Zap).target.number)
        tap(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(301, (m.ui.value.overlay as Overlay.Zap).target.number)
        tap(KeyEvent.KEYCODE_BACK)
        tap(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(m.ui.value.overlay is Overlay.Info)
    }

    @Test fun mediaKeysAreSwallowed() {
        assertTrue(h.handle(ev(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)))
        assertTrue(h.handle(ev(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED, 0)))
    }
}
