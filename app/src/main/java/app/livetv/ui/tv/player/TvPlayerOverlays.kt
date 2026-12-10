package app.livetv.ui.tv.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Channel
import app.livetv.data.Lineup
import app.livetv.data.isHd
import app.livetv.data.isRadio
import app.livetv.player.PlayerStats
import app.livetv.player.Quality
import app.livetv.player.resolutionLabel
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.DotsLoader
import app.livetv.ui.common.Heart
import app.livetv.ui.common.KeyCap
import app.livetv.ui.common.KeyHint
import app.livetv.ui.common.LText
import app.livetv.ui.common.LiveTag
import app.livetv.ui.common.ResBadge
import app.livetv.ui.common.Signal
import app.livetv.ui.common.SignalBars
import app.livetv.ui.common.ToastPill
import app.livetv.ui.common.ts
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.glass
import app.livetv.ui.theme.rowFocus
import app.livetv.ui.theme.buttonFocus
import java.text.NumberFormat
import java.util.Locale

/** Everything the overlays draw, gathered once per frame by the screen. */
data class OverlayModel(
    val ui: TvPlayerUi,
    val lineup: Lineup,
    val link: Int,
    val linkCount: Int,
    val height: Int,
    val signal: Signal,
    val qualityLabel: String,
    val infoItems: List<InfoItem>,
    val linkSignal: (Int) -> Signal,
    val numberPreview: (String) -> String,
    val stats: () -> PlayerStats?,
)

private val Channel.curLinksLabel get() = streams.size

fun resLabelFor(ch: Channel, height: Int, linkHeight: Int): String = when {
    height > 0 -> resolutionLabel(height)
    linkHeight > 0 -> resolutionLabel(linkHeight)
    ch.isHd -> "720p HD"
    else -> ""
}

/** All overlay layers in z-order (HANDOVER §4.1). The video is drawn underneath by the caller. */
@Composable
fun BoxScope.TvOverlays(m: OverlayModel) {
    val cur = m.ui.current ?: return
    val ch = cur.channel
    val linkStream = ch.streams.getOrNull(m.link)
    val res = resLabelFor(ch, m.height, linkStream?.height ?: 0)

    if (ch.isRadio) RadioScene(ch)
    if (m.ui.buffering && m.ui.overlay !is Overlay.Error) BufferingLayer(ch)

    when (val o = m.ui.overlay) {
        Overlay.Banner -> if (!m.ui.buffering) Banner(m, cur, res)
        is Overlay.Zap -> ZapTicker(m.lineup, o)
        is Overlay.Switcher -> Switcher(m, o)
        is Overlay.Info -> InfoPanel(m, o, res)
        is Overlay.Number -> NumberBox(o.digits, m.numberPreview(o.digits))
        is Overlay.Error -> ErrorCard(cur, o.focus)
        Overlay.ExitHint -> ExitHint()
        Overlay.None -> Unit
    }
    m.ui.toast?.let { t ->
        ToastPill(t, Modifier.align(Alignment.TopCenter).padding(top = 24.dp))
    }
}

// ---------------------------------------------------------------------------------------- 2. banner

