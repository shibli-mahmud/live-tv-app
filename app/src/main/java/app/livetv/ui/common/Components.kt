package app.livetv.ui.common

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.livetv.data.Channel
import app.livetv.data.monogramColorIndex
import app.livetv.data.monogramInitials
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.LtvMotion
import app.livetv.ui.theme.Manrope
import app.livetv.ui.theme.forText
import app.livetv.ui.theme.glass
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Text that switches to Noto Sans Bengali for Bangla, single line with ellipsis by default. */
@Composable
fun LText(
    text: String,
    style: TextStyle,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    size: TextUnit = TextUnit.Unspecified,
    weight: Int? = null,
) {
    var s = style
    if (size != TextUnit.Unspecified) s = s.copy(fontSize = size)
    if (weight != null) s = s.copy(fontWeight = FontWeight(weight))
    Text(text, modifier, color = color, style = s.forText(text), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Manrope text at an explicit size/weight (most design values are given this way). */
fun ts(size: TextUnit, weight: Int, tracking: Float = 0f, tnum: Boolean = false, lineHeight: TextUnit = TextUnit.Unspecified) = TextStyle(
    fontFamily = Manrope, fontSize = size, fontWeight = FontWeight(weight), letterSpacing = tracking.em,
    fontFeatureSettings = if (tnum) "tnum" else null, lineHeight = lineHeight,
)

/** CSS-style "160deg" linear gradient across a box. */
fun cssLinearGradient(deg: Float, size: Size, from: Color, to: Color): Brush {
    val rad = Math.toRadians(deg.toDouble())
    val dx = sin(rad).toFloat()
    val dy = -cos(rad).toFloat()
    val len = abs(size.width * dx) + abs(size.height * dy)
    val c = Offset(size.width / 2, size.height / 2)
    val half = Offset(dx * len / 2, dy * len / 2)
    return Brush.linearGradient(listOf(from, to), start = c - half, end = c + half)
}

/** Monogram: initials on the name's gradient (HANDOVER §2.3). */
@Composable
fun Monogram(name: String, modifier: Modifier = Modifier, fontSize: TextUnit) {
    val (a, b) = LtvColors.monogramGradients[monogramColorIndex(name)]
    Box(
        modifier.drawBehind { drawRect(cssLinearGradient(160f, size, a, b)) },
        contentAlignment = Alignment.Center,
    ) {
        Text(monogramInitials(name), color = Color.White.copy(alpha = .92f), style = ts(fontSize, 800))
    }
}

/**
 * Channel logo tile: monogram while loading / when missing; the logo fades in (180 ms) over a neutral #1B1E25 tile,
 * drawn with ContentScale.Fit and 12% padding. Decoded at display size.
 */
@Composable
fun ChannelTile(
    channel: Channel,
    width: Dp,
    height: Dp,
    radius: Dp,
    modifier: Modifier = Modifier,
    monogramSize: TextUnit = (height.value * 0.43f).sp,
    dim: Float = 1f,
) {
    val shape = RoundedCornerShape(radius)
    var loaded by remember(channel.logo) { mutableStateOf(false) }
    val a by animateFloatAsState(if (loaded) 1f else 0f, tween(LtvMotion.LOGO_FADE_MS), label = "logo")
    val density = LocalDensity.current
    val ctx = LocalContext.current
    Box(
        modifier
            .size(width, height)
            .alpha(dim)
            .clip(shape)
            .border(0.5.dp, Color.White.copy(alpha = .08f), shape),
    ) {
        if (a < 1f) Monogram(channel.name, Modifier.fillMaxSize().alpha(1f - a), monogramSize)
        if (channel.logo.isNotBlank()) {
            val req = remember(channel.logo) {
                val wPx = with(density) { width.roundToPx() }
                val hPx = with(density) { height.roundToPx() }
                ImageRequest.Builder(ctx).data(channel.logo).size(wPx, hPx).build()
            }
            Box(Modifier.fillMaxSize().alpha(a).background(LtvColors.tileBg))
            AsyncImage(
                model = req,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize().padding(horizontal = width * 0.12f, vertical = height * 0.12f).alpha(a),
            )
        }
    }
}

enum class Signal(val label: String, val bars: Int) { SMOOTH("Smooth", 3), OK("OK", 2), WEAK("Weak", 1) }

/** Three signal bars (26x24 px design at TV, scaled by [height]). */
@Composable
fun SignalBars(signal: Signal, height: Dp = 12.dp, modifier: Modifier = Modifier) {
    val color = when (signal) {
        Signal.SMOOTH -> LtvColors.signalSmooth
        Signal.OK -> LtvColors.signalOk
        Signal.WEAK -> LtvColors.signalWeak
    }
    Canvas(modifier.size(height * 26f / 24f, height)) {
        val u = size.height / 24f
        val bars = listOf(Triple(0f, 14f, 10f), Triple(10f, 8f, 16f), Triple(20f, 1f, 23f))
        bars.forEachIndexed { i, (x, y, h) ->
            drawRoundRect(
                color = if (i < signal.bars) color else LtvColors.signalOff,
                topLeft = Offset(x * u, y * u), size = Size(6f * u, h * u), cornerRadius = CornerRadius(1.5f * u),
            )
        }
    }
}

/** Accent LIVE tag. TV: 36 px tall, 22 px/800, radius 8 px. */
@Composable
fun LiveTag(height: Dp = 18.dp, fontSize: TextUnit = 11.sp, radius: Dp = 4.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.height(height).background(LtvColors.accent, RoundedCornerShape(radius)).padding(horizontal = height / 3),
        contentAlignment = Alignment.Center,
    ) { Text("LIVE", color = LtvColors.onAccent, style = ts(fontSize, 800, 0.06f)) }
}

/** Resolution / HD badge: 1.5 px #8A909C border, radius 6 px, 22 px/800. */
@Composable
fun ResBadge(text: String, fontSize: TextUnit = 11.sp, modifier: Modifier = Modifier, color: Color = LtvColors.textPrimary) {
    Box(
        modifier.border(0.75.dp, LtvColors.textTertiary, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = ts(fontSize, 800)) }
}

/** Remote key cap: 1.5 px #3A404D border, radius 8 px, 20 px/800. */
@Composable
fun KeyCap(text: String, fontSize: TextUnit = 10.sp, modifier: Modifier = Modifier, color: Color = LtvColors.textSecondary) {
    Box(
        modifier.border(0.75.dp, LtvColors.keyCap, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = ts(fontSize, 800)) }
}

/** Key cap + label hint, e.g. [OK] Channel list. */
@Composable
fun KeyHint(key: String, label: String, fontSize: TextUnit = 12.sp, keySize: TextUnit = 10.sp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        KeyCap(key, keySize)
        Text(label, color = LtvColors.textSecondary, style = ts(fontSize, 500))
    }
}

