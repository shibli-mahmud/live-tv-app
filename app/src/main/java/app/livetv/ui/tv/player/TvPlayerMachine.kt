package app.livetv.ui.tv.player

import app.livetv.data.Channel
import app.livetv.data.Lineup
import app.livetv.data.Stream
import app.livetv.data.fitsSlowInternet
import app.livetv.data.isHd
import app.livetv.player.Phase
import app.livetv.player.PlayerEvent
import app.livetv.player.PlayerPort
import app.livetv.player.Quality
import app.livetv.player.SignalLevel
import app.livetv.ui.common.Signal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/** Remote keys after mapping Android key codes (HANDOVER §4.1 remote map). */
enum class RKey { UP, DOWN, LEFT, RIGHT, OK, HOLD, BACK, CH_UP, CH_DOWN }

/** Anything driven by the remote through [TvKeyHandler]. */
interface KeyTarget {
    fun onKey(k: RKey)
    fun onDigit(d: Int) {}
}

/** The one exclusive overlay on top of the video (HANDOVER §4.1 items 1–11). Toast and buffering are independent. */
sealed interface Overlay {
    data object None : Overlay
    data object Banner : Overlay
    data class Zap(val target: Lineup.Entry, val tick: Int) : Overlay
    data class Number(val digits: String) : Overlay
    data class Switcher(val onCategories: Boolean, val category: Int, val index: Int) : Overlay
    data class Info(val index: Int, val advanced: Boolean) : Overlay
    data class Error(val focus: Int) : Overlay
    data object ExitHint : Overlay
}

data class TvPlayerUi(
    val current: Lineup.Entry? = null,
    val overlay: Overlay = Overlay.None,
    val toast: String? = null,
    val toastId: Int = 0,
    val buffering: Boolean = false,
    val favorites: Set<String> = emptySet(),
    val quality: Quality = Quality.Auto,
    val aspect: Int = 0,
    val bannerId: Int = 0,
)

/** Rows of the info / links panel. */
sealed interface InfoItem {
    data class Link(val index: Int) : InfoItem
    data object QualityRow : InfoItem
    data object Aspect : InfoItem
    data object Favorite : InfoItem
    data object Advanced : InfoItem
}

val ASPECTS = listOf("Fit", "Fill", "Zoom")

/**
 * TV player overlay state machine: a port of the TV prototype's press()/zap()/tune()/swKey()/infoKey().
 * All timers run on [scope] so tests can drive them with virtual time.
 */