@Composable
private fun BoxScope.Banner(m: OverlayModel, cur: Lineup.Entry, res: String) {
    val ch = cur.channel
    val prev = m.lineup.zap(cur, -1)
    val next = m.lineup.zap(cur, 1)
    val fav = ch.id in m.ui.favorites
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp).background(LtvColors.scrimBottom))
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ChannelTile(ch, 104.dp, 65.dp, 8.dp, monogramSize = 28.sp)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${cur.number}", color = LtvColors.accent, style = ts(15.sp, 800, tnum = true))
                        LiveTag()
                        LText(ch.category, ts(13.sp, 600), LtvColors.textSecondary)
                    }
                    LText(ch.name, ts(32.sp, 800, -0.02f, lineHeight = 34.sp), LtvColors.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (res.isNotEmpty()) ResBadge(res)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            SignalBars(m.signal, 12.dp)
                            Text(m.signal.label, color = LtvColors.textPrimary, style = ts(12.sp, 600))
                        }
                        Text("Link ${m.link + 1} of ${ch.curLinksLabel}", color = LtvColors.textSecondary, style = ts(12.sp, 600))
                        if (fav) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Heart(11.dp)
                            Text("Favorite", color = LtvColors.textSecondary, style = ts(12.sp, 600))
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NeighbourLine(prev, "▲")
                NeighbourLine(next, "▼")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val progress = remember(m.ui.bannerId) { Animatable(1f) }
            LaunchedEffect(m.ui.bannerId) {
                progress.animateTo(0f, tween(TvPlayerMachine.BANNER_HOLD_MS.toInt(), easing = LinearEasing))
            }
            Box(
                Modifier.weight(1f).height(2.dp).background(Color.White.copy(alpha = .12f), RoundedCornerShape(1.dp))
                    .drawWithContent {
                        drawRoundRect(LtvColors.accent, size = Size(size.width * progress.value, size.height), cornerRadius = CornerRadius(size.height / 2))
                    },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                KeyHint("OK", "Channel list")
                KeyHint("▶", "Info & links")
                KeyHint("HOLD OK", "Favorite")
            }
        }
    }
}

@Composable
private fun NeighbourLine(e: Lineup.Entry, key: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("${e.number}", color = LtvColors.textTertiary, style = ts(12.sp, 500, tnum = true))
        LText(e.channel.name, ts(12.sp, 500), LtvColors.textRow, Modifier.widthIn(max = 190.dp))
        KeyCap(key)
    }
}

// ---------------------------------------------------------------------------------------- 3. switcher

@Composable
private fun BoxScope.Switcher(m: OverlayModel, o: Overlay.Switcher) {
    val cur = m.ui.current ?: return
    val cats = m.lineup.categories
    val catName = cats.getOrElse(o.category) { "" }
    val list = m.lineup.inCategory(catName)
    Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(740.dp).background(LtvColors.scrimEdge(true)))

    // live pill over the video
    Row(
        Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 24.dp).height(30.dp)
            .background(Color(0xDB0C0D11), RoundedCornerShape(50)).border(0.5.dp, LtvColors.hairline, RoundedCornerShape(50))
            .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LiveTag()
        LText("${cur.number} · ${cur.channel.name}", ts(13.sp, 700, tnum = true), LtvColors.textPrimary, Modifier.widthIn(max = 260.dp))
        SignalBars(m.signal, 11.dp)
    }

    Row(
        Modifier.align(Alignment.CenterStart).fillMaxHeight().width(540.dp)
            .background(LtvColors.scrimPanel)
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .05f), .3f to Color.Transparent))
            .drawBehind { drawRect(LtvColors.hairline, Offset(size.width - 0.5.dp.toPx(), 0f), Size(0.5.dp.toPx(), size.height)) }
            .padding(start = 24.dp, top = 24.dp, end = 20.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // categories column
        Column(
            Modifier.width(150.dp).fillMaxHeight()
                .drawBehind { drawRect(Color.White.copy(alpha = .07f), Offset(size.width - 0.5.dp.toPx(), 0f), Size(0.5.dp.toPx(), size.height)) }
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(Modifier.height(24.dp).padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
                Text("CATEGORIES", color = LtvColors.textTertiary, style = ts(11.sp, 700, 0.12f))
            }
            cats.forEachIndexed { i, name ->
                val sel = i == o.category
                val foc = sel && o.onCategories
                Row(
                    Modifier.fillMaxWidth().height(26.dp)
                        .rowFocus(foc, 6.dp, 1.03f, if (sel) LtvColors.accentTint else Color.Transparent)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(4.dp).background(if (sel) LtvColors.accent else Color.Transparent, RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(6.dp))
                    LText(
                        name, ts(13.sp, if (sel) 700 else 500),
                        if (foc) LtvColors.textPrimary else if (sel) LtvColors.accent else LtvColors.textSecondary,
                        Modifier.weight(1f),
                    )
                    Text("${m.lineup.count(name)}", color = LtvColors.textTertiary, style = ts(12.sp, 500, tnum = true))
                }
            }
        }
        // channel column
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LText(catName, ts(20.sp, 800), LtvColors.textPrimary)
                    val range = m.lineup.numberRange(catName)
                    val n = list.size
                    val sub = "$n ${if (n == 1) "channel" else "channels"}" +
                        (range?.let { r -> " · " + if (r.first == r.last) "${r.first}" else "${r.first}–${r.last}" } ?: "")
                    Text(sub, color = LtvColors.textTertiary, style = ts(12.sp, 500, tnum = true))
                }
                Text("${o.index + 1} of ${list.size}", color = LtvColors.textTertiary, style = ts(12.sp, 500, tnum = true))
            }
            val start = (o.index - 4).coerceAtMost(list.size - 9).coerceAtLeast(0)
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp)
                    .graphicsLayer { alpha = 0.99f }
                    .drawWithContent {
                        drawContent()
                        if (start > 0) drawRect(
                            Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, endY = 16.dp.toPx()),
                            size = Size(size.width, 16.dp.toPx()),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                list.subList(start, (start + 9).coerceAtMost(list.size)).forEachIndexed { j, e ->
                    val idx = start + j
                    SwitcherRow(
                        e, focused = !o.onCategories && idx == o.index,
                        playing = e.channel.id == cur.channel.id,
                        fav = e.channel.id in m.ui.favorites,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .drawBehind { drawRect(Color.White.copy(alpha = .07f), size = Size(size.width, 0.5.dp.toPx())) }
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                KeyHint("▲▼", "Browse")
                if (o.onCategories) KeyHint("▶", "Channels") else KeyHint("◀", "Categories")
                KeyHint("BACK", "Close")
            }
        }
    }
}

