package app.livetv.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Colour tokens (HANDOVER §3.1). Names map 1:1 to the design. */
object LtvColors {
    val bgBase = Color(0xFF08090C)
    val surface1 = Color(0xFF111318)
    val surface2 = Color(0xFF181B22)
    val surface3 = Color(0xFF20242D)
    val surfaceFocus = Color(0xFF232833)
    val outline = Color(0xFF2A2F3A)
    val keyCap = Color(0xFF3A404D)
    val tileBg = Color(0xFF1B1E25)
    val textPrimary = Color(0xFFF4F5F7)
    val textSecondary = Color(0xFFB4B9C4)
    val textTertiary = Color(0xFF8A909C)
    val textRow = Color(0xFFD5D8DF)

    /** The one accent token. Alternatives: Rickshaw pink 0xFFFF4F8B / on 0xFF22050F, Monsoon cyan 0xFF36D6E7 / on 0xFF03191C. */
    val accent = Color(0xFFFFB23F)
    val onAccent = Color(0xFF1B1204)
    val accentGlow = accent.copy(alpha = 0.35f)
    val accentTint = accent.copy(alpha = 0.11f)

    val signalSmooth = Color(0xFF5BE49B)
    val signalOk = Color(0xFF8EC5FF)
    val signalWeak = Color(0xFFFF8A70)
    val signalOff = Color(0xFF3A404D)

    val scrimPanel = Color(0xE60C0D11)
    val hairline = Color.White.copy(alpha = 0.09f)
    val highlight = Color.White.copy(alpha = 0.055f)

    /** Horizontal video-edge scrim behind side panels: 92% -> 78% at 55% -> 0%. */
    fun scrimEdge(fromLeft: Boolean = true): Brush {
        val stops = arrayOf(0f to bgBase.copy(alpha = .92f), .55f to bgBase.copy(alpha = .78f), 1f to Color.Transparent)
        return if (fromLeft) Brush.horizontalGradient(*stops)
        else Brush.horizontalGradient(*stops.map { (p, c) -> (1f - p) to c }.reversed().toTypedArray())
    }

    /** Bottom scrim behind the banner: 95% -> 85% at 45% -> 0% (bottom to top). */
    val scrimBottom: Brush = Brush.verticalGradient(
        0f to Color.Transparent, .55f to bgBase.copy(alpha = .85f), 1f to bgBase.copy(alpha = .95f),
    )

    /** Monogram gradients, 160°, light -> dark. */
    val monogramGradients: List<Pair<Color, Color>> = listOf(
        Color(0xFF3B5BA8) to Color(0xFF22356B),
        Color(0xFFB0543A) to Color(0xFF6E2B1C),
        Color(0xFF2F8A73) to Color(0xFF18493D),
        Color(0xFF7A4FB0) to Color(0xFF432A66),
        Color(0xFFA8823B) to Color(0xFF5E4520),
        Color(0xFFB03F6A) to Color(0xFF62213A),
        Color(0xFF3D8AA8) to Color(0xFF1F4A5C),
        Color(0xFF5E6B85) to Color(0xFF323A4A),
    )
}

/** Spacing (dp). xl 24 = TV overscan-safe margin. */
object LtvSpacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val tvRow = 40.dp
}

/** Corner radii (dp). */
object LtvShapes {
    val xs = RoundedCornerShape(4.dp)
    val s = RoundedCornerShape(6.dp)
    val m = RoundedCornerShape(8.dp)
    val l = RoundedCornerShape(12.dp)
    val pill = RoundedCornerShape(50)
}

/** Motion tokens (HANDOVER §3.5). Only alpha / translation / scale are animated. */
object LtvMotion {
    val standard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val emphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasizedAccel = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val FOCUS_MS = 150
    const val PANEL_IN_MS = 220
    const val PANEL_OUT_MS = 160
    const val BANNER_IN_MS = 200
    const val BANNER_HOLD_MS = 4000L
    const val ZAP_TICK_MS = 90
    const val ZAP_COMMIT_MS = 600L
    const val NUMBER_COMMIT_MS = 1500L
    const val LOGO_FADE_MS = 180
    const val TOAST_FADE_MS = 200
    const val TOAST_HOLD_MS = 3000L
    const val EXIT_HINT_MS = 2500L
    const val BUFFERING_DELAY_MS = 300L

    fun <T> focus() = tween<T>(FOCUS_MS, easing = standard)
    fun <T> panelIn() = tween<T>(PANEL_IN_MS, easing = emphasizedDecel)
    fun <T> panelOut() = tween<T>(PANEL_OUT_MS, easing = emphasizedAccel)
}
