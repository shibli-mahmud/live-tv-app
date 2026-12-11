package app.livetv.ui.screens

import app.livetv.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.ui.common.KeyCap
import app.livetv.ui.common.LText
import app.livetv.ui.common.ToastPill
import app.livetv.ui.common.ts
import app.livetv.ui.phone.PIcon
import app.livetv.ui.phone.PhoneIcon
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.buttonFocus
import app.livetv.ui.theme.rowFocus
import kotlinx.coroutines.delay

private val GridPad = PaddingValues(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 32.dp)

// SPEC-ONLY
/**
 * TV Category / All channels (HANDOVER §4.4-2): 150 dp rail + 5-column grid of 120×75 cards, 14 dp gaps.
 * Owner request: rearrange channels. Hold OK lifts a card, the D-pad moves it (hold to move fast), CH▲/CH▼ send it
 * to the top/bottom, OK drops it (saved through [onReorder]), Back cancels. Channel numbers never change.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvCategory(
    lineup: Lineup, prefs: Prefs, start: String?, onPlay: (Lineup.Entry) -> Unit, onBack: () -> Unit,
    onReorder: (category: String, ids: List<String>) -> Unit = { _, _ -> },
) {
    var moving by remember { mutableStateOf<String?>(null) }
    var order by remember { mutableStateOf(emptyList<String>()) }
    var swallowUp by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }          // dropped: keep showing [order] until the saved lineup arrives
    BackHandler { if (moving != null) moving = null else onBack() }
    val cats = lineup.categories
    var cat by rememberSaveable { mutableStateOf(start?.takeIf { it in cats } ?: prefs.defaultCategory?.takeIf { it in cats } ?: cats.firstOrNull().orEmpty()) }
    LaunchedEffect(lineup, cat) { holding = false }
    val cols = 5
    val grid = rememberLazyGridState()
    val shown = if (moving != null || holding) order.mapNotNull { lineup[it] } else lineup.inCategory(cat)
    fun shift(d: Int): Boolean {
        val id = moving ?: return false
        val i = order.indexOf(id)
        val j = (i + d).coerceIn(0, order.lastIndex)
        if (j != i) order = order.toMutableList().apply { removeAt(i); add(j, id) }
        return true
    }
    // Keep the lifted card on screen while it travels.
    LaunchedEffect(moving, order) {
        val i = moving?.let { order.indexOf(it) } ?: return@LaunchedEffect
        val vis = grid.layoutInfo.visibleItemsInfo
        if (vis.isEmpty() || i < vis.first().index + cols || i > vis.last().index - cols) grid.scrollToItem((i - cols).coerceAtLeast(0))
    }
    val frs = remember(cats) { cats.associateWith { FocusRequester() } }
    val favs = prefs.favorites.toSet()
    Row(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        Column(Modifier.width(170.dp).fillMaxHeight().background(LtvColors.surface1).padding(top = 28.dp)) {
            Text("All channels", Modifier.padding(start = 20.dp, bottom = 12.dp), color = LtvColors.textPrimary, style = ts(18.sp, 800))
            LazyColumn(
                Modifier.focusRestorer(),
                state = rememberLazyListState((cats.indexOf(cat) - 3).coerceAtLeast(0)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(cats, key = { it }) { c ->
                    FocusItem({ cat = c }, Modifier.fillMaxWidth(), frs[c], onFocus = { cat = c }) { f ->
                        Row(
                            Modifier.fillMaxWidth().height(34.dp).rowFocus(f, 6.dp, 1.03f, if (c == cat) LtvColors.surface3 else Color.Transparent).padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LText(c, ts(12.sp, if (c == cat) 700 else 600), if (f || c == cat) LtvColors.textPrimary else LtvColors.textSecondary, Modifier.weight(1f))
                            Text("${lineup.count(c)}", color = LtvColors.textTertiary, style = ts(10.sp, 600, tnum = true))
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f).padding(top = 28.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 24.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LText(cat, ts(22.sp, 800), LtvColors.textPrimary)
                lineup.numberRange(cat)?.let { r ->
                    val mine = if (lineup.isArranged(cat)) " · your order" else ""
                    Text("${lineup.count(cat)} channels · ${r.first}–${r.last}$mine", Modifier.padding(bottom = 3.dp), color = LtvColors.textTertiary, style = ts(12.sp, 500, tnum = true))
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (moving != null) { Hint("◀ ▲ ▼ ▶", "Move"); Hint("CH ▲▼", "Top / bottom"); Hint("OK", "Drop"); Hint("BACK", "Cancel") }
                    else Hint("HOLD OK", "Move channel")
                }
            }
            LazyVerticalGrid(
                GridCells.Fixed(cols),
                Modifier.focusRestorer().onPreviewKeyEvent { ev ->
                    if (moving == null || ev.type != KeyEventType.KeyDown) false
                    else when (ev.key) {
                        Key.DirectionLeft -> shift(-1)
                        Key.DirectionRight -> shift(1)
                        Key.DirectionUp -> shift(-cols)
                        Key.DirectionDown -> shift(cols)
                        Key.ChannelUp, Key.PageUp -> shift(-order.size)
                        Key.ChannelDown, Key.PageDown -> shift(order.size)
                        else -> false
                    }
                },
                state = grid, contentPadding = GridPad,
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(shown, key = { it.channel.id }, contentType = { 0 }) { e ->
                    val id = e.channel.id
                    val lifted = moving == id
                    TvChannelCard(
                        e, id in favs,
                        onClick = {
                            when {
                                swallowUp -> swallowUp = false
                                lifted -> { moving = null; if (order != lineup.inCategory(cat).map { it.channel.id }) { holding = true; onReorder(cat, order) } }
                                moving == null -> onPlay(e)
                            }
                        },
                        modifier = Modifier.onPreviewKeyEvent { ev ->
                            val center = ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter
                            val hold = center && ev.nativeKeyEvent.isLongPress
                            if ((hold || ev.key == Key.Menu) && moving == null && ev.type == KeyEventType.KeyDown) {
                                swallowUp = hold
                                order = lineup.inCategory(cat).map { it.channel.id }
                                moving = id
                                true
                            } else false
                        },
                        lifted = lifted,
                        caption = if (lifted) "◀ ▲ ▼ ▶" else null,
                    )
                }
            }
        }
    }
    frs[cat]?.let { InitialFocus(it) }
}

// SPEC-ONLY
/**
 * TV Search (HANDOVER §4.4-3): field on top (OK opens the on-screen keyboard), mic when speech recognition
 * resolves, and a results grid that follows typing (150 ms debounce; name, category, number; case/diacritics folded).
 */
