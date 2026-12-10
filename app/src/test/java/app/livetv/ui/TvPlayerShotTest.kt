package app.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import app.livetv.data.Channel
import app.livetv.data.Lineup
import app.livetv.data.parseChannelList
import app.livetv.player.Phase
import app.livetv.player.PlaybackState
import app.livetv.player.PlayerEvent
import app.livetv.player.PlayerPort
import app.livetv.player.PlayerStats
import app.livetv.player.Quality
import app.livetv.player.SignalLevel
import app.livetv.ui.tv.player.RKey
import app.livetv.ui.tv.player.TvPlayerMachine
import app.livetv.ui.tv.player.TvPlayerScreen
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Fake player for screenshots: always "playing" link 1 at 720p, Smooth. */
class ShotPort : PlayerPort {
    override val state = MutableStateFlow(PlaybackState())
    override val signal = MutableStateFlow(SignalLevel.Level.SMOOTH)
    override val events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 4)
    var nextPhase = Phase.PLAYING
    override fun tune(ch: Channel) { state.value = PlaybackState(ch.id, 0, ch.streams.size, nextPhase, if (nextPhase == Phase.PLAYING) 720 else 0) }
    override fun retry() = Unit
    override fun useLink(index: Int) = Unit
    override fun setQuality(q: Quality) = Unit
    override fun availableHeights() = listOf(1080, 720, 480)
    override fun stats() = PlayerStats("HLS", 720, 2_184, 1, 3, "cdn.example.net", 4.2f, 0)
}

/** Static stand-in for the video: the prototype's "news" scene gradient. */
fun newsScene() = Modifier.fillMaxSize().background(
    Brush.verticalGradient(
        0f to Color(0xFF123A6E), .34f to Color(0xFF2D6FB8), .60f to Color(0xFF62B0EA),
        .605f to Color(0xFFE6C69C), .82f to Color(0xFFB9784A), 1f to Color(0xFF5E361F),
    )
)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class TvPlayerShotTest {
    @get:Rule val compose = createComposeRule()

    private val lineup by lazy {
        val list = parseChannelList(File("src/main/assets/channels.json").readText())
        Lineup(list.copy(channels = list.channels.map { it.copy(logo = "") }))   // monograms, like the references
    }
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val port = ShotPort()

    private fun entry(name: String) = lineup.entries.first { it.channel.name == name }

    /** HANDOVER §8 seed: Bangla News, Jamuna TV playing, a few favorites. */
    private fun seeded(phase: Phase = Phase.PLAYING, channel: String = "Jamuna TV"): TvPlayerMachine {
        port.nextPhase = phase
        val m = TvPlayerMachine(scope, port, lineup, onHome = {})
        val fav = listOf("Jamuna TV", "Independent TV", "Somoy TV").map { entry(it).channel.id }.toSet()
        m.setFavorites(fav)
        m.tune(entry(channel))
        return m
    }

    private fun render(name: String, m: TvPlayerMachine) = compose.shot(name, isTv = true) {
        TvPlayerScreen(m, port) { Box(newsScene()) }
    }

    @Test fun banner03() = render("p3-2-03-banner", seeded())

    @Test fun clean04() = render("p3-2-04-clean", seeded().also { it.onKey(RKey.BACK) })

    @Test fun switcher02() {
        val m = seeded()
        m.onKey(RKey.LEFT)
        val news = lineup.inCategory("Bangla News")
        val from = news.indexOfFirst { it.channel.name == "Jamuna TV" }
        val to = news.indexOfFirst { it.channel.name == "Independent TV" }
        repeat(Math.floorMod(to - from, news.size)) { m.onKey(RKey.DOWN) }
        render("p3-2-02-switcher", m)
    }

    @Test fun zap() = render("p3-2-zap", seeded().also { it.onKey(RKey.DOWN) })

    @Test fun number() = render("p3-2-number", seeded().also { it.onDigit(3); it.onDigit(0); it.onDigit(5) })

    @Test fun info() = render("p3-2-info", seeded().also { it.onKey(RKey.RIGHT); repeat(10) { _ -> it.onKey(RKey.DOWN) }; it.onKey(RKey.OK) })

    @Test fun error() = render("p3-2-error", seeded().also { port.state.value = port.state.value.copy(phase = Phase.FAILED) })

    @Test fun buffering() {
        val m = seeded(Phase.STARTING)
        scope.testScheduler.advanceTimeBy(301)
        render("p3-2-buffering", m)
    }

    @Test fun radio() = render("p3-2-radio", seeded(channel = lineup.inCategory("Radio").first().channel.name))

    @Test fun toastAndExit() = render("p3-2-toast-exit", seeded().also { it.onKey(RKey.BACK); it.onKey(RKey.BACK); it.toast("Weak signal · switched to backup link") })
}
