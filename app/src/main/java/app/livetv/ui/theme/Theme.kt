package app.livetv.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

private val LtvColorScheme = darkColorScheme(
    primary = LtvColors.accent,
    onPrimary = LtvColors.onAccent,
    background = LtvColors.bgBase,
    onBackground = LtvColors.textPrimary,
    surface = LtvColors.surface1,
    onSurface = LtvColors.textPrimary,
    surfaceVariant = LtvColors.surface2,
    onSurfaceVariant = LtvColors.textSecondary,
    surfaceContainer = LtvColors.surface2,
    surfaceContainerHigh = LtvColors.surface3,
    surfaceContainerHighest = LtvColors.surface3,
    surfaceContainerLow = LtvColors.surface1,
    outline = LtvColors.outline,
    outlineVariant = LtvColors.outline,
    secondary = LtvColors.textSecondary,
    tertiary = LtvColors.textTertiary,
    error = LtvColors.signalWeak,
)

/**
 * App theme. On TV the layout is designed for a 960x540 dp canvas (1920x1080 px / 2). Cheap boxes often report a
 * wrong density, so on TV we pin the density so the screen is always exactly 960 dp wide: the design renders 1:1
 * on any box, 720p or 1080p.
 */
@Composable
fun LtvTheme(isTv: Boolean, content: @Composable () -> Unit) {
    val type = if (isTv) TvType else PhoneType
    MaterialTheme(colorScheme = LtvColorScheme) {
        if (isTv) {
            BoxWithConstraints {
                val base = LocalDensity.current
                val widthPx = with(base) { maxWidth.toPx() }
                val density = remember(widthPx) { Density(density = widthPx / 960f, fontScale = 1f) }
                CompositionLocalProvider(LocalDensity provides density, LocalLtvType provides type, LocalIsTv provides true) {
                    content()
                }
            }
        } else {
            // Keep the user's font scale on phone but cap it so layouts don't break.
            val base = LocalDensity.current
            val config = LocalConfiguration.current
            val density = remember(base.density, config.fontScale) { Density(base.density, minOf(base.fontScale, 1.3f)) }
            CompositionLocalProvider(LocalDensity provides density, LocalLtvType provides type, LocalIsTv provides false) {
                content()
            }
        }
    }
}
