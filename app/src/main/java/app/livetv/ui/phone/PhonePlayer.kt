package app.livetv.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Channel
import app.livetv.data.Lineup
import app.livetv.data.isRadio
import app.livetv.player.PlayerPort
import app.livetv.player.Quality
import app.livetv.player.resolutionLabel
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.DotsLoader
import app.livetv.ui.common.LText
import app.livetv.ui.common.LiveTag
import app.livetv.ui.common.Signal
import app.livetv.ui.common.SignalBars
import app.livetv.ui.common.ts
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.tv.player.ASPECTS
import app.livetv.ui.tv.player.Overlay
import app.livetv.ui.tv.player.TvPlayerMachine
import app.livetv.ui.tv.player.bestLabel
import app.livetv.ui.tv.player.linksLabel
import app.livetv.ui.tv.player.resLabelFor
import app.livetv.ui.tv.player.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

enum class Sheet { NONE, SWITCH, INFO }

/** Phone player (HANDOVER §4.2): portrait = app bar + 16:9 video + list; landscape = full-screen video. */
@Composable
fun PhonePlayer(
    m: TvPlayerMachine,
    port: PlayerPort,
    landscape: Boolean,
    onBack: () -> Unit,
    onRotate: () -> Unit,
    video: @Composable (aspect: Int) -> Unit,
) {
    val ui by m.ui.collectAsState()
    val ps by port.state.collectAsState()
    val sig by port.signal.collectAsState()
    val cur = ui.current ?: return
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    var swCat by rememberSaveable { mutableStateOf(cur.channel.category) }
    val openSwitcher = { swCat = cur.channel.category; m.hideBanner(); sheet = Sheet.SWITCH }
    val openInfo = { m.hideBanner(); sheet = Sheet.INFO }
    val res = resLabelFor(cur.channel, ps.height, cur.channel.streams.getOrNull(ps.link)?.height ?: 0)

    BackHandler(sheet != Sheet.NONE) { sheet = Sheet.NONE }
    BackHandler(sheet == Sheet.NONE) { if (landscape) onRotate() else onBack() }

    Box(Modifier.fillMaxSize().background(if (landscape) Color.Black else LtvColors.bgBase)) {
        if (landscape) {
            VideoArea(m, ui.overlay, ui.buffering, cur, res, sig.toUi(), ps.link, true, openSwitcher, openInfo, onRotate, Modifier.fillMaxSize()) { video(ui.aspect) }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconBtn(PIcon.BACK, "Back to Home", onClick = onBack)
                    LText(cur.channel.category, ts(17.sp, 700), LtvColors.textPrimary, Modifier.weight(1f))
                    IconBtn(PIcon.INFO, "Info and links", onClick = openInfo)
                }
                VideoArea(m, ui.overlay, ui.buffering, cur, res, sig.toUi(), ps.link, false, openSwitcher, openInfo, onRotate, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) { video(ui.aspect) }
                PortraitBody(m, cur, ui.favorites, res, sig.toUi(), ps.link, openSwitcher)
            }
        }
        ui.toast?.let { PhoneToast(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (landscape) 20.dp else 24.dp).widthIn(max = 360.dp)) }
        when (sheet) {
            Sheet.SWITCH -> SheetHost(landscape, fromLeft = true, onDismiss = { sheet = Sheet.NONE }) {
                SwitcherSheet(m.lineup, cur, swCat, ui.favorites, { swCat = it }, { e -> sheet = Sheet.NONE; m.tune(e) }, { sheet = Sheet.NONE })
            }
            Sheet.INFO -> SheetHost(landscape, fromLeft = false, onDismiss = { sheet = Sheet.NONE }) { InfoSheet(m, port, ps.link, ui.quality, ui.aspect) }
            Sheet.NONE -> Unit
        }
    }
}

// ------------------------------------------------------------------------------------------- video + gestures

