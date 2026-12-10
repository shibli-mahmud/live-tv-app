package app.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.LText
import app.livetv.ui.common.ts
import app.livetv.ui.phone.PIcon
import app.livetv.ui.phone.PhoneIcon
import app.livetv.ui.screens.Toggle
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.buttonFocus
import app.livetv.ui.theme.cardFocus
import app.livetv.ui.theme.rowFocus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P5 focus audit: every focusable TV component, unfocused (left) and focused (right), on one sheet.
 * Player-overlay rows (switcher, info/links) are covered focused by the p3-2-* shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class FocusAuditShotTest {
    @get:Rule val compose = createComposeRule()

    private val ch by lazy { shotLineup.entries.first { it.channel.name == "Jamuna TV" }.channel }

    @Test fun audit() = compose.shot("p5-focus-audit", isTv = true) {
        Column(Modifier.fillMaxSize().background(LtvColors.bgBase).padding(horizontal = 40.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Pair("Channel card (Home rows, Category, Search, Favorites)") { f: Boolean -> Box(Modifier.cardFocus(f)) { ChannelTile(ch, 120.dp, 75.dp, 8.dp) } }
            Pair("Hero / dialog button") { f -> Box(Modifier.height(38.dp).buttonFocus(f).then(if (f) Modifier else Modifier.background(LtvColors.surface2, RoundedCornerShape(50))).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text("All channels", color = if (f) LtvColors.onAccent else LtvColors.textPrimary, style = ts(14.sp, 800)) } }
            Pair("Category rail item") { f -> Row(Modifier.width(150.dp).height(34.dp).rowFocus(f, 6.dp, 1.03f).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { LText("Bangla News", ts(12.sp, 600), if (f) LtvColors.textPrimary else LtvColors.textSecondary, Modifier.weight(1f)); Text("13", color = LtvColors.textTertiary, style = ts(10.sp, 600)) } }
            Pair("Settings row") { f -> Row(Modifier.width(300.dp).height(52.dp).rowFocus(f, 8.dp, 1.02f, LtvColors.surface1).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text("Live preview on Home", Modifier.weight(1f), color = LtvColors.textPrimary, style = ts(15.sp, 600)); Toggle(true) } }
            Pair("Search field / mic") { f ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(220.dp).height(46.dp).background(if (f) LtvColors.surfaceFocus else LtvColors.surface2, RoundedCornerShape(50)).border(if (f) 1.5.dp else 1.dp, if (f) LtvColors.accent else LtvColors.outline, RoundedCornerShape(50)).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                        Text("Search channels", color = LtvColors.textTertiary, style = ts(15.sp, 500))
                    }
                    Box(Modifier.size(46.dp).buttonFocus(f, CircleShape).then(if (f) Modifier else Modifier.background(LtvColors.surface2, CircleShape)), contentAlignment = Alignment.Center) { PhoneIcon(PIcon.MIC, 20.dp, if (f) LtvColors.onAccent else LtvColors.textPrimary) }
                }
            }
        }
    }

    @Composable
    private fun Pair(label: String, item: @Composable (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.width(250.dp), color = LtvColors.textTertiary, style = ts(12.sp, 600))
            Box(Modifier.width(320.dp), contentAlignment = Alignment.CenterStart) { item(false) }
            Box(Modifier.width(320.dp), contentAlignment = Alignment.CenterStart) { item(true) }
        }
    }
}

@Suppress("unused") private val keepColor = Color.Unspecified
