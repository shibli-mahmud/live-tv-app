package app.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.ui.common.ts
import app.livetv.ui.screens.AppMark
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.LtvTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the TV banner (HANDOVER §4.4-7): 320×180 dp at xhdpi = 640×360 px, the mark plus "Live TV" in Manrope 800.
 * Output build/shots/tv_banner.png is copied to res/drawable-xhdpi/tv_banner.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class BrandArtTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tvBanner() {
        compose.setContent {
            LtvTheme(true) {
                Box(Modifier.size(320.dp, 180.dp).background(LtvColors.bgBase).testTag("banner"), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        AppMark(64.dp)
                        Text("Live TV", color = LtvColors.textPrimary, style = ts(44.sp, 800, -0.02f))
                    }
                }
            }
        }
        compose.onNodeWithTag("banner").captureRoboImage("build/shots/tv_banner.png")
    }
}