@Composable
private fun SwitcherRow(e: Lineup.Entry, focused: Boolean, playing: Boolean, fav: Boolean) {
    val ch = e.channel
    Row(
        Modifier.fillMaxWidth().height(40.dp)
            .rowFocus(focused, 8.dp, 1.03f, if (playing) LtvColors.accentTint else Color.Transparent)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "${e.number}", Modifier.widthIn(min = 26.dp, max = 38.dp),
            color = if (playing) LtvColors.accent else if (focused) LtvColors.textPrimary else LtvColors.textTertiary,
            style = ts(14.sp, 700, tnum = true), maxLines = 1,
        )
        ChannelTile(ch, 48.dp, 30.dp, 5.dp, monogramSize = 13.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LText(ch.name, ts(14.sp, if (focused) 700 else 600), if (focused) LtvColors.textPrimary else LtvColors.textRow)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (ch.isHd) ResBadge("HD", 10.sp, color = LtvColors.textSecondary)
                Text(ch.linksLabel(), color = LtvColors.textTertiary, style = ts(11.sp, 500))
                if (ch.streams.firstOrNull()?.smooth == false) {
                    SignalBars(Signal.WEAK, 8.dp)
                    Text("May buffer", color = LtvColors.signalWeak, style = ts(11.sp, 500))
                }
                if (fav) Heart(9.dp, LtvColors.textSecondary)
            }
        }
        if (playing && !focused) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            EqIcon(LtvColors.accent)
            Text("Playing", color = LtvColors.accent, style = ts(12.sp, 700))
        }
        if (focused) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                Modifier.height(17.dp).widthIn(min = 22.dp).background(LtvColors.accent, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { Text("OK", color = LtvColors.onAccent, style = ts(10.sp, 800)) }
            Text("Watch", color = LtvColors.textPrimary, style = ts(12.sp, 700))
        }
    }
}

/** Small "▮▮" playing bars. */
@Composable
private fun EqIcon(color: Color) {
    Canvas(Modifier.size(10.dp, 10.dp)) {
        val w = size.width / 5
        listOf(0.6f, 1f, 0.45f).forEachIndexed { i, h ->
            drawRoundRect(color, Offset(i * 2 * w, size.height * (1 - h)), Size(w, size.height * h), CornerRadius(w / 3))
        }
    }
}

