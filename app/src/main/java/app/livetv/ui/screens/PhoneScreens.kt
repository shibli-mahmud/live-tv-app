package app.livetv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.LText
import app.livetv.ui.common.ts
import app.livetv.ui.phone.ChannelRow
import app.livetv.ui.phone.Chips
import app.livetv.ui.phone.PIcon
import app.livetv.ui.phone.PhoneIcon
import app.livetv.ui.phone.PhoneToast
import app.livetv.ui.theme.LtvColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// SPEC-ONLY
/**
 * Phone Category / All channels (HANDOVER §4.4-2): chips row + the Home list row style.
 * Owner request: "Rearrange" turns rows into drag rows (≡ handle) with a "Top" button; every change is saved.
 */
@Composable
fun PhoneCategory(
    lineup: Lineup, prefs: Prefs, start: String?, onPlay: (Lineup.Entry) -> Unit, onBack: () -> Unit,
    onReorder: (category: String, ids: List<String>) -> Unit = { _, _ -> },
) {
    var arranging by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (arranging) arranging = false else onBack() }
    val cats = lineup.categories
    var cat by rememberSaveable { mutableStateOf(start?.takeIf { it in cats } ?: prefs.defaultCategory?.takeIf { it in cats } ?: cats.firstOrNull().orEmpty()) }
    val favs = prefs.favorites.toSet()
    var order by remember(lineup, cat) { mutableStateOf(lineup.inCategory(cat).map { it.channel.id }) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val rowH = 64.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(LtvColors.bgBase).statusBarsPadding()) {
        PhoneTopBar(if (arranging) "Rearrange" else "All channels", onBack = { if (arranging) arranging = false else onBack() }) {
            Text(
                if (arranging) "Done" else "Rearrange",
                Modifier.clip(RoundedCornerShape(50)).clickable { arranging = !arranging }.padding(horizontal = 14.dp, vertical = 10.dp),
                color = LtvColors.accent, style = ts(15.sp, 700),
            )
        }
        if (!arranging) Chips(cats, cat, Modifier.padding(bottom = 8.dp)) { cat = it }
        val mine = if (lineup.isArranged(cat)) " · your order" else ""
        Text(
            if (arranging) "$cat · drag ≡ to move · Top sends a channel to the top" else "${lineup.count(cat)} channels$mine",
            Modifier.padding(start = 20.dp, bottom = 4.dp), color = LtvColors.textTertiary, style = ts(12.sp, 600),
        )
        if (!arranging) LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(lineup.inCategory(cat), key = { it.channel.id }, contentType = { 0 }) { e ->
                ChannelRow(e, playing = false, fav = e.channel.id in favs, height = 64.dp, number = 40.dp, tileW = 64.dp, tileH = 40.dp, nameSize = 16, showMeta = true) { onPlay(e) }
            }
        } else LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            items(order, key = { it }) { id ->
                val e = lineup[id] ?: return@items
                val dragging = dragId == id
                ArrangeRow(
                    e, rowH,
                    Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer {
                        translationY = if (dragging) dragY else 0f
                        shadowElevation = if (dragging) 12f else 0f
                    },
                    handle = Modifier.pointerInput(id) {
                        detectDragGestures(
                            onDragStart = { dragId = id; dragY = 0f },
                            onDragEnd = { dragId = null; dragY = 0f; onReorder(cat, order) },
                            onDragCancel = { dragId = null; dragY = 0f },
                        ) { change, d ->
                            change.consume()
                            dragY += d.y
                            val i = order.indexOf(id)
                            if (dragY > rowPx / 2 && i < order.lastIndex) {
                                order = order.toMutableList().apply { removeAt(i); add(i + 1, id) }; dragY -= rowPx
                            } else if (dragY < -rowPx / 2 && i > 0) {
                                order = order.toMutableList().apply { removeAt(i); add(i - 1, id) }; dragY += rowPx
                            }
                        }
                    },
                    onTop = {
                        order = listOf(id) + (order - id)
                        onReorder(cat, order)
                        scope.launch { list.animateScrollToItem(0) }
                    },
                )
            }
        }
    }
}

