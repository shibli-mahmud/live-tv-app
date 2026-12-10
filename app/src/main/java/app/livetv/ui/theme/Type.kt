package app.livetv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.livetv.R

val Manrope = FontFamily(
    Font(R.font.manrope_400, FontWeight.Normal),
    Font(R.font.manrope_500, FontWeight.Medium),
    Font(R.font.manrope_600, FontWeight.SemiBold),
    Font(R.font.manrope_700, FontWeight.Bold),
    Font(R.font.manrope_800, FontWeight.ExtraBold),
)

val NotoBengali = FontFamily(
    Font(R.font.noto_sans_bengali_400, FontWeight.Normal),
    Font(R.font.noto_sans_bengali_500, FontWeight.Medium),
    Font(R.font.noto_sans_bengali_600, FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali_700, FontWeight.Bold),
)

/** Type scale (HANDOVER §3.2). TV px / 2 = sp; phone values are already sp. */
@Immutable
data class LtvType(
    val display: TextStyle,
    val headline: TextStyle,
    val titleLarge: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val eyebrow: TextStyle,
    val numeral: TextStyle,
)

private fun style(size: TextUnit, weight: Int, tracking: Float = 0f, tnum: Boolean = false) = TextStyle(
    fontFamily = Manrope,
    fontSize = size,
    fontWeight = FontWeight(weight),
    letterSpacing = tracking.em,
    fontFeatureSettings = if (tnum) "tnum" else null,
)

val TvType = LtvType(
    display = style(32.sp, 800, -0.02f),
    headline = style(24.sp, 800, -0.01f),
    titleLarge = style(18.sp, 700),
    title = style(15.sp, 700),
    body = style(13.sp, 500),
    label = style(12.sp, 700, 0.04f),
    eyebrow = style(12.sp, 700, 0.12f),
    numeral = style(14.sp, 700, tnum = true),
)

val PhoneType = LtvType(
    display = style(32.sp, 800, -0.02f),
    headline = style(26.sp, 800, -0.01f),
    titleLarge = style(20.sp, 700),
    title = style(17.sp, 700),
    body = style(15.sp, 500),
    label = style(13.sp, 700, 0.04f),
    eyebrow = style(13.sp, 700, 0.12f),
    numeral = style(15.sp, 700, tnum = true),
)

val LocalLtvType = staticCompositionLocalOf { TvType }
val LocalIsTv = staticCompositionLocalOf { true }

private val bengali = Regex("[ঀ-৿]")

fun String.hasBangla(): Boolean = bengali.containsMatchIn(this)

/**
 * Bangla text uses Noto Sans Bengali, line height x1.15 and weight capped at 600 (HANDOVER §3.2).
 * Latin text keeps Manrope.
 */
fun TextStyle.forText(text: String): TextStyle {
    if (!text.hasBangla()) return this
    val w = fontWeight?.weight ?: 400
    val lh = if (fontSize.isSp) (fontSize.value * 1.15f * 1.3f).sp else lineHeight
    return copy(fontFamily = NotoBengali, fontWeight = FontWeight(minOf(w, 600)), lineHeight = lh, letterSpacing = 0.em)
}