@Composable
private fun VideoArea(
    m: TvPlayerMachine,
    overlay: Overlay,
    buffering: Boolean,
    cur: Lineup.Entry,
    res: String,
    sig: Signal,
    link: Int,
    landscape: Boolean,
    openSwitcher: () -> Unit,
    openInfo: () -> Unit,
    onRotate: () -> Unit,
    modifier: Modifier,
    video: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var lastTap by remember { mutableLongStateOf(0L) }
    var tapJob by remember { mutableStateOf<Job?>(null) }
    val ch = cur.channel
    Box(
        modifier.background(Color.Black).clip(RoundedCornerShape(0.dp))
            .pointerInput(cur.channel.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = down.position
                    var end = start
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        end = c.position
                        if (!c.pressed) break
                    }
                    val dx = end.x - start.x
                    val dy = end.y - start.y
                    val thr = maxOf(24.dp.toPx(), size.height * 0.12f)
                    when {
                        start.x < size.width * 0.1f && dx > thr && abs(dx) > abs(dy) -> openSwitcher()
                        abs(dy) > thr && abs(dy) > abs(dx) -> m.zapBy(if (dy < 0) 1 else -1)   // swipe up = next
                        abs(dx) < 10.dp.toPx() && abs(dy) < 10.dp.toPx() -> {
                            val now = System.currentTimeMillis()
                            if (now - lastTap < 300) { lastTap = 0; tapJob?.cancel(); m.toggleFavorite() }
                            else {
                                lastTap = now
                                tapJob?.cancel()
                                tapJob = scope.launch { delay(300); m.toggleBanner() }
                            }
                        }
                    }
                }
            },
    ) {
        if (!ch.isRadio) video()
        else PhoneRadio(ch)
        if (buffering && overlay !is Overlay.Error) Column(
            Modifier.matchParentSize().background(LtvColors.bgBase.copy(alpha = .9f)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            LText(ch.name, ts(16.sp, 700), LtvColors.textPrimary)
            DotsLoader(8.dp)
        }
        when (overlay) {
            Overlay.Banner -> if (!buffering) PhoneBanner(cur, res, sig, link, landscape, openSwitcher, onRotate, openInfo)
            is Overlay.Zap -> PhoneZap(m.lineup, overlay)
            is Overlay.Error -> PhoneError(ch, { m.retry() }, { m.nextChannel() })
            else -> Unit
        }
    }
}

@Composable
private fun BoxScope.PhoneBanner(cur: Lineup.Entry, res: String, sig: Signal, link: Int, landscape: Boolean, openSwitcher: () -> Unit, onRotate: () -> Unit, openInfo: () -> Unit) {
    val ch = cur.channel
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to LtvColors.bgBase.copy(alpha = .55f), .45f to LtvColors.bgBase.copy(alpha = .3f), 1f to LtvColors.bgBase.copy(alpha = .92f))))
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().then(if (landscape) Modifier.statusBarsPadding() else Modifier).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LiveTag(24.dp, 12.sp, 6.dp)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconBtn(PIcon.LIST, "Channel list", 40.dp, Color(0xB30C0D11), openSwitcher)
            IconBtn(PIcon.ROTATE, if (landscape) "Rotate to portrait" else "Rotate to landscape", 40.dp, Color(0xB30C0D11), onRotate)
            if (landscape) IconBtn(PIcon.INFO, "Info and links", 40.dp, Color(0xB30C0D11), openInfo)
        }
    }
    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ChannelTile(ch, 64.dp, 40.dp, 8.dp, monogramSize = 15.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${cur.number}  ", color = LtvColors.accent, style = ts(18.sp, 800, tnum = true))
                LText(ch.name, ts(18.sp, 800), LtvColors.textPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (res.isNotEmpty()) Box(Modifier.border(1.dp, LtvColors.textTertiary, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp)) { Text(res, color = LtvColors.textPrimary, style = ts(12.sp, 800)) }
                SignalBars(sig, 13.dp)
                Text("${sig.label} · Link ${link + 1} of ${ch.streams.size}", color = LtvColors.textSecondary, style = ts(12.sp, 500))
            }
        }
    }
}

@Composable
private fun BoxScope.PhoneZap(lineup: Lineup, o: Overlay.Zap) {
    val prev = lineup.zap(o.target, -1)
    val next = lineup.zap(o.target, 1)
    Column(
        Modifier.matchParentSize().background(LtvColors.bgBase.copy(alpha = .55f)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        LText("${prev.number}  ${prev.channel.name}", ts(13.sp, 500, tnum = true), LtvColors.textTertiary)
        val tick = remember(o.tick) { Animatable(1f) }
        LaunchedEffect(o.tick) { tick.animateTo(0f, tween(90)) }
        Row(Modifier.graphicsLayer { translationY = tick.value * 6.dp.toPx(); alpha = 1f - tick.value * .4f }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${o.target.number}", color = LtvColors.accent, style = ts(20.sp, 800, tnum = true))
            LText(o.target.channel.name, ts(24.sp, 800), LtvColors.textPrimary, Modifier.widthIn(max = 260.dp))
        }
        LText("${next.number}  ${next.channel.name}", ts(13.sp, 500, tnum = true), LtvColors.textTertiary)
    }
}

@Composable
private fun BoxScope.PhoneError(ch: Channel, retry: () -> Unit, next: () -> Unit) {
    Column(
        Modifier.matchParentSize().background(LtvColors.bgBase.copy(alpha = .92f)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        LText("${ch.name} isn't playing right now", ts(17.sp, 800), LtvColors.textPrimary, maxLines = 2)
        Text(
            if (ch.streams.size == 1) "Its only link failed. It usually comes back within a few minutes."
            else "All ${ch.streams.size} links failed. It usually comes back within a few minutes.",
            color = LtvColors.textSecondary, style = ts(13.sp, 500),
        )
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Try again", false, retry)
            PillButton("Next channel", true, next)
        }
    }
}

@Composable
private fun PillButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(if (primary) LtvColors.accent else LtvColors.surface3).clickable(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (primary) LtvColors.onAccent else LtvColors.textPrimary, style = ts(14.sp, 800)) }
}