@Composable
fun TvSearch(lineup: Lineup, prefs: Prefs, onPlay: (Lineup.Entry) -> Unit, onBack: () -> Unit, initialQuery: String = "") {
    BackHandler(onBack = onBack)
    var q by rememberSaveable { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf(emptyList<Lineup.Entry>()) }
    LaunchedEffect(q, lineup) { delay(150); results = if (q.isBlank()) emptyList() else lineup.search(q) }
    val field = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val speech = remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM) }
    val micOk = remember { runCatching { speech.resolveActivity(ctx.packageManager) != null }.getOrDefault(false) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { q = it }
    }
    val favs = prefs.favorites.toSet()
    Column(Modifier.fillMaxSize().background(LtvColors.bgBase).padding(top = 28.dp)) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicTextField(
                q, { q = it },
                Modifier.weight(1f).height(46.dp).focusRequester(field).onFocusChanged { fieldFocused = it.isFocused }
                    .background(if (fieldFocused) LtvColors.surfaceFocus else LtvColors.surface2, RoundedCornerShape(50))
                    .border(if (fieldFocused) 1.5.dp else 1.dp, if (fieldFocused) LtvColors.accent else LtvColors.outline, RoundedCornerShape(50)),
                singleLine = true,
                textStyle = ts(16.sp, 600).copy(color = LtvColors.textPrimary),
                cursorBrush = SolidColor(LtvColors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { }),
                decorationBox = { inner ->
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PhoneIcon(PIcon.SEARCH, 18.dp, LtvColors.textTertiary)
                        Box(Modifier.weight(1f)) {
                            if (q.isEmpty()) Text("Search channels, categories or numbers", color = LtvColors.textTertiary, style = ts(15.sp, 500))
                            inner()
                        }
                    }
                },
            )
            if (micOk) FocusItem({ runCatching { mic.launch(speech) } }) { f ->
                Box(Modifier.size(46.dp).buttonFocus(f, CircleShape).then(if (f) Modifier else Modifier.background(LtvColors.surface2, CircleShape)), contentAlignment = Alignment.Center) {
                    PhoneIcon(PIcon.MIC, 20.dp, if (f) LtvColors.onAccent else LtvColors.textPrimary)
                }
            }
        }
        val msg = when {
            q.isBlank() -> "Type a name, a category or a channel number"
            results.isEmpty() -> "No channels match \"$q\""
            else -> "${results.size} result${if (results.size == 1) "" else "s"}"
        }
        Text(msg, Modifier.padding(start = 28.dp, top = 14.dp), color = LtvColors.textTertiary, style = ts(12.sp, 600))
        LazyVerticalGrid(
            GridCells.Fixed(6), contentPadding = GridPad,
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(results, key = { it.channel.id }, contentType = { 0 }) { e -> TvChannelCard(e, e.channel.id in favs, { onPlay(e) }) }
        }
    }
    InitialFocus(field)
}

