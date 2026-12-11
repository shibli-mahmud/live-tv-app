package app.livetv.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.isHd
import app.livetv.data.monogramColorIndex
import app.livetv.data.notSmooth
import app.livetv.data.parseIsoMillis
import app.livetv.data.relativeTime
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.LText
import app.livetv.ui.common.cssLinearGradient
import app.livetv.ui.common.ts
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.tv.player.linksLabel
import java.text.NumberFormat
import java.util.Locale

/** Phone Home (HANDOVER §4.2, ref 05). */
@Composable
fun PhoneHome(
    lineup: Lineup,
    prefs: Prefs,
    toast: String?,
    onPlay: (Lineup.Entry) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onFavorites: () -> Unit = {},
    onAllChannels: (String) -> Unit = {},
    /** Shown instead of the channel count while this network is being checked. */
    status: String? = null,
) {
    val last = prefs.lastChannel?.let { lineup[it] }
    val favs = prefs.favorites.mapNotNull { lineup[it] }
    val recent = prefs.recent.mapNotNull { lineup[it] }
    val initialCat = prefs.defaultCategory?.takeIf { it in lineup.categories } ?: last?.channel?.category ?: lineup.categories.firstOrNull().orEmpty()
    var cat by rememberSaveable { mutableStateOf(initialCat) }
    if (cat !in lineup.categories) cat = lineup.categories.firstOrNull().orEmpty()
    val list = lineup.inCategory(cat)
    val nf = NumberFormat.getIntegerInstance(Locale.US)

    Box(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "header", contentType = "header") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Home", color = LtvColors.textPrimary, style = ts(26.sp, 800, -0.01f))
                        Text(
                            status ?: "${nf.format(lineup.size)} channels · updated ${relativeTime(parseIsoMillis(lineup.list.updated))}",
                            color = LtvColors.textTertiary, style = ts(12.sp, 500),
                        )
                    }
                    IconBtn(PIcon.SEARCH, "Search", onClick = onSearch)
                    Spacer(Modifier.width(4.dp))
                    IconBtn(PIcon.SETTINGS, "Settings", onClick = onSettings)
                }
            }
            val hero = last ?: lineup.entries.firstOrNull()
            if (hero != null) item(key = "continue", contentType = "continue") {
                ContinueCard(hero, isLast = last != null) { onPlay(hero) }
            }
            if (favs.isNotEmpty()) item(key = "favs", contentType = "row") { CardRow("Favorites", favs, onPlay, "Edit", onFavorites) }
            if (recent.isNotEmpty()) item(key = "recent", contentType = "row") { CardRow("Recently watched", recent, onPlay) }
            item(key = "chips", contentType = "chips") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Channels", Modifier.weight(1f), color = LtvColors.textPrimary, style = ts(17.sp, 700))
                    Text("See all", Modifier.clip(RoundedCornerShape(50)).clickable { onAllChannels(cat) }.padding(horizontal = 10.dp, vertical = 4.dp), color = LtvColors.accent, style = ts(14.sp, 700))
                }
                Chips(lineup.categories, cat, Modifier.padding(top = 10.dp, bottom = 10.dp)) { cat = it }
            }
            items(list, key = { it.channel.id }, contentType = { "ch" }) { e ->
                ChannelRow(e, playing = false, fav = e.channel.id in prefs.favorites, height = 64.dp, number = 40.dp, tileW = 64.dp, tileH = 40.dp, nameSize = 16, showMeta = true) { onPlay(e) }
            }
        }
        toast?.let { PhoneToast(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) }
    }
}

@Composable
fun IconBtn(icon: PIcon, label: String, size: androidx.compose.ui.unit.Dp = 44.dp, bg: Color = Color.Transparent, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { PhoneIcon(icon, if (size < 44.dp) 20.dp else 22.dp) }
}