class TvPlayerMachine(
    private val scope: CoroutineScope,
    private val port: PlayerPort,
    lineup: Lineup,
    private val onHome: () -> Unit,
    private val onWatched: (String) -> Unit = {},
    private val onToggleFavorite: (String) -> Unit = {},
    private val onQualityMode: (Quality) -> Unit = {},
) : KeyTarget {
    var lineup: Lineup = lineup
        private set

    private val _ui = MutableStateFlow(TvPlayerUi())
    val ui: StateFlow<TvPlayerUi> = _ui.asStateFlow()

    private val timers = HashMap<String, Job>()
    private var bannerOnReady = false
    private var pendingLinkToast = -1
    private var lastPhase = Phase.IDLE

    init {
        scope.launch { port.state.collect { onPlayback(it.phase) } }
        scope.launch {
            port.events.collect {
                when (it) {
                    PlayerEvent.SwitchedToBackup -> toast("Weak signal · switched to backup link")
                    PlayerEvent.QualityDropped -> toast("Lower quality to keep playing")
                }
            }
        }
    }

    private val s get() = _ui.value
    private inline fun set(f: (TvPlayerUi) -> TvPlayerUi) { _ui.value = f(_ui.value) }

    private fun timer(key: String, ms: Long, block: () -> Unit) {
        timers[key]?.cancel()
        timers[key] = scope.launch { delay(ms); timers.remove(key); block() }
    }
    private fun cancel(key: String) { timers.remove(key)?.cancel() }

    fun updateLineup(l: Lineup) {
        lineup = l
        val cur = s.current ?: return
        l[cur.channel.id]?.let { e -> set { it.copy(current = e) } }
    }

    fun setFavorites(ids: Set<String>) = set { it.copy(favorites = ids) }

    fun setQualityMode(q: Quality) {
        set { it.copy(quality = q) }
        port.setQuality(q)
    }

    // ------------------------------------------------------------------ playback

    private fun onPlayback(phase: Phase) {
        lastPhase = phase
        when (phase) {
            Phase.STARTING, Phase.BUFFERING -> if (!s.buffering && timers["buf"] == null) timer("buf", 300) { set { it.copy(buffering = true) } }
            Phase.PLAYING -> {
                cancel("buf"); set { it.copy(buffering = false) }
                if (bannerOnReady) {
                    bannerOnReady = false
                    if (s.overlay == Overlay.None) showBanner()
                }
                if (pendingLinkToast > 0) { toast("Switched to link $pendingLinkToast"); pendingLinkToast = -1 }
            }
            Phase.FAILED -> {
                cancel("buf"); cancel("banner"); bannerOnReady = false
                set { it.copy(buffering = false, overlay = if (it.overlay is Overlay.Number) it.overlay else Overlay.Error(0)) }
            }
            Phase.IDLE -> { cancel("buf"); set { it.copy(buffering = false) } }
        }
    }

    // ------------------------------------------------------------------ actions

    /** Tune to a channel; resets to link 1 (HANDOVER §5). */
    fun tune(e: Lineup.Entry) {
        cancel("zap"); cancel("num"); cancel("banner"); cancel("exit")
        bannerOnReady = true
        pendingLinkToast = -1
        val q = if (s.quality is Quality.Fixed) Quality.Auto else s.quality
        if (q != s.quality) port.setQuality(q)
        set { it.copy(current = e, overlay = Overlay.None, quality = q) }
        port.tune(e.channel)
        // Handoff from the Home preview: the stream is already playing, so no READY transition will arrive.
        if (port.state.value.phase == Phase.PLAYING && port.state.value.channelId == e.channel.id) {
            bannerOnReady = false; set { it.copy(buffering = false) }; showBanner()
        }
        onWatched(e.channel.id)
    }

    private fun showBanner() {
        set { it.copy(overlay = Overlay.Banner, bannerId = it.bannerId + 1) }
        timer("banner", BANNER_HOLD_MS) { if (s.overlay == Overlay.Banner) set { it.copy(overlay = Overlay.None) } }
    }

    fun toast(msg: String) {
        set { it.copy(toast = msg, toastId = it.toastId + 1) }
        timer("toast", TOAST_MS) { set { it.copy(toast = null) } }
    }

    private fun zap(d: Int) {
        val cur = s.current ?: return
        val base = (s.overlay as? Overlay.Zap)?.target ?: cur
        val target = lineup.zap(base, d)
        val tick = ((s.overlay as? Overlay.Zap)?.tick ?: 0) + 1
        cancel("banner"); cancel("exit")
        set { it.copy(overlay = Overlay.Zap(target, tick)) }
        timer("zap", ZAP_COMMIT_MS) { tune(target) }
    }

    fun digit(d: Int) {
        val digits = (((s.overlay as? Overlay.Number)?.digits ?: "") + d).take(4)
        cancel("banner"); cancel("exit"); cancel("zap")
        set { it.copy(overlay = Overlay.Number(digits)) }
        timer("num", NUMBER_COMMIT_MS) { commitNumber() }
    }

    private fun commitNumber() {
        cancel("num")
        val digits = (s.overlay as? Overlay.Number)?.digits ?: return
        val e = lineup.exact(digits)
        if (e != null) return tune(e)
        set { it.copy(overlay = Overlay.None) }
        val n = digits.toIntOrNull() ?: return
        toast("No channel $n. Channels go up to ${NumberFormat.getIntegerInstance(Locale.US).format(lineup.maxNumber)}")
    }

    /** Preview line under the typed digits. */
    fun numberPreview(digits: String): String {
        val e = lineup.exact(digits)
        return when {
            e != null -> e.channel.name
            (digits.toIntOrNull() ?: 0) > lineup.maxNumber -> "No such channel"
            else -> "…"
        }
    }

    fun toggleFavorite(id: String? = null) {
        val target = id ?: s.current?.channel?.id ?: return
        val has = target in s.favorites
        set { it.copy(favorites = if (has) it.favorites - target else it.favorites + target) }
        onToggleFavorite(target)
        toast(if (has) "Removed from Favorites" else "Added to Favorites")
    }

    // ------------------------------------------------------------------ touch actions (phone UI)

    /** Swipe on the video: zap with the ticker, tune 600 ms after the last swipe. */
    fun zapBy(d: Int) = zap(d)

    /** Single tap on the video toggles the banner. */
    fun toggleBanner() {
        if (s.overlay == Overlay.Banner) hideBanner() else if (s.overlay == Overlay.None) showBanner()
    }

    fun hideBanner() { if (s.overlay == Overlay.Banner) { cancel("banner"); set { it.copy(overlay = Overlay.None) } } }

    fun setAspect(i: Int) = set { it.copy(aspect = i.coerceIn(0, ASPECTS.size - 1)) }

    /** Pick a link (info sheet / panel). */
    fun selectLink(index: Int) {
        if (index == port.state.value.link) return toast("Already using link ${index + 1}")
        pendingLinkToast = index + 1
        port.useLink(index)
    }

    fun retry() { s.current?.let(::tune) }
    fun nextChannel() { s.current?.let { tune(lineup.zap(it, 1)) } }

    /** Quality from the phone chips; Auto / Data saver / Best are remembered. */
    fun pickQuality(q: Quality) {
        setQualityMode(q)
        if (q !is Quality.Fixed) onQualityMode(q)
    }

    fun openSwitcher() {
        val cur = s.current ?: return
        cancel("banner"); cancel("exit")
        set { it.copy(overlay = Overlay.Switcher(false, cur.categoryIndex, cur.indexInCategory)) }
    }

    fun qualities(): List<Quality> {
        val ch = s.current?.channel
        val heights = port.availableHeights().filter { it >= 240 }.distinct()
        val fixed = heights.ifEmpty { if (ch?.isHd == true) listOf(1080, 720, 480) else listOf(480, 360) }
        return listOf(Quality.Auto, Quality.DataSaver, Quality.Best) + fixed.map { Quality.Fixed(it) }
    }

    fun infoItems(): List<InfoItem> {
        val n = s.current?.channel?.streams?.size ?: 0
        return (0 until n).map { InfoItem.Link(it) } +
            listOf(InfoItem.QualityRow, InfoItem.Aspect, InfoItem.Favorite, InfoItem.Advanced)
    }

    /** Smooth / OK / Weak for a link row: live signal for the one in use, the tested score for the rest. */
    fun linkSignal(index: Int): Signal {
        val ch = s.current?.channel ?: return Signal.OK
        if (index == port.state.value.link) return port.signal.value.toUi()
        return ch.streams.getOrNull(index)?.testedSignal() ?: Signal.WEAK
    }

    // ------------------------------------------------------------------ keys

    override fun onDigit(d: Int) {
        if (s.current == null) return
        digit(d)
    }

    override fun onKey(k: RKey) {
        val cur = s.current ?: return
        when (val o = s.overlay) {
            is Overlay.Number -> {
                if (k == RKey.OK) commitNumber()
                else if (k == RKey.BACK) { cancel("num"); set { it.copy(overlay = Overlay.None) } }
                return
            }
            is Overlay.Error -> {
                when (k) {
                    RKey.LEFT, RKey.RIGHT -> set { it.copy(overlay = Overlay.Error(1 - o.focus)) }
                    RKey.OK -> if (o.focus == 0) tune(cur) else tune(lineup.zap(cur, 1))
                    RKey.UP, RKey.CH_DOWN -> zap(-1)
                    RKey.DOWN, RKey.CH_UP -> zap(1)
                    RKey.BACK -> { set { it.copy(overlay = Overlay.None) }; onHome() }
                    else -> Unit
                }
                return
            }
            is Overlay.Zap -> when (k) {
                RKey.OK -> return tune(o.target)
                RKey.BACK -> { cancel("zap"); set { it.copy(overlay = Overlay.None) }; return }
                else -> Unit
            }
            is Overlay.Switcher -> return switcherKey(k, o)
            is Overlay.Info -> return infoKey(k, o)
            else -> Unit
        }
        when (k) {
            RKey.UP, RKey.CH_DOWN -> zap(-1)
            RKey.DOWN, RKey.CH_UP -> zap(1)
            RKey.LEFT -> openSwitcher()
            RKey.RIGHT -> { cancel("banner"); cancel("exit"); set { it.copy(overlay = Overlay.Info(0, false)) } }
            RKey.OK -> {
                if (s.buffering && s.overlay != Overlay.Banner) return
                if (s.overlay == Overlay.Banner) openSwitcher() else { cancel("exit"); showBanner() }
            }
            RKey.HOLD -> toggleFavorite()
            RKey.BACK -> when (s.overlay) {
                Overlay.Banner -> { cancel("banner"); set { it.copy(overlay = Overlay.None) } }
                Overlay.ExitHint -> { cancel("exit"); set { it.copy(overlay = Overlay.None) }; onHome() }
                else -> {
                    set { it.copy(overlay = Overlay.ExitHint) }
                    timer("exit", EXIT_HINT_MS) { if (s.overlay == Overlay.ExitHint) set { it.copy(overlay = Overlay.None) } }
                }
            }
        }
    }

    private fun switcherKey(k: RKey, o: Overlay.Switcher) {
        val cats = lineup.categories
        if (k == RKey.BACK) return set { it.copy(overlay = Overlay.None) }
        if (!o.onCategories) {
            val list = lineup.inCategory(cats[o.category])
            val len = list.size.coerceAtLeast(1)
            when (k) {
                RKey.UP -> set { it.copy(overlay = o.copy(index = (o.index - 1 + len) % len)) }
                RKey.DOWN -> set { it.copy(overlay = o.copy(index = (o.index + 1) % len)) }
                RKey.LEFT -> set { it.copy(overlay = o.copy(onCategories = true)) }
                RKey.OK -> list.getOrNull(o.index)?.let(::tune)
                RKey.HOLD -> list.getOrNull(o.index)?.let { toggleFavorite(it.channel.id) }
                RKey.RIGHT -> set { it.copy(overlay = Overlay.None) }
                RKey.CH_UP -> set { it.copy(overlay = o.copy(index = (o.index + 1) % len)) }
                RKey.CH_DOWN -> set { it.copy(overlay = o.copy(index = (o.index - 1 + len) % len)) }
                else -> Unit
            }
        } else {
            val n = cats.size
            val cur = s.current
            fun go(c: Int) = set {
                it.copy(overlay = o.copy(category = c, index = if (cur != null && c == cur.categoryIndex) cur.indexInCategory else 0))
            }
            when (k) {
                RKey.UP -> go((o.category - 1 + n) % n)
                RKey.DOWN -> go((o.category + 1) % n)
                RKey.RIGHT, RKey.OK -> set { it.copy(overlay = o.copy(onCategories = false)) }
                else -> Unit
            }
        }
    }

    private fun infoKey(k: RKey, o: Overlay.Info) {
        val items = infoItems()
        when (k) {
            RKey.BACK -> return set { it.copy(overlay = Overlay.None) }
            RKey.UP -> return set { it.copy(overlay = o.copy(index = (o.index - 1).coerceAtLeast(0))) }
            RKey.DOWN -> return set { it.copy(overlay = o.copy(index = (o.index + 1).coerceAtMost(items.size - 1))) }
            RKey.OK, RKey.LEFT, RKey.RIGHT -> Unit
            else -> return
        }
        val step = if (k == RKey.LEFT) -1 else 1
        when (val it = items.getOrNull(o.index) ?: return) {
            InfoItem.QualityRow -> {
                val q = qualities()
                val i = q.indexOf(s.quality).coerceAtLeast(0)
                val next = q[(i + step + q.size) % q.size]
                setQualityMode(next)
                if (next !is Quality.Fixed) onQualityMode(next)
            }
            InfoItem.Aspect -> set { u -> u.copy(aspect = (u.aspect + step + ASPECTS.size) % ASPECTS.size) }
            else -> {
                if (k != RKey.OK) return
                when (it) {
                    is InfoItem.Link -> {
                        if (it.index == port.state.value.link) return toast("Already using link ${it.index + 1}")
                        pendingLinkToast = it.index + 1
                        port.useLink(it.index)
                    }
                    InfoItem.Favorite -> toggleFavorite()
                    InfoItem.Advanced -> set { u -> u.copy(overlay = o.copy(advanced = !o.advanced)) }
                    else -> Unit
                }
            }
        }
    }

    companion object {
        const val BANNER_HOLD_MS = 4_000L
        const val TOAST_MS = 3_000L
        const val ZAP_COMMIT_MS = 600L
        const val NUMBER_COMMIT_MS = 1_500L
        const val EXIT_HINT_MS = 2_500L
    }
}

fun SignalLevel.Level.toUi(): Signal = when (this) {
    SignalLevel.Level.SMOOTH -> Signal.SMOOTH
    SignalLevel.Level.OK -> Signal.OK
    SignalLevel.Level.WEAK -> Signal.WEAK
}

/** Tested score of a link that's not playing: smooth + fits a slow line = Smooth, smooth = OK, else Weak. */
fun Stream.testedSignal(): Signal = when {
    smooth && fitsSlowInternet -> Signal.SMOOTH
    smooth -> Signal.OK
    else -> Signal.WEAK
}

/** "720p" for a link's best resolution, or "" when unknown. */
fun Stream.bestLabel(): String = maxOf(maxHeight, height).let { if (it > 0) "${it}p" else "" }

fun Channel.linksLabel(): String = streams.size.let { if (it == 1) "1 link" else "$it links" }