// SPEC-ONLY
/**
 * TV Favorites management (HANDOVER §4.4-4): OK lifts a card ("move" mode, accent ring + arrows), the D-pad moves it,
 * OK drops it (saved), Back cancels. Hold OK removes a favorite.
 */
@Composable
fun TvFavorites(lineup: Lineup, prefs: Prefs, onSave: (List<String>) -> Unit, onRemove: (String) -> Unit, onBack: () -> Unit) {
    var order by remember(prefs.favorites) { mutableStateOf(prefs.favorites.filter { lineup[it] != null }) }
    var moving by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf(emptyList<String>()) }
    var swallowUp by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(3000); toast = null } }
    BackHandler { if (moving != null) { order = before; moving = null } else onBack() }
    val first = remember { FocusRequester() }
    val cols = 5
    fun shift(d: Int): Boolean {
        val id = moving ?: return false
        val i = order.indexOf(id)
        val j = i + d
        if (j !in order.indices) return true
        order = order.toMutableList().apply { removeAt(i); add(j, id) }
        return true
    }
    Box(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        Column(Modifier.padding(top = 28.dp)) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Favorites", color = LtvColors.textPrimary, style = ts(22.sp, 800))
                Spacer(Modifier.weight(1f))
                if (moving != null) { Hint("◀ ▲ ▼ ▶", "Move"); Hint("OK", "Drop"); Hint("BACK", "Cancel") }
                else { Hint("OK", "Move"); Hint("HOLD OK", "Remove"); Hint("BACK", "Done") }
            }
            if (order.isEmpty()) Text(
                "No favorites yet. While watching, hold OK to add the channel here.",
                Modifier.padding(start = 24.dp, top = 24.dp), color = LtvColors.textSecondary, style = ts(15.sp, 500),
            )
            LazyVerticalGrid(
                GridCells.Fixed(cols),
                Modifier.onPreviewKeyEvent { ev ->
                    if (moving == null || ev.type != KeyEventType.KeyDown) false
                    else when (ev.key) {
                        Key.DirectionLeft -> shift(-1)
                        Key.DirectionRight -> shift(1)
                        Key.DirectionUp -> shift(-cols)
                        Key.DirectionDown -> shift(cols)
                        else -> false
                    }
                },
                contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 22.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                itemsIndexed(order, key = { _, id -> id }) { i, id ->
                    val e = lineup[id] ?: return@itemsIndexed
                    val lifted = moving == id
                    TvChannelCard(
                        e, false,
                        onClick = {
                            if (swallowUp) { swallowUp = false; return@TvChannelCard }
                            if (lifted) { moving = null; onSave(order) } else if (moving == null) { before = order; moving = id }
                        },
                        modifier = Modifier.onPreviewKeyEvent { ev ->
                            val center = ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter
                            if (center && moving == null && ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.isLongPress) {
                                swallowUp = true
                                order = order - id
                                onRemove(id)
                                toast = "Removed ${e.channel.name} from favorites"
                                true
                            } else false
                        },
                        fr = if (i == 0) first else null,
                        lifted = lifted,
                        caption = if (lifted) "◀ ▲ ▼ ▶" else null,
                    )
                }
            }
        }
        toast?.let { ToastPill(it, Modifier.align(Alignment.TopCenter).padding(top = 24.dp)) }
    }
    if (order.isNotEmpty()) InitialFocus(first)
}

@Composable
private fun Hint(key: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyCap(key)
        Text(label, color = LtvColors.textSecondary, style = ts(12.sp, 600))
    }
}

