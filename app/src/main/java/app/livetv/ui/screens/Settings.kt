package app.livetv.ui.screens

import app.livetv.data.NetworkScans
import kotlinx.coroutines.launch
import app.livetv.R
import androidx.compose.ui.unit.em
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.QualityMode
import app.livetv.data.parseIsoMillis
import app.livetv.data.relativeTime
import app.livetv.ui.common.LText
import app.livetv.ui.common.ts
import app.livetv.ui.phone.IconBtn
import app.livetv.ui.phone.PIcon
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.rowFocus
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What Settings can change (implemented by AppViewModel). */
interface SettingsActions {
    fun refreshNow(): Any
    fun setAutoplay(v: Boolean): Any
    fun setHidden(c: Set<String>): Any
    fun setDefaultCategory(c: String?): Any
    fun setQuality(q: QualityMode)
    fun setLivePreview(v: Boolean): Any
    fun clearCache(): Any
    fun resetOrder(): Any
    fun checkNetworkNow(): Any
    fun setShowUnavailable(v: Boolean): Any
}

/** "Checking channels on this network… 340 / 1,120" while a check runs, else null. */
fun scanStatus(s: NetworkScans.State): String? =
    if (s.running && s.total > 0) "Checking channels on this network… ${s.done} / ${NumberFormat.getIntegerInstance(Locale.US).format(s.total)}" else null

private class Item(val title: String, val sub: String? = null, val value: String? = null, val toggle: Boolean? = null, val check: Boolean? = null, val about: Boolean = false, val onClick: () -> Unit)

private enum class Sub(val title: String) { HIDE("Hide categories"), DEFAULT("Default category"), QUALITY("Video quality") }

val QualityMode.label get() = when (this) { QualityMode.AUTO -> "Auto (recommended)"; QualityMode.DATA_SAVER -> "Data saver"; QualityMode.BEST -> "Best quality" }

// SPEC-ONLY
/**
 * Settings (HANDOVER §4.4-5). TV: §3.4 rows in one 540 dp (1080 px) column, D-pad focus.
 * Phone: a plain list. Sub-pages (hide/default category, quality) replace the list; Back returns.
 */
