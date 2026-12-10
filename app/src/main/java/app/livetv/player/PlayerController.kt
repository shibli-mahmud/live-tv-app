package app.livetv.player

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import app.livetv.BuildConfig
import app.livetv.data.Channel
import app.livetv.data.Stream
import app.livetv.data.clearKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

enum class Phase { IDLE, STARTING, PLAYING, BUFFERING, FAILED }

/** Small, separately collected player state (HANDOVER §6). */
data class PlaybackState(
    val channelId: String? = null,
    val link: Int = 0,
    val linkCount: Int = 0,
    val phase: Phase = Phase.IDLE,
    val height: Int = 0,
)

sealed interface PlayerEvent {
    /** Failover moved to a backup link: toast "Weak signal · switched to backup link". */
    data object SwitchedToBackup : PlayerEvent
    /** Auto picked a lower rendition: toast "Lower quality to keep playing" (once per tune). */
    data object QualityDropped : PlayerEvent
}

/**
 * One ExoPlayer for the app's lifetime (HANDOVER §5). Call on the main thread.
 */
@OptIn(UnstableApi::class)
class PlayerController(context: Context, private val http: OkHttpClient) : PlayerPort {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bandwidth = DefaultBandwidthMeter.getSingletonInstance(app)

    val player: ExoPlayer = ExoPlayer.Builder(app)
        .setBandwidthMeter(bandwidth)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(8_000, 20_000, 1_500, 3_000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        )
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            playWhenReady = true
        }

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _signal = MutableStateFlow(SignalLevel.Level.OK)
    override val signal: StateFlow<SignalLevel.Level> = _signal.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 4)
    override val events: SharedFlow<PlayerEvent> = _events

    var quality: Quality = Quality.Auto
        private set

    private var channel: Channel? = null
    private var failover = Failover(1)
    private var lastRebufferAt = -1L
    private var lastSignalAt = 0L
    private var lastHeight = 0
    private var droppedHintShown = false
    private var ticker: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val now = SystemClock.elapsedRealtime()
                when (playbackState) {
                    Player.STATE_READY -> {
                        failover.onReady()
                        update { it.copy(phase = Phase.PLAYING) }
                    }
                    Player.STATE_BUFFERING -> {
                        if (failover.hasPlayed) lastRebufferAt = now
                        failover.onBuffering(now)
                        update { it.copy(phase = if (failover.hasPlayed) Phase.BUFFERING else Phase.STARTING) }
                    }
                    Player.STATE_ENDED -> {
                        // A live stream "ended": treat it like an error so we move on.
                        failover.onError(now)?.let(::apply)
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (channel == null) return
                failover.onError(SystemClock.elapsedRealtime())?.let(::apply)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val h = videoSize.height
                if (h <= 0) return
                if (quality == Quality.Auto && lastHeight > 0 && h < lastHeight && !droppedHintShown) {
                    droppedHintShown = true
                    _events.tryEmit(PlayerEvent.QualityDropped)
                }
                lastHeight = h
                update { it.copy(height = h) }
            }

            override fun onTracksChanged(tracks: Tracks) = Unit
        })
    }

    /** Tune to a channel from link 1 (resets failover). */
    /** True while the Home hero plays a muted, lowest-variant preview. */
    var previewing = false
        private set

    /** Home hero live preview (HANDOVER §4.3): muted, lowest variant. Keeps playing if it's already this channel. */
    fun preview(ch: Channel) {
        val live = _state.value.phase.let { it == Phase.PLAYING || it == Phase.BUFFERING || it == Phase.STARTING }
        player.volume = 0f
        player.trackSelectionParameters = player.trackSelectionParameters.withQuality(quality).buildUpon().setForceLowestBitrate(true).build()
        previewing = true
        if (channel?.id == ch.id && live) return
        start(ch)
    }

    override fun tune(ch: Channel) {
        if (previewing) {
            previewing = false
            player.volume = 1f
            player.trackSelectionParameters = player.trackSelectionParameters.withQuality(quality)
            // The preview is already this channel: keep the stream, just unmute and let ABR climb.
            val live = _state.value.phase.let { it == Phase.PLAYING || it == Phase.BUFFERING || it == Phase.STARTING }
            if (channel?.id == ch.id && live) return
        }
        start(ch)
    }

    private fun start(ch: Channel) {
        channel = ch
        failover = Failover(ch.streams.size.coerceAtLeast(1))
        lastHeight = 0
        droppedHintShown = false
        lastRebufferAt = -1
        _signal.value = SignalLevel.Level.OK
        apply(failover.start(SystemClock.elapsedRealtime()))
        startTicker()
    }

    /** Retry from link 1 (error card "Try again"). */
    override fun retry() { channel?.let(::tune) }

    /** Pick a specific link from the info panel. */
    override fun useLink(index: Int) {
        if (channel == null) return
        apply(failover.manual(index, SystemClock.elapsedRealtime()))
        startTicker()
    }

    override fun setQuality(q: Quality) {
        quality = q
        if (!previewing) player.trackSelectionParameters = player.trackSelectionParameters.withQuality(q)
    }

    /** Available video heights of the current stream, highest first (for the quality picker). */
    override fun availableHeights(): List<Int> = player.currentTracks.groups
        .filter { it.type == C.TRACK_TYPE_VIDEO }
        .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it).height } }
        .filter { it > 0 }.distinct().sortedDescending()

    override fun stats(): PlayerStats? {
        val ch = channel ?: return null
        val s = _state.value
        val stream = ch.streams.getOrNull(s.link) ?: return null
        val fmt = player.videoFormat
        val kbps = ((fmt?.bitrate?.takeIf { it > 0 } ?: bandwidth.bitrateEstimate.toInt()) / 1000).coerceAtLeast(0)
        val host = runCatching { java.net.URI(stream.url).host }.getOrNull() ?: ""
        val buf = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0)) / 1000f
        val dropped = player.videoDecoderCounters?.droppedBufferCount ?: 0
        val type = when (stream.type) { "dash" -> "DASH"; "direct" -> "Direct"; else -> "HLS" }
        return PlayerStats(type, fmt?.height ?: 0, kbps, s.link + 1, s.linkCount, host, buf, dropped)
    }

    fun stop() {
        ticker?.cancel()
        player.stop()
        update { it.copy(phase = Phase.IDLE) }
    }

    /** Lifecycle onStart: resume the current channel live (from link 1). */
    fun resume() { channel?.let(::tune) }

    fun release() {
        scope.coroutineContext[Job]?.cancel()
        player.release()
    }

    // ---------------------------------------------------------------------------------------

    private fun apply(action: Failover.Action) {
        val ch = channel ?: return
        when (action) {
            Failover.Action.AllFailed -> {
                ticker?.cancel()
                player.stop()
                update { it.copy(phase = Phase.FAILED) }
            }
            is Failover.Action.Play -> {
                if (action.reason != Failover.Reason.TUNE && action.reason != Failover.Reason.MANUAL)
                    _events.tryEmit(PlayerEvent.SwitchedToBackup)
                val stream = ch.streams.getOrNull(action.link)
                if (stream == null) { update { it.copy(phase = Phase.FAILED) }; return }
                _state.value = PlaybackState(ch.id, action.link, ch.streams.size, Phase.STARTING, 0)
                lastHeight = 0
                // Debug flag: make link 1 unplayable to exercise failover on a device.
                val url = if (BuildConfig.DEBUG_BREAK_FIRST_LINK && action.link == 0 && action.reason == Failover.Reason.TUNE)
                    "http://127.0.0.1:9/broken.m3u8" else stream.url
                player.setMediaSource(buildSource(stream, url))
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(500)
                val now = SystemClock.elapsedRealtime()
                failover.tick(now)?.let(::apply)
                if (now - lastSignalAt >= 2_000) {
                    lastSignalAt = now
                    val fmt = player.videoFormat ?: player.audioFormat
                    val recent = lastRebufferAt >= 0 && now - lastRebufferAt < 30_000
                    _signal.value = SignalLevel.of(bandwidth.bitrateEstimate, fmt?.bitrate ?: 0, recent)
                }
            }
        }
    }

    private inline fun update(f: (PlaybackState) -> PlaybackState) { _state.value = f(_state.value) }

    private fun buildSource(stream: Stream, url: String): MediaSource {
        val headers = stream.headers.filterKeys { !it.equals("User-Agent", true) }
        val ua = stream.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
            ?: "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
        val dsf = OkHttpDataSource.Factory(http).setUserAgent(ua).setDefaultRequestProperties(headers)
        val type = when {
            stream.type == "dash" || url.contains(".mpd", true) -> "dash"
            stream.type == "hls" || url.contains(".m3u8", true) -> "hls"
            else -> "direct"
        }
        return when (type) {
            "dash" -> {
                val item = MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_MPD).build()
                val f = DashMediaSource.Factory(dsf)
                val keys = stream.clearKeys()
                if (keys.isNotEmpty()) {
                    val drm = DefaultDrmSessionManager.Builder()
                        .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                        .setMultiSession(false)
                        .build(LocalMediaDrmCallback(clearKeyJson(keys).toByteArray()))
                    f.setDrmSessionManagerProvider { drm }
                }
                f.createMediaSource(item)
            }
            "hls" -> HlsMediaSource.Factory(dsf).setAllowChunklessPreparation(true)
                .createMediaSource(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
            else -> ProgressiveMediaSource.Factory(dsf).createMediaSource(MediaItem.fromUri(url))
        }
    }

    companion object {
        /** JWK set for ClearKey: hex kid/key -> base64url without padding. */
        fun clearKeyJson(keys: List<Pair<String, String>>): String = keys.joinToString(
            prefix = """{"keys":[""", postfix = """],"type":"temporary"}""", separator = ","
        ) { (kid, key) -> """{"kty":"oct","k":"${b64(key)}","kid":"${b64(kid)}"}""" }

        private fun b64(hex: String): String {
            val bytes = ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        }
    }
}