@Composable
private fun ArrangeRow(e: Lineup.Entry, h: androidx.compose.ui.unit.Dp, modifier: Modifier, handle: Modifier, onTop: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(h).padding(horizontal = 8.dp).background(LtvColors.bgBase).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("${e.number}", Modifier.width(40.dp), color = LtvColors.textTertiary, style = ts(14.sp, 700, tnum = true))
        ChannelTile(e.channel, 64.dp, 40.dp, 8.dp, monogramSize = 15.sp)
        LText(e.channel.name, ts(16.sp, 600), LtvColors.textPrimary, Modifier.weight(1f))
        Text(
            "Top", Modifier.clip(RoundedCornerShape(50)).background(LtvColors.surface2).clickable(onClick = onTop).padding(horizontal = 12.dp, vertical = 7.dp),
            color = LtvColors.textPrimary, style = ts(13.sp, 700),
        )
        Box(handle.size(48.dp), contentAlignment = Alignment.Center) { PhoneIcon(PIcon.DRAG, 22.dp, LtvColors.textTertiary) }
    }
}

// SPEC-ONLY
/** Phone Search (HANDOVER §4.4-3): a Material 3 SearchBar, results update as you type (150 ms debounce). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneSearch(lineup: Lineup, prefs: Prefs, onPlay: (Lineup.Entry) -> Unit, onBack: () -> Unit, initialQuery: String = "") {
    var q by rememberSaveable { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf(emptyList<Lineup.Entry>()) }
    LaunchedEffect(q, lineup) { delay(150); results = if (q.isBlank()) emptyList() else lineup.search(q) }
    val favs = prefs.favorites.toSet()
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = LtvColors.surface2, unfocusedContainerColor = LtvColors.surface2,
        focusedTextColor = LtvColors.textPrimary, unfocusedTextColor = LtvColors.textPrimary,
        cursorColor = LtvColors.accent, focusedPlaceholderColor = LtvColors.textTertiary, unfocusedPlaceholderColor = LtvColors.textTertiary,
    )
    Box(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        SearchBar(
            inputField = {
                SearchBarDefaults.InputField(
                    query = q, onQueryChange = { q = it }, onSearch = {}, expanded = true,
                    onExpandedChange = { if (!it) onBack() },
                    placeholder = { Text("Search channels or numbers", style = ts(15.sp, 500)) },
                    leadingIcon = { Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack), contentAlignment = Alignment.Center) { PhoneIcon(PIcon.BACK, 22.dp) } },
                    trailingIcon = if (q.isNotEmpty()) ({ Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable { q = "" }, contentAlignment = Alignment.Center) { PhoneIcon(PIcon.CLOSE, 18.dp, LtvColors.textSecondary) } }) else null,
                    colors = fieldColors,
                )
            },
            expanded = true,
            onExpandedChange = { if (!it) onBack() },
            colors = SearchBarDefaults.colors(containerColor = LtvColors.bgBase, dividerColor = LtvColors.outline),
        ) {
            val msg = when {
                q.isBlank() -> "Type a name, a category or a channel number"
                results.isEmpty() -> "No channels match \"$q\""
                else -> "${results.size} result${if (results.size == 1) "" else "s"}"
            }
            Text(msg, Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp), color = LtvColors.textTertiary, style = ts(12.sp, 600))
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(results, key = { it.channel.id }, contentType = { 0 }) { e ->
                    ChannelRow(e, playing = false, fav = e.channel.id in favs, height = 64.dp, number = 40.dp, tileW = 64.dp, tileH = 40.dp, nameSize = 16, showMeta = true) { onPlay(e) }
                }
            }
        }
    }
}

// SPEC-ONLY
/** Phone Favorites (HANDOVER §4.4-4): drag the handle to reorder, swipe a row sideways to remove, tap to watch. */
@Composable
fun PhoneFavorites(lineup: Lineup, prefs: Prefs, onPlay: (Lineup.Entry) -> Unit, onSave: (List<String>) -> Unit, onRemove: (String) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var order by remember(prefs.favorites) { mutableStateOf(prefs.favorites.filter { lineup[it] != null }) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(3000); toast = null } }
    val rowH = 68.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    Box(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            PhoneTopBar("Favorites", onBack)
            if (order.isEmpty()) Text(
                "No favorites yet. Double-tap the video while watching to add a channel.",
                Modifier.padding(20.dp), color = LtvColors.textSecondary, style = ts(15.sp, 500),
            ) else Text("Drag ≡ to reorder · swipe to remove", Modifier.padding(start = 20.dp, bottom = 6.dp), color = LtvColors.textTertiary, style = ts(12.sp, 600))
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(order, key = { it }) { id ->
                    val e = lineup[id] ?: return@items
                    val dragging = dragId == id
                    FavRow(
                        e, rowH,
                        Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer {
                            translationY = if (dragging) dragY else 0f
                            shadowElevation = if (dragging) 12f else 0f
                        },
                        handle = Modifier.pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { dragId = id; dragY = 0f },
                                onDragEnd = { dragId = null; dragY = 0f; onSave(order) },
                                onDragCancel = { dragId = null; dragY = 0f },
                            ) { change, d ->
                                change.consume()
                                dragY += d.y
                                val i = order.indexOf(id)
                                if (dragY > rowPx / 2 && i < order.lastIndex) {
                                    order = order.toMutableList().apply { removeAt(i); add(i + 1, id) }; dragY -= rowPx
                                } else if (dragY < -rowPx / 2 && i > 0) {
                                    order = order.toMutableList().apply { removeAt(i); add(i - 1, id) }; dragY += rowPx
                                }
                            }
                        },
                        onClick = { onPlay(e) },
                        onSwiped = {
                            order = order - id
                            onRemove(id)
                            toast = "Removed ${e.channel.name}"
                        },
                    )
                }
            }
        }
        toast?.let { PhoneToast(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) }
    }
}

