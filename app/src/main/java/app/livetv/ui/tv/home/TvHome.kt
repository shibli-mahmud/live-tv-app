package app.livetv.ui.tv.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Lineup
import app.livetv.data.isHd
import app.livetv.data.notSmooth
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.LText
import app.livetv.ui.common.LiveTag
import app.livetv.ui.common.ToastPill
import app.livetv.ui.common.ts
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.buttonFocus
import app.livetv.ui.theme.cardFocus

/** TV Home (HANDOVER §4.3): hero with the muted live preview, then rows. Keys come from MainActivity. */
@Composable
fun TvHome(home: TvHomeMachine, previewOn: Boolean, status: String? = null, video: @Composable () -> Unit) {
    val ui by home.ui.collectAsState()
    Box(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        Hero(ui, home.heroActions, previewOn, video)
        val start = if (ui.row >= 2) ui.row - 2 else 0
        Column(Modifier.fillMaxWidth().padding(top = 274.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ui.rows.drop(start).take(2).forEachIndexed { j, row ->
                val r = start + j + 1
                key(row.title) { HomeRowView(row, focusedCol = if (ui.row == r) ui.col(r) else -1, rememberedCol = ui.col(r)) }
            }
        }
        ui.toast?.let { ToastPill(it, Modifier.align(Alignment.TopCenter).padding(top = 24.dp)) }
        status?.let {
            Text(
                it, Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = 32.dp)
                    .background(LtvColors.surface1.copy(alpha = .85f), androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp),
                color = LtvColors.textSecondary, style = ts(12.sp, 600, tnum = true),
            )
        }
    }
}

@Composable
private fun Hero(ui: TvHomeUi, actions: List<HeroAction>, previewOn: Boolean, video: @Composable () -> Unit) {
    val hero = ui.hero
    Box(Modifier.fillMaxWidth().height(300.dp)) {
        if (previewOn && hero != null) video()
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to LtvColors.bgBase.copy(alpha = .95f), .4f to LtvColors.bgBase.copy(alpha = .8f), .75f to Color.Transparent)))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(0f to Color.Transparent, 1f to LtvColors.bgBase)))
        if (previewOn && hero != null) Row(
            Modifier.align(Alignment.TopEnd).padding(24.dp).background(Color(0xCC0C0D11), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            MutedIcon()
            Text("Live preview · muted", color = LtvColors.textSecondary, style = ts(11.sp, 600))
        }
        Column(Modifier.padding(start = 48.dp, top = 60.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (hero != null) {
                Text(if (ui.heroIsLast) "CONTINUE WATCHING" else "WATCH NOW", color = LtvColors.accent, style = ts(12.sp, 700, 0.12f))
                LText(hero.channel.name, ts(40.sp, 800, -0.02f, lineHeight = 42.sp), LtvColors.textPrimary, Modifier.width(410.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    LiveTag(17.dp, 10.sp)
                    Text("${hero.number} · ${hero.channel.category}", color = LtvColors.textSecondary, style = ts(13.sp, 500, tnum = true))
                }
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.forEachIndexed { i, a ->
                    val f = ui.row == 0 && ui.heroCol == i
                    val label = if (a == HeroAction.CONTINUE && !ui.heroIsLast) "▶  Watch" else a.label
                    Box(Modifier.height(38.dp).buttonFocus(f).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (f) LtvColors.onAccent else LtvColors.textPrimary, style = ts(14.sp, 800))
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeRowView(row: HomeRow, focusedCol: Int, rememberedCol: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(row.title, Modifier.padding(start = 48.dp), color = LtvColors.textPrimary, style = ts(15.sp, 700))
        val state = rememberLazyListState(initialFirstVisibleItemIndex = windowStart(rememberedCol, row.items.size))
        LaunchedEffect(rememberedCol) { state.animateScrollToItem(windowStart(rememberedCol, row.items.size)) }
        LazyRow(
            Modifier.fillMaxWidth().height(106.dp),
            state = state,
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            userScrollEnabled = false,
        ) {
            itemsIndexed(row.items, key = { _, e -> e.channel.id }, contentType = { _, _ -> 0 }) { i, e ->
                HomeCard(e, focused = i == focusedCol)
            }
        }
    }
}

/** First card of the visible window, like the prototype: keep the focused card third from the left. */
private fun windowStart(col: Int, size: Int) = (col - 2).coerceAtMost(size - 6).coerceAtLeast(0)

@Composable
private fun HomeCard(e: Lineup.Entry, focused: Boolean) {
    val ch = e.channel
    Column(Modifier.width(120.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.cardFocus(focused, 8.dp)) {
            ChannelTile(ch, 120.dp, 75.dp, 8.dp, monogramSize = 26.sp)
            if (ch.isHd) Box(
                Modifier.align(Alignment.TopEnd).padding(5.dp).background(LtvColors.bgBase.copy(alpha = .75f), RoundedCornerShape(3.dp)).padding(horizontal = 3.5.dp),
            ) { Text("HD", color = LtvColors.textPrimary, style = ts(9.sp, 800)) }
            if (ch.notSmooth) Box(
                Modifier.align(Alignment.BottomStart).padding(3.5.dp).size(9.dp).background(LtvColors.bgBase.copy(alpha = .75f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(6.dp).background(LtvColors.signalWeak, CircleShape)) }
        }
        LText(ch.name, ts(12.sp, if (focused) 700 else 600), if (focused) LtvColors.textPrimary else LtvColors.textSecondary)
    }
}

@Composable
private fun MutedIcon() {
    Canvas(Modifier.size(10.dp)) {
        val u = size.width / 24f
        val p = Path().apply {
            moveTo(4 * u, 9 * u); lineTo(4 * u, 15 * u); lineTo(8 * u, 15 * u); lineTo(13 * u, 19 * u)
            lineTo(13 * u, 5 * u); lineTo(8 * u, 9 * u); close()
        }
        drawPath(p, LtvColors.textSecondary)
        drawLine(LtvColors.textSecondary, Offset(17 * u, 9 * u), Offset(21 * u, 15 * u), 2 * u, StrokeCap.Round)
        drawLine(LtvColors.textSecondary, Offset(21 * u, 9 * u), Offset(17 * u, 15 * u), 2 * u, StrokeCap.Round)
    }
}
