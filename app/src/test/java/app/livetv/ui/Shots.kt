package app.livetv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.livetv.ui.theme.LtvTheme
import com.github.takahirom.roborazzi.captureRoboImage

/** Screenshot helpers: TV = w960dp-h540dp-xhdpi (1920x1080 px), phone = w390dp-h844dp-xxhdpi. */
const val TV_QUALIFIERS = "w960dp-h540dp-land-television-xhdpi"
const val PHONE_QUALIFIERS = "w390dp-h844dp-xxhdpi"

fun androidx.compose.ui.test.junit4.ComposeContentTestRule.shot(name: String, isTv: Boolean, content: @Composable () -> Unit) {
    setContent { LtvTheme(isTv = isTv) { content() } }
    onRoot().captureRoboImage("build/shots/$name.png")
}