@Composable
private fun BoxScope.PhoneRadio(ch: Channel) {
    Row(
        Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xFF16111F), 1f to LtvColors.bgBase)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
    ) {
        ChannelTile(ch, 96.dp, 60.dp, 12.dp, monogramSize = 24.sp)
        val t = rememberInfiniteTransition(label = "viz")
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(14) { i ->
                val dur = ((0.7f + (i * 7 % 5) * 0.12f) * 1000).toInt()
                val s by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(dur / 2), RepeatMode.Reverse, androidx.compose.animation.core.StartOffset((i * 130) % 1000)), label = "b$i")
                Box(Modifier.width(5.dp).height(48.dp).graphicsLayer { scaleY = s; transformOrigin = TransformOrigin(.5f, 1f) }.background(LtvColors.accent.copy(alpha = .75f), RoundedCornerShape(3.dp)))
            }
        }
    }
}

// ------------------------------------------------------------------------------------------- portrait body

@Composable
private fun PortraitBody(m: TvPlayerMachine, cur: Lineup.Entry, favorites: Set<String>, res: String, sig: Signal, link: Int, openSwitcher: () -> Unit) {
    val ch = cur.channel
    val list = m.lineup.inCategory(ch.category)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = 0)
    LaunchedEffect(cur.channel.id) {
        val i = list.indexOfFirst { it.channel.id == ch.id }
        if (i > 2) state.scrollToItem(i + 1, -120)   // +1: the header item
    }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "info", contentType = "info") {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChannelTile(ch, 64.dp, 40.dp, 8.dp, monogramSize = 15.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LText(ch.name, ts(20.sp, 800), LtvColors.textPrimary)
                        Text("${cur.number} · ${ch.category}", color = LtvColors.textTertiary, style = ts(13.sp, 500, tnum = true))
                    }
                    val fav = ch.id in favorites
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(LtvColors.surface2).clickable(onClickLabel = if (fav) "Remove from Favorites" else "Add to Favorites") { m.toggleFavorite() },
                        contentAlignment = Alignment.Center,
                    ) { PhoneIcon(PIcon.HEART, 22.dp, if (fav) LtvColors.accent else LtvColors.textSecondary, if (fav) LtvColors.accent else null) }
                }
                Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveTag(24.dp, 12.sp, 6.dp)
                    if (res.isNotEmpty()) Box(Modifier.height(24.dp).border(1.dp, Color(0xFF5A606C), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(res, color = LtvColors.textPrimary, style = ts(13.sp, 800))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SignalBars(sig, 15.dp)
                        Text(sig.label, color = LtvColors.textSecondary, style = ts(13.sp, 600))
                    }
                    Text("· Link ${link + 1} of ${ch.streams.size}", color = LtvColors.textSecondary, style = ts(13.sp, 600))
                }
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF1C1F27)).padding(top = 1.dp).background(LtvColors.bgBase).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(ch.category, color = LtvColors.textPrimary, style = ts(15.sp, 700))
                    Text(" · ${list.size} channels", Modifier.weight(1f), color = LtvColors.textTertiary, style = ts(15.sp, 500, tnum = true))
                    Box(Modifier.height(36.dp).clip(RoundedCornerShape(50)).background(LtvColors.surface2).clickable(onClick = openSwitcher).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text("All categories", color = LtvColors.textPrimary, style = ts(13.sp, 700))
                    }
                }
            }
        }
        items(list, key = { it.channel.id }, contentType = { "ch" }) { e ->
            ChannelRow(e, playing = e.channel.id == ch.id, fav = e.channel.id in favorites, height = 60.dp, number = 36.dp, tileW = 56.dp, tileH = 35.dp, nameSize = 15, showMeta = false) { m.tune(e) }
        }
    }
}

