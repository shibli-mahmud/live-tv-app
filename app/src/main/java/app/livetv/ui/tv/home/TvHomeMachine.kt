package app.livetv.ui.tv.home

import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.ui.tv.player.KeyTarget
import app.livetv.ui.tv.player.RKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeRow(val title: String, val items: List<Lineup.Entry>)

/** A hero button: the two designed ones plus the entry points to the spec-only screens. */
enum class HeroAction(val label: String) { CONTINUE("▶  Continue watching"), ALL("All channels"), SEARCH("Search"), FAVORITES("Favorites"), SETTINGS("Settings") }

data class TvHomeUi(
    val hero: Lineup.Entry? = null,
    /** True when [hero] is the last watched channel (eyebrow "CONTINUE WATCHING"). */
    val heroIsLast: Boolean = false,
    val rows: List<HomeRow> = emptyList(),
    /** 0 = hero buttons, r ≥ 1 = rows[r - 1]. */
    val row: Int = 0,
    val heroCol: Int = 0,
    /** Focused column per row title, so focus is remembered per row. */
    val cols: Map<String, Int> = emptyMap(),
    val toast: String? = null,
    val toastId: Int = 0,
    val favorites: Set<String> = emptySet(),
) {
    fun col(r: Int): Int = if (r == 0) heroCol else rows.getOrNull(r - 1)?.let { cols[it.title] ?: 0 }?.coerceAtMost((rows[r - 1].items.size - 1).coerceAtLeast(0)) ?: 0
    val focused: Lineup.Entry? get() = if (row == 0) null else rows.getOrNull(row - 1)?.items?.getOrNull(col(row))
}

/** TV Home focus model: a port of the prototype's homeKey(), with focus remembered per row. */
class TvHomeMachine(
    private val scope: CoroutineScope,
    private val onPlay: (Lineup.Entry) -> Unit,
    private val onAction: (HeroAction) -> Unit,
    private val onToggleFavorite: (String) -> Unit,
    private val onExit: () -> Unit,
) : KeyTarget {
    private val _ui = MutableStateFlow(TvHomeUi())
    val ui: StateFlow<TvHomeUi> = _ui.asStateFlow()
    private val s get() = _ui.value
    private var toastJob: Job? = null
    private var exitArmed = false
    private var exitJob: Job? = null

    /** Search / Favorites / Settings are added with the spec-only screens (P4.2). */
    var heroActions: List<HeroAction> = listOf(HeroAction.CONTINUE, HeroAction.ALL)

    /** Rows: Favorites, Recently watched, Live Events (if any), then one row per category in order (HANDOVER §4.3). */
    fun setData(lineup: Lineup, prefs: Prefs) {
        val rows = buildList {
            val fav = prefs.favorites.mapNotNull { lineup[it] }
            if (fav.isNotEmpty()) add(HomeRow("Favorites", fav))
            val recent = prefs.recent.mapNotNull { lineup[it] }
            if (recent.isNotEmpty()) add(HomeRow("Recently watched", recent))
            val cats = lineup.categories.sortedBy { if (it.equals("Live Events", true)) 0 else 1 }  // stable sort
            cats.forEach { c ->
                val l = lineup.inCategory(c)
                if (l.isNotEmpty()) add(HomeRow(c, l))
            }
        }
        val last = prefs.lastChannel?.let { lineup[it] }
        val hero = last ?: rows.firstOrNull { it.title !in setOf("Favorites", "Recently watched") }?.items?.firstOrNull()
        // Keep focus on the same row title when the rows change (e.g. a new favorite).
        val focusedTitle = s.rows.getOrNull(s.row - 1)?.title
        val newRow = if (s.row == 0 || focusedTitle == null) 0 else (rows.indexOfFirst { it.title == focusedTitle } + 1).let { if (it == 0) s.row.coerceAtMost(rows.size) else it }
        _ui.value = s.copy(hero = hero, heroIsLast = last != null, rows = rows, row = newRow, favorites = prefs.favorites.toSet())
    }

    private fun toast(msg: String) {
        _ui.value = s.copy(toast = msg, toastId = s.toastId + 1)
        toastJob?.cancel()
        toastJob = scope.launch { delay(3_000); _ui.value = s.copy(toast = null) }
    }

    override fun onKey(k: RKey) {
        if (k != RKey.BACK) exitArmed = false
        val u = s
        val len = { r: Int -> if (r == 0) heroActions.size else u.rows.getOrNull(r - 1)?.items?.size ?: 0 }
        when (k) {
            RKey.UP, RKey.CH_DOWN -> _ui.value = u.copy(row = (u.row - 1).coerceAtLeast(0))
            RKey.DOWN, RKey.CH_UP -> _ui.value = u.copy(row = (u.row + 1).coerceAtMost(u.rows.size))
            RKey.LEFT, RKey.RIGHT -> {
                val d = if (k == RKey.LEFT) -1 else 1
                val c = (u.col(u.row) + d).coerceIn(0, (len(u.row) - 1).coerceAtLeast(0))
                _ui.value = if (u.row == 0) u.copy(heroCol = c) else u.copy(cols = u.cols + (u.rows[u.row - 1].title to c))
            }
            RKey.OK -> {
                if (u.row == 0) {
                    val a = heroActions[u.heroCol]
                    if (a == HeroAction.CONTINUE) u.hero?.let(onPlay) else onAction(a)
                } else u.focused?.let(onPlay)
            }
            RKey.HOLD -> u.focused?.let { e ->
                val has = e.channel.id in u.favorites
                onToggleFavorite(e.channel.id)
                toast(if (has) "Removed from Favorites" else "Added to Favorites")
            }
            RKey.BACK -> {
                if (u.row > 0) { _ui.value = u.copy(row = 0); return }
                if (exitArmed) { exitArmed = false; onExit(); return }
                exitArmed = true
                toast("Press back again to close the app")
                exitJob?.cancel()
                exitJob = scope.launch { delay(2_500); exitArmed = false }
            }
        }
    }
}
