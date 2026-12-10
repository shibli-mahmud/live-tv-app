package app.livetv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.junit4.createComposeRule
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.parseChannelList
import app.livetv.ui.tv.home.TvHome
import app.livetv.ui.tv.home.TvHomeMachine
import app.livetv.ui.tv.player.RKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class TvHomeShotTest {
    @get:Rule val compose = createComposeRule()

    private val lineup by lazy {
        val list = parseChannelList(File("src/main/assets/channels.json").readText())
        Lineup(list.copy(channels = list.channels.map { it.copy(logo = "") }))
    }

    private fun seeded(): TvHomeMachine {
        val id = { name: String -> lineup.entries.first { it.channel.name == name }.channel.id }
        val m = TvHomeMachine(TestScope(UnconfinedTestDispatcher()), {}, {}, {}, {})
        m.setData(
            lineup,
            Prefs(
                favorites = listOf("Jamuna TV", "Independent TV", "Somoy TV", "T Sports", "Nat Geo").mapNotNull { n -> runCatching { id(n) }.getOrNull() },
                recent = listOf("Jamuna TV", "Independent TV", "Channel 24").mapNotNull { n -> runCatching { id(n) }.getOrNull() },
                lastChannel = id("Jamuna TV"),
            ),
        )
        return m
    }

    @Test fun heroFocused() = compose.shot("p3-3-home-hero", isTv = true) {
        TvHome(seeded(), previewOn = true) { Box(newsScene()) }
    }

    @Test fun rowFocused() {
        val m = seeded()
        m.onKey(RKey.DOWN); m.onKey(RKey.DOWN); m.onKey(RKey.DOWN)
        repeat(3) { m.onKey(RKey.RIGHT) }
        compose.shot("p3-3-home-rows", isTv = true) { TvHome(m, previewOn = false) { Box(newsScene()) } }
    }
}
