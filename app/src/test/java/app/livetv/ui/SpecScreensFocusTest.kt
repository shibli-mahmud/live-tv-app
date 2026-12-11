package app.livetv.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.livetv.ui.screens.SettingsScreen
import app.livetv.ui.screens.TvCategory
import app.livetv.ui.screens.TvFavorites
import app.livetv.ui.screens.TvOnboarding
import app.livetv.ui.theme.LtvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** P4.2 "done when": each TV spec-only screen takes D-pad focus and moves it. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class SpecScreensFocusTest {
    @get:Rule val compose = createComposeRule()

    private fun focused() = compose.onNode(isFocused())
    private fun key(k: Key) { compose.onRoot().performKeyInput { pressKey(k) }; compose.waitForIdle() }

    @Test fun settingsFocusMoves() {
        compose.setContent { LtvTheme(true) { SettingsScreen(true, shotLineup, shotLineup.list.categories, shotPrefs, false, NoopSettings) {} } }
        compose.waitForIdle()
        focused().assert(hasText("Refresh channel list now", substring = true))
        key(Key.DirectionDown)
        focused().assert(hasText("Autoplay last channel on start", substring = true))
    }

    @Test fun categoryRailThenGrid() {
        compose.setContent { LtvTheme(true) { TvCategory(shotLineup, shotPrefs, "Bangla News", {}, {}) } }
        compose.waitForIdle()
        focused().assert(hasText("Bangla News", substring = true))
        key(Key.DirectionRight)
        focused().assert(hasText("Somoy TV", substring = true))
    }

    @Test fun categoryRearrange() {
        var saved: Pair<String, List<String>>? = null
        compose.setContent { LtvTheme(true) { TvCategory(shotLineup, shotPrefs, "Bangla News", {}, {}, { c, ids -> saved = c to ids }) } }
        compose.waitForIdle()
        key(Key.DirectionRight)
        val first = shotLineup.inCategory("Bangla News").map { it.channel.id }
        key(Key.Menu)            // lift (same as holding OK)
        key(Key.DirectionRight)  // one place right
        key(Key.DirectionCenter) // drop
        assertEquals("Bangla News", saved?.first)
        assertEquals(listOf(first[1], first[0]) + first.drop(2), saved?.second)
    }

    @Test fun favoritesMoveMode() {
        var saved: List<String>? = null
        compose.setContent { LtvTheme(true) { TvFavorites(shotLineup, shotPrefs, { saved = it }, {}, {}) } }
        compose.waitForIdle()
        focused().assert(hasText("Jamuna TV", substring = true))
        key(Key.DirectionCenter) // lift
        key(Key.DirectionRight) // move one place right
        key(Key.DirectionCenter) // drop
        assertEquals(shotPrefs.favorites[1], saved?.get(0))
        assertEquals(shotPrefs.favorites[0], saved?.get(1))
    }

    @Test fun onboardingGotIt() {
        var done = false
        compose.setContent { LtvTheme(true) { TvOnboarding { done = true } } }
        compose.waitForIdle()
        focused().assert(hasText("Got it"))
        key(Key.DirectionCenter)
        assertEquals(true, done)
    }
}
