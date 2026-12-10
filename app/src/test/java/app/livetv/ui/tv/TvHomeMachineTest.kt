package app.livetv.ui.tv

import app.livetv.data.Channel
import app.livetv.data.ChannelList
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.Stream
import app.livetv.ui.tv.home.HeroAction
import app.livetv.ui.tv.home.TvHomeMachine
import app.livetv.ui.tv.player.RKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TvHomeMachineTest {
    private fun ch(n: Int, cat: String) = Channel("c$n", "Ch $n", cat, number = n, streams = listOf(Stream("http://x/$n")))
    private val lineup = Lineup(
        ChannelList(
            categories = listOf("Live Events", "Bangla News", "Sports"),
            channels = (301..310).map { ch(it, "Bangla News") } + (401..403).map { ch(it, "Sports") } + ch(1, "Live Events"),
        )
    )
    private val played = mutableListOf<Int>()
    private val actions = mutableListOf<HeroAction>()
    private var exits = 0
    private val m = TvHomeMachine(TestScope(UnconfinedTestDispatcher()), { played += it.number }, { actions += it }, {}, { exits++ })

    @Test fun rowOrderFavoritesRecentLiveEventsThenCategories() {
        m.setData(lineup, Prefs(favorites = listOf("c402"), recent = listOf("c305", "c301"), lastChannel = "c305"))
        assertEquals(listOf("Favorites", "Recently watched", "Live Events", "Bangla News", "Sports"), m.ui.value.rows.map { it.title })
        assertEquals(305, m.ui.value.hero?.number)
        assertEquals(true, m.ui.value.heroIsLast)
    }

    @Test fun focusIsRememberedPerRowAndOkPlays() {
        m.setData(lineup, Prefs())
        m.onKey(RKey.DOWN); m.onKey(RKey.DOWN)          // Bangla News row
        repeat(4) { m.onKey(RKey.RIGHT) }
        m.onKey(RKey.DOWN)                              // Sports
        m.onKey(RKey.RIGHT)
        m.onKey(RKey.UP)                                // back to Bangla News: col 4 remembered
        m.onKey(RKey.OK)
        assertEquals(listOf(305), played)
        m.onKey(RKey.DOWN); m.onKey(RKey.OK)
        assertEquals(402, played.last())
    }

    @Test fun heroButtonsAndBackToExit() {
        m.setData(lineup, Prefs(lastChannel = "c303"))
        m.onKey(RKey.OK)
        assertEquals(listOf(303), played)
        m.onKey(RKey.RIGHT); m.onKey(RKey.OK)
        assertEquals(listOf(HeroAction.ALL), actions)
        m.onKey(RKey.DOWN); m.onKey(RKey.BACK)          // from a row, Back goes to the hero first
        assertEquals(0, m.ui.value.row)
        m.onKey(RKey.BACK)
        assertEquals("Press back again to close the app", m.ui.value.toast)
        m.onKey(RKey.BACK)
        assertEquals(1, exits)
    }

    @Test fun noLastChannelHeroIsFirstCategoryChannel() {
        m.setData(lineup, Prefs())
        assertEquals(1, m.ui.value.hero?.number)        // Live Events first
        assertEquals(false, m.ui.value.heroIsLast)
    }
}
