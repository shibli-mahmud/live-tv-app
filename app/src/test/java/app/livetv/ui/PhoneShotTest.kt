package app.livetv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.junit4.createComposeRule
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.parseChannelList
import app.livetv.ui.phone.PhoneHome
import app.livetv.ui.phone.PhonePlayer
import app.livetv.ui.tv.player.TvPlayerMachine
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
@Config(sdk = [34], qualifiers = PHONE_QUALIFIERS)
class PhoneShotTest {
    @get:Rule val compose = createComposeRule()

    private val lineup by lazy {
        val list = parseChannelList(File("src/main/assets/channels.json").readText())
        Lineup(list.copy(channels = list.channels.map { it.copy(logo = "") }, updated = ""))
    }
    private fun id(name: String) = lineup.entries.first { it.channel.name == name }.channel.id
    private val prefs by lazy {
        Prefs(
            favorites = listOf(id("Jamuna TV"), id("Independent TV"), id("Somoy TV")),
            recent = listOf(id("Jamuna TV"), id("Independent TV"), id("Channel 24")),
            lastChannel = id("Jamuna TV"),
            defaultCategory = "Bangla News",
        )
    }

    @Test fun home05() = compose.shot("p4-1-05-phone-home", isTv = false) {
        PhoneHome(lineup, prefs, toast = null, onPlay = {}, onSearch = {}, onSettings = {})
    }

    private fun machine(): TvPlayerMachine {
        val port = ShotPort()
        val m = TvPlayerMachine(TestScope(UnconfinedTestDispatcher()), port, lineup, onHome = {})
        m.setFavorites(prefs.favorites.toSet())
        m.tune(lineup[id("Jamuna TV")]!!)
        return m
    }

    @Test fun playerPortrait() {
        val m = machine()
        compose.shot("p4-1-phone-player", isTv = false) {
            PhonePlayer(m, ShotPort().also { it.tune(m.ui.value.current!!.channel) }, landscape = false, onBack = {}, onRotate = {}) { Box(newsScene()) }
        }
    }

    @Test @Config(qualifiers = "w844dp-h390dp-land-xxhdpi")
    fun playerLandscape() {
        val m = machine()
        compose.shot("p4-1-phone-player-land", isTv = false) {
            PhonePlayer(m, ShotPort().also { it.tune(m.ui.value.current!!.channel) }, landscape = true, onBack = {}, onRotate = {}) { Box(newsScene()) }
        }
    }
}