// ---------------------------------------------------------------------------------------- 4. zap ticker

@Composable
private fun BoxScope.ZapTicker(lineup: Lineup, o: Overlay.Zap) {
    val prev = lineup.zap(o.target, -1)
    val next = lineup.zap(o.target, 1)
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(210.dp)
        .background(Brush.verticalGradient(0f to Color.Transparent, 1f to LtvColors.bgBase.copy(alpha = .92f))))
    Column(
        Modifier.align(Alignment.BottomStart).padding(24.dp).width(410.dp)
            .glass(RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LText("${prev.number}  ${prev.channel.name}", ts(12.sp, 500, tnum = true), LtvColors.textTertiary)
        val tick = remember(o.tick) { Animatable(0f) }
        LaunchedEffect(o.tick) { tick.snapTo(1f); tick.animateTo(0f, tween(90)) }
        Row(
            Modifier.graphicsLayer { translationY = tick.value * 6.dp.toPx(); alpha = 1f - tick.value * 0.4f },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ChannelTile(o.target.channel, 56.dp, 35.dp, 6.dp, monogramSize = 15.sp)
            Text("${o.target.number}", color = LtvColors.accent, style = ts(20.sp, 800, tnum = true))
            LText(o.target.channel.name, ts(24.sp, 800), LtvColors.textPrimary)
        }
        LText("${next.number}  ${next.channel.name}", ts(12.sp, 500, tnum = true), LtvColors.textTertiary)
        LText("Stop pressing to tune · ${o.target.channel.category}", ts(11.sp, 500), LtvColors.textSecondary, Modifier.padding(top = 2.dp))
    }
}

// ---------------------------------------------------------------------------------------- 5. number entry

@Composable
private fun BoxScope.NumberBox(digits: String, preview: String) {
    Column(
        Modifier.align(Alignment.TopEnd).padding(24.dp).width(150.dp)
            .glass(RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("CHANNEL", color = LtvColors.textTertiary, style = ts(11.sp, 700, 0.12f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(digits, color = LtvColors.textPrimary, style = ts(40.sp, 800, 0.04f, tnum = true, lineHeight = 40.sp))
            Text("_", color = LtvColors.accent, style = ts(40.sp, 800, lineHeight = 40.sp))
        }
        LText(preview, ts(12.sp, 500), LtvColors.textSecondary)
    }
}

// ---------------------------------------------------------------------------------------- 6. buffering

@Composable
private fun BoxScope.BufferingLayer(ch: Channel) {
    Column(
        Modifier.matchParentSize().background(LtvColors.bgBase.copy(alpha = .92f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        ChannelTile(ch, 88.dp, 55.dp, 8.dp, monogramSize = 24.sp)
        LText(ch.name, ts(18.sp, 700), LtvColors.textPrimary)
        DotsLoader(7.dp)
    }
}

// ---------------------------------------------------------------------------------------- 8. all links failed

@Composable
private fun BoxScope.ErrorCard(cur: Lineup.Entry, focus: Int) {
    val ch = cur.channel
    Box(Modifier.matchParentSize().background(LtvColors.bgBase.copy(alpha = .88f)), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            Modifier.width(410.dp)
                .background(LtvColors.surface1, shape)
                .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .05f), .4f to Color.Transparent), shape)
                .border(0.5.dp, LtvColors.hairline, shape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChannelTile(ch, 48.dp, 30.dp, 5.dp, monogramSize = 13.sp, dim = 0.6f)
                Text("${cur.number} · ${ch.category}", color = LtvColors.textTertiary, style = ts(12.sp, 500, tnum = true))
            }
            LText("${ch.name} isn't playing right now", ts(22.sp, 800, lineHeight = 25.sp), LtvColors.textPrimary, maxLines = 2)
            val n = ch.streams.size
            Text(
                "All $n of its links failed. This usually fixes itself within a few minutes. You can try again or watch the next channel."
                    .let { if (n == 1) it.replace("All 1 of its links failed", "Its only link failed") else it },
                color = LtvColors.textSecondary, style = ts(13.sp, 500, lineHeight = 19.5.sp),
            )
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ErrButton("Try again", focus == 0)
                ErrButton("Next channel", focus == 1)
            }
        }
    }
}