/** Glass panel (no blur): 90% fill, top highlight, hairline. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, radius: Dp = 12.dp, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.glass(RoundedCornerShape(radius)), content = content)
}

/** Status pill: 64 px tall glass pill, 26 px/600 text, 10 px accent dot. */
@Composable
fun ToastPill(text: String, modifier: Modifier = Modifier, height: Dp = 32.dp, fontSize: TextUnit = 13.sp) {
    Row(
        modifier.height(height).glass(RoundedCornerShape(50)).padding(horizontal = height * 0.45f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(height * 0.25f),
    ) {
        Box(Modifier.size(height * 10f / 64f).background(LtvColors.accent, CircleShape))
        LText(text, ts(fontSize, 600), LtvColors.textPrimary)
    }
}

/** Filled heart (favorite). */
@Composable
fun Heart(size: Dp, color: Color = LtvColors.accent, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size * 24f / 22f, size)) {
        val sx = this.size.width / 24f
        val sy = this.size.height / 22f
        val p = Path().apply {
            moveTo(12f * sx, 20.5f * sy)
            cubicTo(12f * sx, 20.5f * sy, 2f * sx, 14.4f * sy, 2f * sx, 7.6f * sy)
            cubicTo(2f * sx, 2.9f * sy, 8.6f * sx, 1.4f * sy, 12f * sx, 5.3f * sy)
            cubicTo(15.4f * sx, 1.4f * sy, 22f * sx, 2.9f * sy, 22f * sx, 7.6f * sy)
            cubicTo(22f * sx, 14.4f * sy, 12f * sx, 20.5f * sy, 12f * sx, 20.5f * sy)
            close()
        }
        drawPath(p, color)
    }
}

/** Three pulsing accent dots (1 s cycle, 0.15 s stagger) — the only loader in the app. */
@Composable
fun DotsLoader(dot: Dp = 7.dp, modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "dots")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(dot)) {
        repeat(3) { i ->
            val a by t.animateFloat(
                initialValue = 0.3f, targetValue = 0.3f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.keyframes {
                        durationMillis = 1000
                        0.3f at 0
                        1f at 300
                        0.3f at 600
                    },
                    initialStartOffset = androidx.compose.animation.core.StartOffset(i * 150),
                ),
                label = "dot$i",
            )
            Box(Modifier.size(dot).alpha(a).background(LtvColors.accent, CircleShape))
        }
    }
}