@Composable
private fun FavRow(e: Lineup.Entry, h: androidx.compose.ui.unit.Dp, modifier: Modifier, handle: Modifier, onClick: () -> Unit, onSwiped: () -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(modifier.fillMaxWidth().height(h)) {
        // Revealed behind the row while swiping.
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp).background(LtvColors.signalWeak.copy(alpha = .18f), RoundedCornerShape(14.dp)).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Remove", Modifier.weight(1f), color = LtvColors.signalWeak, style = ts(14.sp, 700))
            Text("Remove", color = LtvColors.signalWeak, style = ts(14.sp, 700))
        }
        Row(
            Modifier.fillMaxSize().offset { IntOffset(x.value.roundToInt(), 0) }.padding(horizontal = 8.dp).clip(RoundedCornerShape(14.dp)).background(LtvColors.bgBase)
                .pointerInput(e.channel.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (abs(x.value) > size.width * 0.4f) { x.animateTo(if (x.value > 0) size.width.toFloat() else -size.width.toFloat()); onSwiped() }
                                else x.animateTo(0f)
                            }
                        },
                    ) { change, d -> change.consume(); scope.launch { x.snapTo(x.value + d) } }
                }
                .clickable(onClick = onClick).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("${e.number}", Modifier.width(40.dp), color = LtvColors.textTertiary, style = ts(14.sp, 700, tnum = true))
            ChannelTile(e.channel, 64.dp, 40.dp, 8.dp, monogramSize = 15.sp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LText(e.channel.name, ts(16.sp, 600), LtvColors.textPrimary)
                Text(e.channel.category, color = LtvColors.textTertiary, style = ts(12.sp, 500))
            }
            Box(handle.size(48.dp), contentAlignment = Alignment.Center) { PhoneIcon(PIcon.DRAG, 22.dp, LtvColors.textTertiary) }
        }
    }
}