@Composable
private fun ErrButton(label: String, focused: Boolean) {
    Box(Modifier.height(38.dp).buttonFocus(focused).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (focused) LtvColors.onAccent else LtvColors.textPrimary, style = ts(14.sp, 800))
    }
}

// ---------------------------------------------------------------------------------------- 9. info / links

@Composable
private fun BoxScope.InfoPanel(m: OverlayModel, o: Overlay.Info, res: String) {
    val cur = m.ui.current ?: return
    val ch = cur.channel
    Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(600.dp).background(LtvColors.scrimEdge(false)))
    Column(
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(360.dp)
            .background(LtvColors.scrimPanel)
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .05f), .3f to Color.Transparent))
            .drawBehind { drawRect(LtvColors.hairline, size = Size(0.5.dp.toPx(), size.height)) }
            .padding(start = 20.dp, top = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChannelTile(ch, 48.dp, 30.dp, 5.dp, monogramSize = 13.sp)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                LText(ch.name, ts(18.sp, 800), LtvColors.textPrimary)
                LText(listOf("${cur.number}", ch.category, res).filter { it.isNotEmpty() }.joinToString(" · "), ts(12.sp, 500, tnum = true), LtvColors.textTertiary)
            }
        }
        // Flatten headers / rows / advanced box into one lazy list; keep the focused row (and the open box) in view.
        val lazyItems = buildList {
            m.infoItems.forEachIndexed { i, item ->
                val head = when (item) {
                    is InfoItem.Link -> if (item.index == 0) "LINKS" else null
                    InfoItem.QualityRow -> "PICTURE"
                    InfoItem.Favorite -> "CHANNEL"
                    else -> null
                }
                if (head != null) add(head)
                add(i)
                if (item == InfoItem.Advanced && o.advanced) add(Unit)
            }
        }
        val list = rememberLazyListState()
        LaunchedEffect(o.index, o.advanced) {
            val target = if (o.advanced && m.infoItems.getOrNull(o.index) == InfoItem.Advanced) lazyItems.lastIndex
            else lazyItems.indexOf(o.index)
            val info = list.layoutInfo
            val vis = info.visibleItemsInfo.firstOrNull { it.index == target }
            val fully = vis != null && vis.offset >= info.viewportStartOffset && vis.offset + vis.size <= info.viewportEndOffset
            if (!fully) {
                if (target <= (info.visibleItemsInfo.firstOrNull()?.index ?: 0)) list.animateScrollToItem((target - 1).coerceAtLeast(0))
                else {
                    val count = info.visibleItemsInfo.size.coerceAtLeast(2)
                    list.animateScrollToItem((target - count + 2).coerceAtLeast(0))
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(lazyItems.size) { li ->
                when (val x = lazyItems[li]) {
                    is String -> Text(x, Modifier.padding(start = 8.dp, top = 7.dp, bottom = 2.dp), color = LtvColors.textTertiary, style = ts(11.sp, 700, 0.12f))
                    is Int -> InfoRow(m, m.infoItems[x], focused = x == o.index)
                    else -> AdvancedBox(m)
                }
            }
        }
        Text(
            "▲▼ Move · OK Select · ◀▶ Change value · BACK Close",
            Modifier.fillMaxWidth()
                .drawBehind { drawRect(Color.White.copy(alpha = .07f), size = Size(size.width, 0.5.dp.toPx())) }
                .padding(start = 8.dp, end = 4.dp, top = 8.dp),
            color = LtvColors.textSecondary, style = ts(11.sp, 500), maxLines = 1, softWrap = false,
        )
    }
}