@Composable
private fun ContinueCard(e: Lineup.Entry, isLast: Boolean, onClick: () -> Unit) {
    val ch = e.channel
    val (a, b) = LtvColors.monogramGradients[monogramColorIndex(ch.name)]
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp))
            .drawBehind { drawRect(cssLinearGradient(160f, size, a, b)) }
            .clickable(onClickLabel = "Continue watching ${ch.name}", onClick = onClick),
    ) {
        ChannelTile(ch, 128.dp, 80.dp, 12.dp, Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 18.dp), monogramSize = 30.sp)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to LtvColors.bgBase.copy(alpha = .1f), .45f to LtvColors.bgBase.copy(alpha = .5f), 1f to LtvColors.bgBase.copy(alpha = .92f))))
        Row(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (isLast) "CONTINUE WATCHING" else "WATCH NOW", color = LtvColors.accent, style = ts(12.sp, 800, 0.1f))
                LText(ch.name, ts(24.sp, 800), LtvColors.textPrimary)
                Text("${e.number} · ${ch.category}", color = LtvColors.textSecondary, style = ts(13.sp, 500, tnum = true))
            }
            Box(Modifier.size(52.dp).background(LtvColors.accent, CircleShape), contentAlignment = Alignment.Center) {
                PhoneIcon(PIcon.PLAY, 20.dp, LtvColors.onAccent)
            }
        }
    }
}

@Composable
private fun CardRow(title: String, items: List<Lineup.Entry>, onPlay: (Lineup.Entry) -> Unit, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = LtvColors.textPrimary, style = ts(17.sp, 700))
            if (action != null) Text(action, Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onAction).padding(horizontal = 10.dp, vertical = 4.dp), color = LtvColors.accent, style = ts(14.sp, 700))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.channel.id }, contentType = { 0 }) { e ->
                Column(Modifier.width(112.dp).clickable { onPlay(e) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        ChannelTile(e.channel, 112.dp, 70.dp, 12.dp, monogramSize = 24.sp)
                        if (e.channel.isHd) Box(
                            Modifier.align(Alignment.TopEnd).padding(6.dp).background(LtvColors.bgBase.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp),
                        ) { Text("HD", color = LtvColors.textPrimary, style = ts(10.sp, 800)) }
                        if (e.channel.notSmooth) Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(8.dp).background(LtvColors.signalWeak, CircleShape))
                    }
                    LText(e.channel.name, ts(13.sp, 600), LtvColors.textRow)
                }
            }
        }
    }
}

/** Category chips: 36 dp pills, the selected one accent-filled. */
@Composable
fun Chips(cats: List<String>, selected: String, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 36.dp, onPick: (String) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (cats.indexOf(selected) - 1).coerceAtLeast(0))
    LazyRow(modifier, state = state, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(cats, key = { it }) { c -> Chip(c, c == selected, height) { onPick(c) } }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, height: androidx.compose.ui.unit.Dp = 36.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.height(height).clip(shape)
            .background(if (selected) LtvColors.accent else LtvColors.surface2)
            .border(1.dp, if (selected) LtvColors.accent else LtvColors.outline, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { LText(label, ts(14.sp, 700), if (selected) LtvColors.onAccent else LtvColors.textRow) }
}

/** List row used on Home, in the player's category list and in the switcher sheet. */
@Composable
fun ChannelRow(
    e: Lineup.Entry,
    playing: Boolean,
    fav: Boolean,
    height: androidx.compose.ui.unit.Dp,
    number: androidx.compose.ui.unit.Dp,
    tileW: androidx.compose.ui.unit.Dp,
    tileH: androidx.compose.ui.unit.Dp,
    nameSize: Int,
    showMeta: Boolean,
    onClick: () -> Unit,
) {
    val ch = e.channel
    Row(
        Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp))
            .background(if (playing) LtvColors.accentTint else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (nameSize >= 16) 14.dp else 12.dp),
    ) {
        Text("${e.number}", Modifier.width(number), color = if (playing) LtvColors.accent else LtvColors.textTertiary, style = ts(14.sp, 700, tnum = true), maxLines = 1)
        ChannelTile(ch, tileW, tileH, if (tileW >= 64.dp) 8.dp else 7.dp, monogramSize = if (tileW >= 64.dp) 15.sp else 13.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LText(ch.name, ts(nameSize.sp, 600), LtvColors.textPrimary)
            if (showMeta) {
                val slow = ch.notSmooth
                Text(
                    if (slow) "May buffer" else ch.linksLabel() + if (ch.isHd) " · HD" else "",
                    color = if (slow) LtvColors.signalWeak else LtvColors.textTertiary, style = ts(12.sp, 500),
                )
            }
        }
        if (playing) Text("Playing", color = LtvColors.accent, style = ts(12.sp, 700))
        else if (fav) Text("♥", color = LtvColors.textTertiary, style = ts(12.sp, 700))
    }
}

/** Phone toast: bottom pill, 13 sp, 8 dp accent dot. */
@Composable
fun PhoneToast(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color(0xF5181B22), RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).background(LtvColors.accent, CircleShape))
        LText(text, ts(13.sp, 600), LtvColors.textPrimary)
    }
}

