package app.livetv.ui

import app.livetv.data.forNetwork
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.livetv.AppGraph
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.QualityMode
import app.livetv.data.parseIsoMillis
import app.livetv.data.relativeTimeLong
import app.livetv.player.Quality
import app.livetv.ui.tv.player.TvPlayerMachine
import app.livetv.ui.tv.home.HeroAction
import app.livetv.ui.tv.home.TvHomeMachine
import app.livetv.data.isRadio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Screen { SPLASH, NO_LIST, ONBOARDING, HOME, PLAYER, CATEGORY, SEARCH, FAVORITES, SETTINGS }

/** App session: the lineup, navigation and the one player state machine. Survives config changes. */
class AppViewModel(app: Application) : AndroidViewModel(app), app.livetv.ui.screens.SettingsActions {
    val graph = AppGraph.get(app)
    private val repo = graph.repository
    private val prefsStore = graph.prefs

    val prefs: StateFlow<Prefs> = prefsStore.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs(autoplayLast = graph.isTv))
    val repoState = repo.state

    /** Rebuilt only when the list or the hidden categories change (not on every favorite). */
    val lineup: StateFlow<Lineup?> = combine(
        repo.state.map { it.list }.distinctUntilChanged(),
        prefsStore.prefs.map { it.hiddenCategories }.distinctUntilChanged(),
        prefsStore.prefs.map { it.customOrder }.distinctUntilChanged(),
        graph.scans.state.map { it.result }.distinctUntilChanged(),
        prefsStore.prefs.map { it.showUnavailable }.distinctUntilChanged(),
    ) { list, hidden, order, scan, showAll -> list?.let { Lineup(it.forNetwork(scan, showAll), hidden, order) } }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _screen = MutableStateFlow(Screen.SPLASH)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _machine = MutableStateFlow<TvPlayerMachine?>(null)
    val machine: StateFlow<TvPlayerMachine?> = _machine.asStateFlow()

    /** TV Home focus model (also drives the TV-style Home on phones until the phone UI is used). */
    val home = TvHomeMachine(
        scope = viewModelScope,
        onPlay = { play(it) },
        onAction = { a -> onHeroAction(a) },
        onToggleFavorite = { id -> viewModelScope.launch { prefsStore.toggleFavorite(id) } },
        onExit = { _exit.tryEmit(Unit) },
    )

    private val _exit = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Back pressed twice on Home: the activity finishes. */
    val exit: kotlinx.coroutines.flow.SharedFlow<Unit> = _exit

    private val foreground = MutableStateFlow(true)

    /** Live muted preview on the Home hero: on unless turned off or Data saver is on (HANDOVER §4.3). */
    val previewOn: StateFlow<Boolean> = combine(prefs, home.ui.map { it.hero }.distinctUntilChanged()) { p, hero ->
        graph.isTv && p.livePreview && p.quality != QualityMode.DATA_SAVER && hero != null && !hero.channel.isRadio
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Argument of the Category screen (null = the default/last category). */
    val categoryArg = MutableStateFlow<String?>(null)

    private val _toast = MutableStateFlow<String?>(null)
    /** Phone Home toast ("Showing channels from 3 hours ago", refresh results). */
    val toast: StateFlow<String?> = _toast.asStateFlow()
    private var toastJob: kotlinx.coroutines.Job? = null

    fun toast(msg: String) {
        if (graph.isTv) home.toast(msg)
        _toast.value = msg
        toastJob?.cancel()
        toastJob = viewModelScope.launch { kotlinx.coroutines.delay(3_000); _toast.value = null }
    }

    private fun staleToast() {
        val s = repo.state.value
        val at = s.fetchedAt.takeIf { it > 0 } ?: s.list?.updated?.let { parseIsoMillis(it) } ?: 0L
        toast("Showing channels from ${relativeTimeLong(at)}")
    }

    private var pendingLast: Lineup.Entry? = null
    private var started = false

    init { viewModelScope.launch { start() } }

    /** No list at all (no cache, asset failed, offline): the "Try again" card calls this. */
    fun retry() {
        if (_screen.value != Screen.NO_LIST) return
        _screen.value = Screen.SPLASH
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val t0 = android.os.SystemClock.elapsedRealtime()
        repo.load()
        android.util.Log.i("LiveTv", "load ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        if (repo.state.value.list == null) {
            // First launch without cache or asset: wait for the network (splash shows "Getting channels…").
            if (!runCatching { repo.refresh() }.getOrDefault(false) || repo.state.value.list == null) {
                _screen.value = Screen.NO_LIST; return
            }
        } else viewModelScope.launch { if (!runCatching { repo.refresh() }.getOrDefault(false)) staleToast() }
        if (started) return
        started = true
        viewModelScope.launch {
            val l = lineup.filterNotNull().first()
            android.util.Log.i("LiveTv", "lineup ready ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            val p = prefsStore.prefs.first()
            val m = TvPlayerMachine(
                scope = viewModelScope,
                port = graph.player,
                lineup = l,
                onHome = { goHome() },
                onWatched = { id -> viewModelScope.launch { prefsStore.watched(id) } },
                onToggleFavorite = { id -> viewModelScope.launch { prefsStore.toggleFavorite(id) } },
                onQualityMode = { q -> viewModelScope.launch { prefsStore.setQuality(q.toMode()) } },
            )
            m.setFavorites(p.favorites.toSet())
            m.setQualityMode(p.quality.toQuality())
            _machine.value = m
            launch { prefsStore.prefs.map { it.favorites.toSet() }.distinctUntilChanged().collect { m.setFavorites(it) } }
            launch { lineup.filterNotNull().collect { m.updateLineup(it) } }
            launch { combine(lineup.filterNotNull(), prefsStore.prefs) { li, pr -> li to pr }.collect { (li, pr) -> home.setData(li, pr) } }
            // Home hero preview follows the screen, the hero channel, the setting and the app being visible.
            launch {
                combine(_screen, previewOn, home.ui.map { it.hero }.distinctUntilChanged(), foreground) { s, on, hero, fg ->
                    if (s == Screen.HOME && fg) (if (on) hero else null) else Unit
                }.collect { target ->
                    when (target) {
                        is Lineup.Entry -> graph.player.preview(target.channel)
                        null -> graph.player.stop()
                        else -> Unit
                    }
                }
            }
            // Cold start: Home, or straight into the last channel when "Resume last channel" is on (TV default).
            val last = p.lastChannel?.let { l[it] }?.takeIf { p.autoplayLast }
            if (graph.isTv && !p.onboardingSeen) { pendingLast = last; _screen.value = Screen.ONBOARDING }
            else if (last != null) play(last) else _screen.value = Screen.HOME
            android.util.Log.i("LiveTv", "screen set ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        }
    }

    /** Onboarding "Got it". */
    fun onboardingDone() {
        viewModelScope.launch { prefsStore.setOnboardingSeen() }
        val last = pendingLast
        pendingLast = null
        if (last != null) play(last) else _screen.value = Screen.HOME
    }

    /** Open a secondary screen from Home. */
    fun open(s: Screen, category: String? = null) {
        if (s == Screen.CATEGORY) categoryArg.value = category
        _screen.value = s
    }

    /** Back from a secondary screen. */
    fun back() { _screen.value = Screen.HOME }

    // ---- Settings (HANDOVER §4.4-5) ----
    override fun refreshNow() = viewModelScope.launch {
        toast("Refreshing channel list…")
        if (runCatching { repo.refresh() }.getOrDefault(false)) toast("Channel list updated · ${repo.state.value.list?.channels?.size ?: 0} channels")
        else staleToast()
    }
    override fun setAutoplay(v: Boolean) = viewModelScope.launch { prefsStore.setAutoplay(v) }
    override fun setHidden(c: Set<String>) = viewModelScope.launch { prefsStore.setHidden(c) }
    override fun setDefaultCategory(c: String?) = viewModelScope.launch { prefsStore.setDefaultCategory(c) }
    override fun setLivePreview(v: Boolean) = viewModelScope.launch { prefsStore.setLivePreview(v) }
    fun setFavorites(ids: List<String>) = viewModelScope.launch { prefsStore.setFavorites(ids) }

    /** Saves the viewer's arrangement of one category ([ids] = the whole category, in the new order). */
    fun setCategoryOrder(category: String, ids: List<String>) = viewModelScope.launch {
        val inCat = lineup.value?.list?.channels?.filter { it.category == category }?.map { it.id }?.toSet() ?: return@launch
        prefsStore.setCustomOrder(prefs.value.customOrder.filter { it !in inCat } + ids)
    }

    /** Per-network channel check state (progress on Home, Settings). */
    val scan = graph.scans.state
    private var announceScan = false

    override fun checkNetworkNow() = viewModelScope.launch {
        if (scan.value.running) return@launch
        announceScan = true
        toast("Checking channels on this network…")
        if (graph.scans.ensureFresh(force = true) == null) { announceScan = false; toast("Not connected to the internet") }
    }

    override fun setShowUnavailable(v: Boolean) = viewModelScope.launch { prefsStore.setShowUnavailable(v) }

    init {
        // Say how many channels work when a check the viewer asked for, or the first check of a network, finishes.
        viewModelScope.launch {
            var wasRunning = false
            var firstForNetwork = false
            scan.collect { s ->
                if (s.running && !wasRunning) firstForNetwork = s.result == null
                if (wasRunning && !s.running && s.result != null && (announceScan || firstForNetwork)) {
                    announceScan = false
                    kotlinx.coroutines.delay(400)          // let the lineup rebuild first
                    toast("${lineup.value?.size ?: 0} channels work on this network")
                }
                wasRunning = s.running
            }
        }
    }

    override fun resetOrder() = viewModelScope.launch {
        prefsStore.setCustomOrder(emptyList())
        toast("Channel order reset")
    }
    fun toggleFavorite(id: String) = viewModelScope.launch { prefsStore.toggleFavorite(id) }
    override fun setQuality(q: QualityMode) {
        viewModelScope.launch { prefsStore.setQuality(q) }
        _machine.value?.setQualityMode(q.toQuality())
    }
    override fun clearCache() = viewModelScope.launch {
        repo.clearCache()
        runCatching {
            val loader = coil3.SingletonImageLoader.get(getApplication())
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        toast("Cache cleared")
    }

    fun play(e: Lineup.Entry) {
        val m = _machine.value ?: return
        _screen.value = Screen.PLAYER
        m.tune(e)
    }

    private fun onHeroAction(a: HeroAction) {
        val hero = home.ui.value.hero ?: return
        when (a) {
            HeroAction.CONTINUE -> play(hero)
            HeroAction.ALL -> open(Screen.CATEGORY, hero.channel.category)
            HeroAction.SEARCH -> open(Screen.SEARCH)
            HeroAction.FAVORITES -> open(Screen.FAVORITES)
            HeroAction.SETTINGS -> open(Screen.SETTINGS)
        }
    }

    fun goHome() {
        _screen.value = Screen.HOME
        if (!previewOn.value) graph.player.stop()
    }

    /** Activity onStart: resume the channel we were on (cable-TV behaviour); Home restarts its preview. */
    fun onForeground() {
        foreground.value = true
        if (_screen.value != Screen.PLAYER) return
        val m = _machine.value ?: return
        m.ui.value.current?.let(m::tune)
    }

    /** Activity onStop: stop streaming in the background. */
    fun onBackground() {
        foreground.value = false
        graph.player.stop()
    }

    suspend fun refresh() = repo.refresh()
}


fun QualityMode.toQuality(): Quality = when (this) {
    QualityMode.AUTO -> Quality.Auto
    QualityMode.DATA_SAVER -> Quality.DataSaver
    QualityMode.BEST -> Quality.Best
}

fun Quality.toMode(): QualityMode = when (this) {
    Quality.DataSaver -> QualityMode.DATA_SAVER
    Quality.Best -> QualityMode.BEST
    else -> QualityMode.AUTO
}
