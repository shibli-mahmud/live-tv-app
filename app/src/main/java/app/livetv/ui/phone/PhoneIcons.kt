package app.livetv.ui.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.livetv.ui.theme.LtvColors

/** Line icons from the phone prototype's inline SVGs (24-unit viewBox). */
enum class PIcon { SEARCH, SETTINGS, BACK, INFO, LIST, ROTATE, PLAY, HEART, CLOSE, MIC, DRAG }

@Composable
fun PhoneIcon(icon: PIcon, size: Dp = 22.dp, color: Color = LtvColors.textPrimary, fill: Color? = null, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = this.size.width / 24f
        val st = Stroke(width = 2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(block: Path.() -> Unit) = Path().apply(block)
        fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 2f) =
            drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), w * u, StrokeCap.Round)
        when (icon) {
            PIcon.SEARCH -> { drawCircle(color, 7 * u, Offset(11 * u, 11 * u), style = st); line(16.5f, 16.5f, 21f, 21f) }
            PIcon.SETTINGS -> {
                drawCircle(color, 3 * u, Offset(12 * u, 12 * u), style = st)
                line(12f, 2f, 12f, 5f); line(12f, 19f, 12f, 22f); line(2f, 12f, 5f, 12f); line(19f, 12f, 22f, 12f)
                line(4.9f, 4.9f, 7f, 7f); line(17f, 17f, 19.1f, 19.1f); line(4.9f, 19.1f, 7f, 17f); line(17f, 7f, 19.1f, 4.9f)
            }
            PIcon.BACK -> drawPath(p { moveTo(15 * u, 5 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 19 * u) }, color, style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            PIcon.INFO -> { drawCircle(color, 9 * u, Offset(12 * u, 12 * u), style = st); line(12f, 11f, 12f, 17f, 2.2f); line(12f, 7.5f, 12f, 8f, 2.2f) }
            PIcon.LIST -> { line(4f, 6f, 20f, 6f, 2.2f); line(4f, 12f, 20f, 12f, 2.2f); line(4f, 18f, 14f, 18f, 2.2f) }
            PIcon.ROTATE -> {
                val s2 = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(p { moveTo(4 * u, 9 * u); lineTo(4 * u, 4 * u); lineTo(9 * u, 4 * u) }, color, style = s2)
                drawPath(p { moveTo(20 * u, 15 * u); lineTo(20 * u, 20 * u); lineTo(15 * u, 20 * u) }, color, style = s2)
                drawPath(p { moveTo(15 * u, 4 * u); lineTo(20 * u, 4 * u); lineTo(20 * u, 9 * u) }, color, style = s2)
                drawPath(p { moveTo(9 * u, 20 * u); lineTo(4 * u, 20 * u); lineTo(4 * u, 15 * u) }, color, style = s2)
            }
            PIcon.PLAY -> drawPath(p { moveTo(7 * u, 4 * u); lineTo(20 * u, 12 * u); lineTo(7 * u, 20 * u); close() }, color)
            PIcon.HEART -> {
                val h = p {
                    moveTo(12 * u, 21.5f * u)
                    cubicTo(12 * u, 21.5f * u, 2 * u, 15.4f * u, 2 * u, 8.6f * u)
                    cubicTo(2 * u, 3.9f * u, 8.6f * u, 2.4f * u, 12 * u, 6.3f * u)
                    cubicTo(15.4f * u, 2.4f * u, 22 * u, 3.9f * u, 22 * u, 8.6f * u)
                    cubicTo(22 * u, 15.4f * u, 12 * u, 21.5f * u, 12 * u, 21.5f * u)
                    close()
                }
                if (fill != null) drawPath(h, fill)
                drawPath(h, color, style = Stroke(1.8f * u, join = StrokeJoin.Round))
            }
            PIcon.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            PIcon.MIC -> {
                drawRoundRect(color, Offset(9 * u, 3 * u), androidx.compose.ui.geometry.Size(6 * u, 11 * u), androidx.compose.ui.geometry.CornerRadius(3 * u))
                drawArc(color, 0f, 180f, false, Offset(5.5f * u, 5f * u), androidx.compose.ui.geometry.Size(13 * u, 12 * u), style = st)
                line(12f, 17f, 12f, 21f)
            }
            PIcon.DRAG -> { line(5f, 8f, 19f, 8f); line(5f, 12f, 19f, 12f); line(5f, 16f, 19f, 16f) }
        }
    }
}