@Composable
private fun InfoRow(m: OverlayModel, item: InfoItem, focused: Boolean) {
    val ch = m.ui.current!!.channel
    var label = ""
    var value = ""
    var valColor = LtvColors.textSecondary
    var bars: Signal? = null
    when (item) {
        is InfoItem.Link -> {
            val sig = m.linkSignal(item.index)
            bars = sig
            label = "Link ${item.index + 1} · ${sig.label}"
            if (item.index == m.link) { value = "In use"; valColor = LtvColors.accent }
            else value = ch.streams.getOrNull(item.index)?.bestLabel().orEmpty()
        }
        InfoItem.QualityRow -> { label = "Quality"; value = m.qualityLabel; valColor = LtvColors.textPrimary }
        InfoItem.Aspect -> { label = "Aspect ratio"; value = ASPECTS[m.ui.aspect]; valColor = LtvColors.textPrimary }
        InfoItem.Favorite -> {
            val fav = ch.id in m.ui.favorites
            label = if (fav) "Remove from Favorites" else "Add to Favorites"
            value = if (fav) "♥" else "♡"; valColor = LtvColors.accent
        }
        InfoItem.Advanced -> { label = "Advanced info"; value = if ((m.ui.overlay as? Overlay.Info)?.advanced == true) "Shown" else "Hidden" }
    }
    Row(
        Modifier.fillMaxWidth().height(34.dp)
            .rowFocus(focused, 8.dp, 1.02f).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (bars != null) SignalBars(bars, 12.dp)
        LText(label, ts(14.sp, if (focused) 700 else 600), if (focused) LtvColors.textPrimary else LtvColors.textRow, Modifier.weight(1f))
        Text(value, color = valColor, style = ts(12.sp, 600))
    }
}

@Composable
private fun AdvancedBox(m: OverlayModel) {
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1_000); tick++ } }
    val s = remember(tick) { m.stats() }
    val text = if (s == null) "No stream" else buildString {
        val nf = NumberFormat.getIntegerInstance(Locale.US)
        append("${s.type} · ${if (s.height > 0) resolutionLabel(s.height) else "—"} · ${nf.format(s.kbps)} kbps\n")
        append("Link ${s.link} of ${s.linkCount} · ${s.host}\n")
        append("Buffer ${"%.1f".format(Locale.US, s.bufferSec)} s · dropped frames ${s.droppedFrames}")
    }
    Text(
        text,
        Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp).fillMaxWidth()
            .background(LtvColors.surface1, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        color = LtvColors.textSecondary,
        style = ts(11.sp, 500, lineHeight = 17.6.sp).copy(fontFamily = FontFamily.Monospace),
    )
}

// ---------------------------------------------------------------------------------------- 10. radio

@Composable
private fun BoxScope.RadioScene(ch: Channel) {
    Column(
        Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xFF16111F), .7f to Color(0xFF0B0A10), 1f to LtvColors.bgBase)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        ChannelTile(ch, 160.dp, 100.dp, 14.dp, monogramSize = 42.sp)
        LText(ch.name, ts(28.sp, 800, -0.01f), LtvColors.textPrimary)
        Text("Radio · audio only", color = LtvColors.textSecondary, style = ts(13.sp, 500))
        val t = rememberInfiniteTransition(label = "viz")
        Row(Modifier.padding(top = 6.dp).height(48.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(24) { i ->
                val dur = ((0.7f + (i * 7 % 5) * 0.12f) * 1000).toInt()
                val s by t.animateFloat(
                    0.25f, 1f,
                    infiniteRepeatable(tween(dur / 2), RepeatMode.Reverse, androidx.compose.animation.core.StartOffset(((i * 130) % 1000))),
                    label = "b$i",
                )
                Box(
                    Modifier.width(5.dp).height(48.dp)
                        .graphicsLayer { scaleY = s; transformOrigin = TransformOrigin(0.5f, 1f) }
                        .background(LtvColors.accent.copy(alpha = .75f), RoundedCornerShape(2.5.dp)),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------- 11. exit hint

@Composable
private fun BoxScope.ExitHint() {
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp).height(34.dp)
            .background(Color(0xF00C0D11), RoundedCornerShape(50)).border(0.5.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(50))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        KeyCap("BACK")
        Text("Press back again to exit the player", color = LtvColors.textPrimary, style = ts(13.sp, 600))
    }
}

fun qualityLabel(q: Quality): String = q.label

