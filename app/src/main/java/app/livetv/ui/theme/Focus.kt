package app.livetv.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Scale animated with the focus token (150 ms, FastOutSlowIn). Only graphicsLayer, never layout size. */
fun Modifier.focusScale(focused: Boolean, scale: Float): Modifier = composed {
    val s by animateFloatAsState(if (focused) scale else 1f, LtvMotion.focus(), label = "focusScale")
    graphicsLayer { scaleX = s; scaleY = s }
}

private fun DrawScope.roundRectStroke(inset: Float, width: Float, radius: Float, color: Color) {
    drawRoundRect(
        color = color,
        topLeft = Offset(-inset, -inset),
        size = Size(size.width + inset * 2, size.height + inset * 2),
        cornerRadius = CornerRadius(radius + inset),
        style = Stroke(width),
    )
}

/**
 * Focused card (HANDOVER §3.4): scale 1.08, a 2 dp dark gap ring then a 1.5 dp accent ring, a black drop shadow
 * (0 9dp 20dp, ~65%) and a 35% accent glow (20 dp). Shadow and glow are drawn by hand so they look the same on
 * every API level (coloured shadows are ignored below Android 9).
 */
fun Modifier.cardFocus(focused: Boolean, radius: Dp = 8.dp, scale: Float = 1.08f): Modifier = composed {
    val a by animateFloatAsState(if (focused) 1f else 0f, LtvMotion.focus(), label = "cardFocus")
    this
        .focusScale(focused, scale)
        .drawBehind {
            if (a <= 0f) return@drawBehind
            val r = radius.toPx()
            // drop shadow: a few soft layers offset 9 dp down
            val dy = 9.dp.toPx()
            for (i in 1..5) {
                val spread = 4.dp.toPx() * i
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.13f * a),
                    topLeft = Offset(-spread / 2, dy - spread / 2),
                    size = Size(size.width + spread, size.height + spread),
                    cornerRadius = CornerRadius(r + spread / 2),
                )
            }
            // accent glow: 20 dp radial falloff around the card
            for (i in 1..5) {
                val g = 4.dp.toPx() * i
                drawRoundRect(
                    color = LtvColors.accent.copy(alpha = 0.07f * a * (6 - i) / 5f),
                    topLeft = Offset(-g, -g),
                    size = Size(size.width + 2 * g, size.height + 2 * g),
                    cornerRadius = CornerRadius(r + g),
                )
            }
        }
        .drawWithContent {
            drawContent()
            if (a <= 0f) return@drawWithContent
            val r = radius.toPx()
            val gap = 2.dp.toPx()
            val ring = 1.5.dp.toPx()
            roundRectStroke(gap / 2, gap, r, LtvColors.bgBase.copy(alpha = a))
            roundRectStroke(gap + ring / 2, ring, r, LtvColors.accent.copy(alpha = a))
        }
}

/** Focused row (switcher, settings, info): surface.focus fill, 1.5 dp accent ring, scale 1.03. */
fun Modifier.rowFocus(focused: Boolean, radius: Dp = 8.dp, scale: Float = 1.03f, idle: Color = Color.Transparent): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .focusScale(focused, scale)
        .background(if (focused) LtvColors.surfaceFocus else idle, shape)
        .then(if (focused) Modifier.border(1.5.dp, LtvColors.accent, shape) else Modifier)
}

/** Focused button: accent fill with on.accent text, scale 1.06 and the focus shadow. */
fun Modifier.buttonFocus(focused: Boolean, shape: RoundedCornerShape = LtvShapes.pill): Modifier = composed {
    this
        .focusScale(focused, 1.06f)
        .drawBehind {
            if (!focused) return@drawBehind
            for (i in 1..4) {
                val spread = 4.dp.toPx() * i
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.12f),
                    topLeft = Offset(-spread / 2, 9.dp.toPx() - spread / 2),
                    size = Size(size.width + spread, size.height + spread),
                    cornerRadius = CornerRadius(size.height / 2 + spread / 2),
                )
            }
        }
        .background(if (focused) LtvColors.accent else LtvColors.surface3, shape)
}

/** Glass without blur (default everywhere): top highlight + 90% panel fill + 1 px hairline. */
fun Modifier.glass(shape: RoundedCornerShape, hairline: Dp = 0.5.dp): Modifier = this
    .background(LtvColors.scrimPanel, shape)
    .background(Brush.verticalGradient(0f to LtvColors.highlight, .35f to Color.Transparent), shape)
    .border(hairline, LtvColors.hairline, shape)
