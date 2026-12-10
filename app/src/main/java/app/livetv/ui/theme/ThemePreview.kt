package app.livetv.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** Swatches + type scale + focus styles, for checking the tokens at a glance. */
@Composable
fun ThemePreview() {
    val t = LocalLtvType.current
    Column(Modifier.background(LtvColors.bgBase).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                LtvColors.bgBase, LtvColors.surface1, LtvColors.surface2, LtvColors.surface3, LtvColors.surfaceFocus,
                LtvColors.accent, LtvColors.signalSmooth, LtvColors.signalOk, LtvColors.signalWeak,
            ).forEach { Box(Modifier.size(32.dp).background(it, LtvShapes.m)) }
        }
        Text("Display 64", style = t.display, color = LtvColors.textPrimary)
        Text("Headline 48", style = t.headline, color = LtvColors.textPrimary)
        Text("Title large 36", style = t.titleLarge, color = LtvColors.textPrimary)
        Text("Body 26 · বাংলা লেখা", style = t.body.forText("বাংলা"), color = LtvColors.textSecondary)
        Text("LABEL 24", style = t.label, color = LtvColors.textTertiary)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.size(120.dp, 75.dp).cardFocus(true).background(LtvColors.tileBg, LtvShapes.m))
            Box(Modifier.size(120.dp, 75.dp).background(LtvColors.tileBg, LtvShapes.m))
            Box(Modifier.size(180.dp, 40.dp).rowFocus(true))
            Box(Modifier.size(120.dp, 38.dp).buttonFocus(true))
        }
    }
}

@Preview(widthDp = 960, heightDp = 540)
@Composable
private fun ThemePreviewTv() = LtvTheme(isTv = false) { ThemePreview() }
