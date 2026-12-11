package app.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp

import androidx.compose.ui.test.junit4.createComposeRule
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.QualityMode
import app.livetv.data.parseChannelList
import app.livetv.ui.screens.NoListScreen
import app.livetv.ui.screens.PhoneCategory
import app.livetv.ui.screens.PhoneFavorites
import app.livetv.ui.screens.PhoneSearch
import app.livetv.ui.screens.SettingsActions
import app.livetv.ui.screens.SettingsScreen
import app.livetv.ui.screens.SplashScreen
import app.livetv.ui.screens.TvCategory
import app.livetv.ui.screens.TvFavorites
import app.livetv.ui.screens.TvOnboarding
import app.livetv.ui.screens.TvSearch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

internal val shotLineup: Lineup by lazy {
    val list = parseChannelList(File("src/main/assets/channels.json").readText())
    Lineup(list.copy(channels = list.channels.map { it.copy(logo = "") }))
}

internal val shotPrefs: Prefs by lazy {
    val id = { n: String -> shotLineup.entries.firstOrNull { it.channel.name == n }?.channel?.id }
    Prefs(
        favorites = listOf("Jamuna TV", "Independent TV", "Somoy TV", "T Sports", "Channel 24", "DBC News", "ATN News").mapNotNull(id),
        lastChannel = id("Jamuna TV"),
        autoplayLast = true,
    )
}

internal object NoopSettings : SettingsActions {
    override fun refreshNow() = Unit
    override fun setAutoplay(v: Boolean) = Unit
    override fun setHidden(c: Set<String>) = Unit
    override fun setDefaultCategory(c: String?) = Unit
    override fun setQuality(q: QualityMode) = Unit
    override fun setLivePreview(v: Boolean) = Unit
    override fun clearCache() = Unit
    override fun resetOrder() = Unit
    override fun checkNetworkNow() = Unit
    override fun setShowUnavailable(v: Boolean) = Unit
}

/** P4.2 spec-only screens on TV (960×540 dp). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class TvSpecShotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun category() = compose.shot("p4-2-tv-category", isTv = true) { TvCategory(shotLineup, shotPrefs, "Bangla News", {}, {}) }
    @Test fun search() = compose.shot("p4-2-tv-search", isTv = true) { TvSearch(shotLineup, shotPrefs, {}, {}, initialQuery = "news") }
    @Test fun favorites() = compose.shot("p4-2-tv-favorites", isTv = true) { TvFavorites(shotLineup, shotPrefs, {}, {}, {}) }
    @Test fun settings() = compose.shot("p4-2-tv-settings", isTv = true) { SettingsScreen(true, shotLineup, shotLineup.list.categories, shotPrefs, false, NoopSettings) {} }
    @Test fun onboarding() = compose.shot("p4-2-tv-onboarding", isTv = true) { TvOnboarding {} }
    @Test fun splash() = compose.shot("p4-2-tv-splash", isTv = true) { SplashScreen(true) }
    @Test fun about() = compose.shot("b3-tv-about", isTv = true) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(app.livetv.ui.theme.LtvColors.bgBase).padding(48.dp)) { app.livetv.ui.screens.AboutCard(true, "0.2.0", System.currentTimeMillis(), 1979, androidx.compose.ui.Modifier.width(540.dp)) } }
    @Test fun noList() = compose.shot("p4-2-tv-nolist", isTv = true) { NoListScreen(true) {} }
}

/** P4.2 spec-only screens on a phone (390×844 dp). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE_QUALIFIERS)
class PhoneSpecShotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun category() = compose.shot("p4-2-phone-category", isTv = false) { PhoneCategory(shotLineup, shotPrefs, "Sports", {}, {}) }
    @Test fun splash() = compose.shot("b2-phone-splash", isTv = false) { SplashScreen(false) }
    @Test fun about() = compose.shot("b3-phone-about", isTv = false) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(app.livetv.ui.theme.LtvColors.bgBase).padding(16.dp)) { app.livetv.ui.screens.AboutCard(false, "0.2.0", System.currentTimeMillis(), 1979) } }
    @Test fun search() = compose.shot("p4-2-phone-search", isTv = false) { PhoneSearch(shotLineup, shotPrefs, {}, {}, initialQuery = "sports") }
    @Test fun favorites() = compose.shot("p4-2-phone-favorites", isTv = false) { PhoneFavorites(shotLineup, shotPrefs, {}, {}, {}, {}) }
    @Test fun settings() = compose.shot("p4-2-phone-settings", isTv = false) { SettingsScreen(false, shotLineup, shotLineup.list.categories, shotPrefs, false, NoopSettings) {} }
}
