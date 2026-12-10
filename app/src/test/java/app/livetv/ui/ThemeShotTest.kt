package app.livetv.ui

import androidx.compose.ui.test.junit4.createComposeRule
import app.livetv.ui.theme.ThemePreview
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class ThemeShotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun themePreview() = compose.shot("p2-1-theme", isTv = true) { ThemePreview() }
}
