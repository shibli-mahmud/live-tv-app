package app.livetv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.livetv.AppGraph
import app.livetv.data.Lineup
import app.livetv.data.Prefs
import app.livetv.data.QualityMode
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Screen { SPLASH, HOME, PLAYER }

/** App session: the lineup, navigation and the one player state machine. Survives config changes. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val graph = AppGraph.get(app)
    private val repo = graph.repository
    private val prefsStore = graph.prefs

    val prefs: StateFlow<Prefs> = prefsStore.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs(autoplayLast = graph.isTv))
    val repoState = repo.state

    /** Rebuilt only when the list or the hidden categories change (not on every favorite). */
    val lineup: StateFlow<Lineup?> = combine(
        repo.state.map { it.list }.distinctUntilChanged(),
        prefsStore.prefs.map { it.hiddenCategories }.distinctUntilChanged(),
    ) { list, hidden -> list?.let { Lineup(it, hidden) } }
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

    init {
        viewModelScope.launch {
            repo.load()
            launch { runCatching { repo.refresh() } }
            val l = lineup.filterNotNull().first()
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
            val last = p.lastChannel?.let { l[it] }
            if (p.autoplayLast && last != null) play(last) else _screen.value = Screen.HOME
        }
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
            // Until the All-channels screen exists: watch the hero channel with the switcher open (prototype behaviour).
            HeroAction.ALL -> { play(hero); _machine.value?.openSwitcher() }
            else -> Unit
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