@Composable
fun SettingsScreen(
    tv: Boolean, lineup: Lineup, allCategories: List<String>, prefs: Prefs, updating: Boolean, actions: SettingsActions,
    scan: NetworkScans.State = NetworkScans.State(), onBack: () -> Unit,
) {
    var sub by rememberSaveable { mutableStateOf<Sub?>(null) }
    BackHandler { if (sub != null) sub = null else onBack() }
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    val nf = NumberFormat.getIntegerInstance(Locale.US)
    val listAt = parseIsoMillis(lineup.list.updated)

    val items: List<Item> = when (sub) {
        null -> listOf(
            Item("Refresh channel list now", if (updating) "Updating…" else "Last updated ${relativeTime(listAt)} · ${nf.format(lineup.list.channels.size)} channels") { actions.refreshNow() },
            Item(
                "Check channels on this network",
                when {
                    scan.running -> "Checking… ${scan.done} / ${nf.format(scan.total)} servers"
                    scan.result != null -> "Last checked ${relativeTime(scan.result.checkedAt)} · ${nf.format(lineup.list.channels.size)} channels work here"
                    else -> "Finds which channels play on the internet you're using now"
                },
            ) { actions.checkNetworkNow() },
            Item("Show channels that don't work here", "Also list channels with no link that answers on this network", toggle = prefs.showUnavailable) { actions.setShowUnavailable(!prefs.showUnavailable) },
            Item("Autoplay last channel on start", "Open on the channel you were watching", toggle = prefs.autoplayLast) { actions.setAutoplay(!prefs.autoplayLast) },
            Item("Hide categories", value = if (prefs.hiddenCategories.isEmpty()) "None" else "${prefs.hiddenCategories.size} hidden") { sub = Sub.HIDE },
            Item("Default category", value = prefs.defaultCategory ?: "Last watched") { sub = Sub.DEFAULT },
            Item("Video quality", value = prefs.quality.label) { sub = Sub.QUALITY },
            Item("Live preview on Home", "Muted preview of the last channel (off with Data saver)", toggle = prefs.livePreview) { actions.setLivePreview(!prefs.livePreview) },
            Item(
                "Channel order",
                when { prefs.customOrder.isNotEmpty() -> "Select to reset to channel-number order"; tv -> "Hold OK on a channel in All channels to move it"; else -> "Tap Rearrange in All channels" },
                value = if (prefs.customOrder.isEmpty()) "Default" else "Custom",
            ) { if (prefs.customOrder.isNotEmpty()) actions.resetOrder() },
            Item("Clear cache", "Logos and the saved channel list") { actions.clearCache() },
            Item("About", about = true) {},
        )
        Sub.HIDE -> allCategories.map { c ->
            val hidden = c in prefs.hiddenCategories
            Item(c, if (hidden) "Hidden" else null, check = !hidden) {
                val next = if (hidden) prefs.hiddenCategories - c else prefs.hiddenCategories + c
                // Never hide everything.
                if (next.size < allCategories.size) actions.setHidden(next)
            }
        }
        Sub.DEFAULT -> listOf(Item("Last watched", "Start in the category of the last channel", check = prefs.defaultCategory == null) { actions.setDefaultCategory(null); sub = null }) +
            lineup.categories.map { c -> Item(c, "${lineup.count(c)} channels", check = prefs.defaultCategory == c) { actions.setDefaultCategory(c); sub = null } }
        Sub.QUALITY -> QualityMode.entries.map { q ->
            Item(
                q.label,
                when (q) { QualityMode.AUTO -> "Best picture your connection can keep smooth"; QualityMode.DATA_SAVER -> "Up to 480p, about 1 Mbps"; QualityMode.BEST -> "Always the highest resolution" },
                check = prefs.quality == q,
            ) { actions.setQuality(q); sub = null }
        }
    }
    val title = sub?.title ?: "Settings"

    if (tv) {
        val first = remember(sub) { FocusRequester() }
        Box(Modifier.fillMaxSize().background(LtvColors.bgBase), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.width(540.dp).padding(top = 36.dp)) {
                Text(title, Modifier.padding(start = 12.dp, bottom = 14.dp), color = LtvColors.textPrimary, style = ts(28.sp, 800, -0.01f))
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp, horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(items, key = { _, it -> it.title }) { i, it ->
                        if (it.about) {
                            // The row takes focus; the card below it doesn't, so bring the whole block into view.
                            val bring = remember { BringIntoViewRequester() }
                            val scope = rememberCoroutineScope()
                            Column(Modifier.bringIntoViewRequester(bring), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                FocusItem(it.onClick, Modifier.fillMaxWidth(), onFocus = { scope.launch { bring.bringIntoView() } }) { f -> Row(Modifier.rowFocus(f, 8.dp, 1.02f, LtvColors.surface1)) { ItemBody(it, true, f) } }
                                AboutCard(true, version, listAt, lineup.list.channels.size)
                            }
                        } else FocusItem(it.onClick, Modifier.fillMaxWidth(), if (i == 0) first else null) { f -> Row(Modifier.rowFocus(f, 8.dp, 1.02f, LtvColors.surface1)) { ItemBody(it, true, f) } }
                    }
                }
            }
        }
        InitialFocus(first, sub)
    } else {
        Column(Modifier.fillMaxSize().background(LtvColors.bgBase).statusBarsPadding()) {
            PhoneTopBar(title, onBack = { if (sub != null) sub = null else onBack() })
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(items, key = { _, it -> it.title }) { _, it ->
                    Row(Modifier.fillMaxWidth().clickable(onClick = it.onClick)) { ItemBody(it, false, false) }
                    if (it.about) AboutCard(false, version, listAt, lineup.list.channels.size, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun ItemBody(it: Item, tv: Boolean, focused: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (tv) 52.dp else 64.dp).padding(horizontal = if (tv) 16.dp else 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LText(it.title, ts(if (tv) 15.sp else 16.sp, 600), LtvColors.textPrimary)
            it.sub?.let { s -> LText(s, ts(if (tv) 12.sp else 13.sp, 500), if (focused) LtvColors.textSecondary else LtvColors.textTertiary, maxLines = 2) }
        }
        it.value?.let { v -> Text("$v  ›", color = if (focused) LtvColors.accent else LtvColors.textSecondary, style = ts(if (tv) 13.sp else 14.sp, 600)) }
        it.toggle?.let { on -> Toggle(on) }
        it.check?.let { c -> Text(if (c) "✓" else "", Modifier.width(20.dp), color = LtvColors.accent, style = ts(16.sp, 800)) }
    }
}

/** Phone top app bar: back, title, optional trailing content. */
@Composable
fun PhoneTopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(PIcon.BACK, "Back", onClick = onBack)
        Text(title, Modifier.weight(1f).padding(start = 8.dp), color = LtvColors.textPrimary, style = ts(20.sp, 800), maxLines = 1)
        trailing()
    }
    Box(Modifier.fillMaxWidth().padding(top = 0.dp).heightIn(max = 1.dp).background(Color.Transparent))
}

/** Settings › About (BRANDING.md B3): app icon, name, version and list info, then the Studio Shibli credit. Not focusable. */
@Composable
internal fun AboutCard(tv: Boolean, version: String, listAt: Long, count: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (tv) 12.dp else 16.dp)
    val date = if (listAt > 0) SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(listAt)) else "unknown"
    Column(
        modifier.fillMaxWidth()
            .then(
                if (tv) Modifier.background(LtvColors.surface1, shape)
                    .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .06f), .35f to Color.Transparent), shape)
                    .border(1.dp, Color.White.copy(alpha = .09f), shape)
                else Modifier.background(LtvColors.surface1, shape),
            )
            .padding(if (tv) 22.dp else 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconArt(if (tv) 56.dp else 48.dp, if (tv) 14.dp else 12.dp)
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.app_name), color = LtvColors.textPrimary, style = ts(if (tv) 20.sp else 17.sp, 800))
                Text(
                    "Version $version · channel list $date · ${NumberFormat.getIntegerInstance(Locale.US).format(count)} channels",
                    color = LtvColors.textTertiary, style = ts(12.sp, 500),
                )
            }
        }
        Box(Modifier.padding(vertical = if (tv) 18.dp else 16.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .07f)))
        Text("DESIGNED AND BUILT BY", color = LtvColors.textTertiary, style = ts(11.sp, 700).copy(letterSpacing = 0.14.em))
        Spacer(Modifier.height(8.dp))
        Image(
            painterResource(R.drawable.brand_studio_shibli_wordmark), "Studio Shibli",
            Modifier.width(if (tv) 300.dp else 240.dp), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
        )
        if (tv) Text(
            "A personal app for family use. Channel streams come from public playlists and are not hosted by the app.",
            Modifier.padding(top = 14.dp), color = LtvColors.textSecondary, style = ts(12.sp, 500),
        )
    }
}
