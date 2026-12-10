package app.livetv.ui.tv

import app.livetv.data.Channel
import app.livetv.data.ChannelList
import app.livetv.data.Lineup
import app.livetv.data.Stream
import app.livetv.player.Phase
import app.livetv.player.PlaybackState
import app.livetv.player.PlayerEvent
import app.livetv.player.PlayerPort
import app.livetv.player.PlayerStats
import app.livetv.player.Quality
import app.livetv.player.SignalLevel
import app.livetv.ui.tv.player.Overlay
import app.livetv.ui.tv.player.RKey
import app.livetv.ui.tv.player.TvPlayerMachine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TvPlayerMachineTest {

    private class FakePort : PlayerPort {
        override val state = MutableStateFlow(PlaybackState())
        override val signal = MutableStateFlow(SignalLevel.Level.SMOOTH)
        override val events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 4)
        val tuned = mutableListOf<String>()
        var link = 0
        override fun tune(ch: Channel) { tuned += ch.name; link = 0; state.value = PlaybackState(ch.id, 0, ch.streams.size, Phase.STARTING) }
        override fun retry() = Unit
        override fun useLink(index: Int) { link = index; state.value = state.value.copy(link = index, phase = Phase.STARTING) }
        override fun setQuality(q: Quality) = Unit
        override fun availableHeights() = emptyList<Int>()
        override fun stats(): PlayerStats? = null
        fun ready() { state.value = state.value.copy(phase = Phase.PLAYING) }
    }

    private fun ch(n: Int, name: String, cat: String, links: Int = 2) =
        Channel(id = "c$n", name = name, category = cat, number = n, streams = List(links) { Stream("http://h/$n/$it.m3u8") })

    private val lineup = Lineup(
        ChannelList(
            categories = listOf("Bangla News", "Sports"),
            channels = listOf(
                ch(301, "Somoy TV", "Bangla News"), ch(302, "Jamuna TV", "Bangla News"), ch(303, "Independent TV", "Bangla News"),
                ch(401, "T Sports", "Sports"), ch(402, "Gazi TV", "Sports"),
            ),
        )
    )

    private fun TestScope.machine(port: FakePort, home: () -> Unit = {}): TvPlayerMachine {
        val m = TvPlayerMachine(backgroundScope, port, lineup, onHome = home)
        runCurrent()
        m.tune(lineup.byNumber(302)!!)
        runCurrent()
        return m
    }

    @Test fun bannerAppearsWhenPlayingAndHidesAfter4s() = runTest {
        val p = FakePort(); val m = machine(p)
        assertEquals(Overlay.None, m.ui.value.overlay)
        p.ready(); runCurrent()
        assertEquals(Overlay.Banner, m.ui.value.overlay)
        advanceTimeBy(4_001)
        assertEquals(Overlay.None, m.ui.value.overlay)
    }

    @Test fun zapWrapsAndTunesAfter600ms() = runTest {
        val p = FakePort(); val m = machine(p); p.ready(); runCurrent()
        m.onKey(RKey.DOWN); m.onKey(RKey.DOWN)  // 302 -> 303 -> wraps to 301
        val o = m.ui.value.overlay as Overlay.Zap
        assertEquals(301, o.target.number)
        assertEquals(2, o.tick)
        advanceTimeBy(599); assertEquals(listOf("Jamuna TV"), p.tuned)
        advanceTimeBy(2); assertEquals(listOf("Jamuna TV", "Somoy TV"), p.tuned)
    }

    @Test fun okWhileZappingTunesAtOnce() = runTest {
        val p = FakePort(); val m = machine(p)
        m.onKey(RKey.UP); m.onKey(RKey.OK)
        assertEquals("Somoy TV", p.tuned.last())
    }

    @Test fun numberEntryCommitsAfter1500msOrOk() = runTest {
        val p = FakePort(); val m = machine(p)
        m.onDigit(4); m.onDigit(0); m.onDigit(2)
        assertEquals("Gazi TV", m.numberPreview("402"))
        advanceTimeBy(1_501)
        assertEquals("Gazi TV", p.tuned.last())
        m.onDigit(3); m.onDigit(0); m.onDigit(1); m.onKey(RKey.OK)
        assertEquals("Somoy TV", p.tuned.last())
    }

    @Test fun unknownNumberShowsToast() = runTest {
        val p = FakePort(); val m = machine(p)
        m.onDigit(9); m.onDigit(9); m.onDigit(9); m.onKey(RKey.OK)
        assertEquals(Overlay.None, m.ui.value.overlay)
        assertEquals("No channel 999. Channels go up to 402", m.ui.value.toast)
        assertEquals("No such channel", m.numberPreview("999"))
    }

    @Test fun switcherBrowsesWithoutTuningAndOkTunes() = runTest {
        val p = FakePort(); val m = machine(p)
        m.onKey(RKey.LEFT)
        assertEquals(Overlay.Switcher(false, 0, 1), m.ui.value.overlay)
        m.onKey(RKey.DOWN)
        assertEquals(1, p.tuned.size)
        m.onKey(RKey.LEFT); m.onKey(RKey.DOWN)   // categories: Sports, index resets to 0
        assertEquals(Overlay.Switcher(true, 1, 0), m.ui.value.overlay)
        m.onKey(RKey.UP)                         // back to the playing category -> playing index
        assertEquals(Overlay.Switcher(true, 0, 1), m.ui.value.overlay)
        m.onKey(RKey.DOWN); m.onKey(RKey.RIGHT); m.onKey(RKey.DOWN); m.onKey(RKey.OK)
        assertEquals("Gazi TV", p.tuned.last())
        assertEquals(Overlay.None, m.ui.value.overlay)
    }

    @Test fun okOnBannerOpensSwitcher() = runTest {
        val p = FakePort(); val m = machine(p); p.ready(); runCurrent()
        m.onKey(RKey.OK)
        assertTrue(m.ui.value.overlay is Overlay.Switcher)
    }

    @Test fun backShowsExitHintThenGoesHome() = runTest {
        var home = 0
        val p = FakePort(); val m = machine(p) { home++ }; p.ready(); runCurrent()
        m.onKey(RKey.BACK)                     // closes banner
        assertEquals(Overlay.None, m.ui.value.overlay)
        m.onKey(RKey.BACK)
        assertEquals(Overlay.ExitHint, m.ui.value.overlay)
        advanceTimeBy(2_501)
        assertEquals(Overlay.None, m.ui.value.overlay)
        m.onKey(RKey.BACK); m.onKey(RKey.BACK)
        assertEquals(1, home)
    }

    @Test fun allLinksFailedShowsErrorAndNeverTraps() = runTest {
        var home = 0
        val p = FakePort(); val m = machine(p) { home++ }
        p.state.value = p.state.value.copy(phase = Phase.FAILED); runCurrent()
        assertEquals(Overlay.Error(0), m.ui.value.overlay)
        m.onKey(RKey.RIGHT)
        assertEquals(Overlay.Error(1), m.ui.value.overlay)
        m.onKey(RKey.OK)
        assertEquals("Independent TV", p.tuned.last())
        p.state.value = p.state.value.copy(phase = Phase.FAILED); runCurrent()
        m.onKey(RKey.DOWN)
        assertTrue(m.ui.value.overlay is Overlay.Zap)
        advanceTimeBy(601)
        p.state.value = p.state.value.copy(phase = Phase.FAILED); runCurrent()
        m.onKey(RKey.BACK)
        assertEquals(1, home)
    }

    @Test fun bufferingShowsOnlyAfter300ms() = runTest {
        val p = FakePort(); val m = machine(p)
        advanceTimeBy(299); assertEquals(false, m.ui.value.buffering)
        advanceTimeBy(2); assertEquals(true, m.ui.value.buffering)
        p.ready(); runCurrent(); assertEquals(false, m.ui.value.buffering)
    }

    @Test fun holdOkTogglesFavoriteWithToast() = runTest {
        val p = FakePort(); val m = machine(p)
        m.onKey(RKey.HOLD)
        assertTrue("c302" in m.ui.value.favorites)
        assertEquals("Added to Favorites", m.ui.value.toast)
        m.onKey(RKey.HOLD)
        assertEquals("Removed from Favorites", m.ui.value.toast)
        advanceTimeBy(3_001); assertNull(m.ui.value.toast)
    }

    @Test fun infoPanelSwitchesLinkAndCyclesQuality() = runTest {
        val p = FakePort(); val m = machine(p); p.ready(); runCurrent()
        m.onKey(RKey.RIGHT)
        m.onKey(RKey.OK)
        assertEquals("Already using link 1", m.ui.value.toast)
        m.onKey(RKey.DOWN); m.onKey(RKey.OK)
        assertEquals(1, p.link)
        p.ready(); runCurrent()
        assertEquals("Switched to link 2", m.ui.value.toast)
        m.onKey(RKey.DOWN); m.onKey(RKey.RIGHT)
        assertEquals(Quality.DataSaver, m.ui.value.quality)
        m.onKey(RKey.LEFT); m.onKey(RKey.LEFT)
        assertTrue(m.ui.value.quality is Quality.Fixed)
    }

    @Test fun backupSwitchEventShowsToast() = runTest {
        val p = FakePort(); val m = machine(p)
        p.events.tryEmit(PlayerEvent.SwitchedToBackup); runCurrent()
        assertEquals("Weak signal · switched to backup link", m.ui.value.toast)
    }
}