// ------------------------------------------------------------------------------------------- sheets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetHost(landscape: Boolean, fromLeft: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    if (!landscape) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LtvColors.surface1,
            scrimColor = LtvColors.bgBase.copy(alpha = .6f),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 2.dp).size(40.dp, 4.dp).background(LtvColors.keyCap, RoundedCornerShape(2.dp))) },
        ) { Box(Modifier.fillMaxHeight(0.78f)) { content() } }
    } else {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().background(LtvColors.bgBase.copy(alpha = .6f)).clickable(onClick = onDismiss))
            val shape = if (fromLeft) RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp) else RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
            Box(
                Modifier.align(if (fromLeft) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight().width(360.dp)
                    .clip(shape).background(LtvColors.surface1)
                    .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .05f), .2f to Color.Transparent))
                    .border(1.dp, Color.White.copy(alpha = .08f), shape)
                    .clickable(enabled = false) {},
            ) { content() }
        }
    }
}

@Composable
private fun SwitcherSheet(
    lineup: Lineup,
    cur: Lineup.Entry,
    cat: String,
    favorites: Set<String>,
    onCat: (String) -> Unit,
    onPlay: (Lineup.Entry) -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Channels", Modifier.weight(1f), color = LtvColors.textPrimary, style = ts(18.sp, 800))
            Box(Modifier.height(36.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text("Close", color = LtvColors.textSecondary, style = ts(14.sp, 700))
            }
        }
        Chips(lineup.categories, cat, Modifier.padding(bottom = 10.dp), height = 34.dp, onPick = onCat)
        val list = lineup.inCategory(cat)
        val state = rememberLazyListState(initialFirstVisibleItemIndex = list.indexOfFirst { it.channel.id == cur.channel.id }.let { if (it > 2) it - 2 else 0 })
        LazyColumn(Modifier.weight(1f), state = state, contentPadding = PaddingValues(bottom = 12.dp)) {
            items(list, key = { it.channel.id }, contentType = { 0 }) { e ->
                ChannelRow(e, playing = e.channel.id == cur.channel.id, fav = e.channel.id in favorites, height = 58.dp, number = 40.dp, tileW = 56.dp, tileH = 35.dp, nameSize = 15, showMeta = true) { onPlay(e) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoSheet(m: TvPlayerMachine, port: PlayerPort, link: Int, quality: Quality, aspect: Int) {
    val ch = m.ui.value.current?.channel ?: return
    var adv by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Text("Info & links", Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp), color = LtvColors.textPrimary, style = ts(18.sp, 800)) }
        item { Eyebrow("Links", top = 4.dp) }
        items(ch.streams.size) { i ->
            val use = i == link
            val s = m.linkSignal(i)
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (use) LtvColors.accentTint else LtvColors.surface2)
                    .border(1.dp, if (use) LtvColors.accent else Color(0xFF232733), RoundedCornerShape(12.dp))
                    .clickable { m.selectLink(i) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SignalBars(s, 16.dp)
                Text("Link ${i + 1} · ${s.label}", Modifier.weight(1f), color = LtvColors.textPrimary, style = ts(15.sp, 600))
                Text(if (use) "In use" else ch.streams[i].bestLabel(), color = if (use) LtvColors.accent else LtvColors.textTertiary, style = ts(13.sp, 700))
            }
        }
        item { Eyebrow("Quality") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                m.qualities().forEach { q -> Chip(q.label, q == quality) { m.pickQuality(q) } }
            }
        }
        item { Eyebrow("Aspect ratio") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ASPECTS.forEachIndexed { i, a -> Chip(a, i == aspect, modifier = Modifier.weight(1f)) { m.setAspect(i) } }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp).clickable { adv = !adv }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Advanced info", Modifier.weight(1f), color = LtvColors.textSecondary, style = ts(14.sp, 600))
                Text(if (adv) "Hide" else "Show", color = LtvColors.textSecondary, style = ts(14.sp, 600))
            }
        }
        if (adv) item {
            var tick by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
            val st = remember(tick) { port.stats() }
            val nf = NumberFormat.getIntegerInstance(Locale.US)
            Text(
                if (st == null) "No stream" else "${st.type} · ${if (st.height > 0) resolutionLabel(st.height) else "—"} · ${nf.format(st.kbps)} kbps\n" +
                    "Link ${st.link} of ${st.linkCount} · ${st.host}\nBuffer ${"%.1f".format(Locale.US, st.bufferSec)} s · dropped frames ${st.droppedFrames}",
                Modifier.fillMaxWidth().background(Color(0xFF0B0C10), RoundedCornerShape(10.dp)).padding(12.dp),
                color = LtvColors.textSecondary, style = ts(12.sp, 500, lineHeight = 19.sp).copy(fontFamily = FontFamily.Monospace),
            )
        }
    }
}

@Composable
private fun Eyebrow(text: String, top: Dp = 12.dp) {
    Text(text.uppercase(), Modifier.padding(start = 4.dp, end = 4.dp, top = top, bottom = 4.dp), color = LtvColors.textTertiary, style = ts(12.sp, 700, 0.1f))
}