// SPEC-ONLY
/** TV onboarding (HANDOVER §4.4-6), first launch only: a drawn remote with labels and one "Got it" button. */
@Composable
fun TvOnboarding(onDone: () -> Unit) {
    val btn = remember { FocusRequester() }
    BackHandler(onBack = onDone)
    Box(Modifier.fillMaxSize()) {
    Row(
        Modifier.fillMaxSize().background(LtvColors.bgBase).padding(horizontal = 72.dp, vertical = 40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(56.dp),
    ) {
        DrawnRemote()
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("WELCOME", color = LtvColors.accent, style = ts(12.sp, 800, 0.12f))
            Text("How to use your remote", color = LtvColors.textPrimary, style = ts(30.sp, 800, -0.01f))
            Spacer(Modifier.height(4.dp))
            val rows = listOf(
                "▲ ▼  /  CH" to "Previous / next channel in the category",
                "◀" to "Channel list (switcher)",
                "▶" to "Info, links and picture quality",
                "OK" to "Show what's on · press again for the list",
                "0–9" to "Type a channel number",
                "HOLD OK" to "Add or remove a favorite",
                "BACK" to "Close a panel · twice for Home",
            )
            rows.forEach { (k, v) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(96.dp)) { KeyCap(k, 11.sp) }
                    Text(v, color = LtvColors.textRow, style = ts(14.sp, 500))
                }
            }
            Spacer(Modifier.height(10.dp))
            TvButton("Got it", onDone, fr = btn, height = 42.dp)
        }
    }
    // Maker credit (BRANDING.md B4): not focusable.
    Row(
        Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 24.dp).alpha(0.75f),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.brand_studio_shibli_mark), null, Modifier.size(22.dp), contentScale = ContentScale.Fit)
        Text("Studio Shibli", color = LtvColors.textSecondary, style = ts(12.sp, 500))
    }
    }
    InitialFocus(btn)
}

/** A plain TV remote: D-pad ring with OK, back/home, CH rocker and a number pad. */
@Composable
private fun DrawnRemote() {
    Column(
        Modifier.width(150.dp).background(Color(0xFF15181E), RoundedCornerShape(40.dp)).border(1.dp, LtvColors.outline, RoundedCornerShape(40.dp))
            .padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(112.dp).background(LtvColors.surface3, CircleShape), contentAlignment = Alignment.Center) {
            Text("▲", Modifier.align(Alignment.TopCenter).padding(top = 8.dp), color = LtvColors.textSecondary, style = ts(11.sp, 800))
            Text("▼", Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = LtvColors.textSecondary, style = ts(11.sp, 800))
            Text("◀", Modifier.align(Alignment.CenterStart).padding(start = 10.dp), color = LtvColors.accent, style = ts(11.sp, 800))
            Text("▶", Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), color = LtvColors.textSecondary, style = ts(11.sp, 800))
            Box(Modifier.size(48.dp).background(LtvColors.accent, CircleShape), contentAlignment = Alignment.Center) {
                Text("OK", color = LtvColors.onAccent, style = ts(13.sp, 800))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            RoundKey("↩", 34.dp); RoundKey("⌂", 34.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.width(34.dp).background(LtvColors.surface3, RoundedCornerShape(17.dp)).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("+", color = LtvColors.textPrimary, style = ts(13.sp, 800))
                Text("CH", color = LtvColors.textTertiary, style = ts(8.sp, 800))
                Text("−", color = LtvColors.textPrimary, style = ts(13.sp, 800))
            }
            Column(
                Modifier.width(34.dp).background(LtvColors.surface3, RoundedCornerShape(17.dp)).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("+", color = LtvColors.textTertiary, style = ts(13.sp, 800))
                Text("VOL", color = LtvColors.textTertiary, style = ts(8.sp, 800))
                Text("−", color = LtvColors.textTertiary, style = ts(13.sp, 800))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "")).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { if (it.isEmpty()) Spacer(Modifier.size(24.dp)) else RoundKey(it, 24.dp) } }
            }
        }
    }
}

@Composable
private fun RoundKey(t: String, size: Dp) {
    Box(Modifier.size(size).background(LtvColors.surface3, CircleShape), contentAlignment = Alignment.Center) {
        Text(t, color = LtvColors.textPrimary, style = ts(if (size > 30.dp) 14.sp else 10.sp, 700))
    }
}
