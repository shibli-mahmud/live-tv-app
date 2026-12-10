package app.livetv.player

import app.livetv.data.Channel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** What the UI state machines need from the player; [PlayerController] in the app, a fake in tests. */
interface PlayerPort {
    val state: StateFlow<PlaybackState>
    val signal: StateFlow<SignalLevel.Level>
    val events: SharedFlow<PlayerEvent>
    fun tune(ch: Channel)
    fun retry()
    fun useLink(index: Int)
    fun setQuality(q: Quality)
    fun availableHeights(): List<Int>
    fun stats(): PlayerStats?
}

/** Advanced info box (HANDOVER §4.1-9): the only place numbers appear. */
data class PlayerStats(
    val type: String,
    val height: Int,
    val kbps: Int,
    val link: Int,
    val linkCount: Int,
    val host: String,
    val bufferSec: Float,
    val droppedFrames: Int,
)
