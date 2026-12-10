package app.livetv.player

/**
 * Link failover rules (HANDOVER §5), as a pure state machine so it can be unit-tested with fake player events.
 *
 *  - Links are tried in order; every new tune resets to link 0.
 *  - A link that hasn't started playing within [startTimeoutMs] fails.
 *  - A player error fails the link.
 *  - Once a link has played, buffering for longer than [stallMs] fails it ("Weak signal · switched to backup link").
 *  - When every link has failed -> [Action.AllFailed].
 */
class Failover(
    private val linkCount: Int,
    private val startTimeoutMs: Long = 10_000,
    private val stallMs: Long = 6_000,
) {
    sealed interface Action {
        data class Play(val link: Int, val reason: Reason) : Action
        data object AllFailed : Action
    }

    enum class Reason { TUNE, ERROR, START_TIMEOUT, STALL, MANUAL }

    var link = 0; private set
    var hasPlayed = false; private set
    private var linkStartedAt = 0L
    private var bufferingSince = -1L
    private var failed = false

    val isFailed: Boolean get() = failed

    fun start(now: Long): Action {
        link = 0; hasPlayed = false; failed = false; linkStartedAt = now; bufferingSince = -1
        return Action.Play(0, Reason.TUNE)
    }

    fun manual(index: Int, now: Long): Action {
        link = index.coerceIn(0, linkCount - 1); hasPlayed = false; failed = false; linkStartedAt = now; bufferingSince = -1
        return Action.Play(link, Reason.MANUAL)
    }

    fun onReady() { hasPlayed = true; bufferingSince = -1 }

    fun onBuffering(now: Long) { if (bufferingSince < 0) bufferingSince = now }

    fun onError(now: Long): Action? = next(now, Reason.ERROR)

    /** Call periodically (e.g. every 500 ms). */
    fun tick(now: Long): Action? {
        if (failed) return null
        if (!hasPlayed && now - linkStartedAt >= startTimeoutMs) return next(now, Reason.START_TIMEOUT)
        if (hasPlayed && bufferingSince >= 0 && now - bufferingSince >= stallMs) return next(now, Reason.STALL)
        return null
    }

    private fun next(now: Long, reason: Reason): Action? {
        if (failed) return null
        if (link + 1 >= linkCount) { failed = true; return Action.AllFailed }
        link++; hasPlayed = false; linkStartedAt = now; bufferingSince = -1
        return Action.Play(link, reason)
    }
}

/** Signal level from the bandwidth estimate vs the playing format's bitrate (HANDOVER §5). */
object SignalLevel {
    enum class Level { SMOOTH, OK, WEAK }

    fun of(estimateBps: Long, formatBitrateBps: Int, rebufferedRecently: Boolean): Level {
        if (rebufferedRecently) return Level.WEAK
        if (formatBitrateBps <= 0) return if (estimateBps > 0) Level.SMOOTH else Level.OK
        val ratio = estimateBps.toDouble() / formatBitrateBps
        return when {
            ratio >= 1.5 -> Level.SMOOTH
            ratio >= 1.0 -> Level.OK
            else -> Level.WEAK
        }
    }
}

/** Picture quality the user picked in the info panel / settings. */
sealed interface Quality {
    data object Auto : Quality
    data object DataSaver : Quality
    data object Best : Quality
    data class Fixed(val height: Int) : Quality

    val label: String
        get() = when (this) {
            Auto -> "Auto (recommended)"
            DataSaver -> "Data saver"
            Best -> "Best quality"
            is Fixed -> "${height}p"
        }
}

/** Resolution badge text from the real video height: <720 SD, 720-1079 HD, >=1080 FHD -> "720p HD". */
fun resolutionLabel(height: Int): String = when {
    height <= 0 -> ""
    height < 720 -> "${height}p SD"
    height < 1080 -> "${height}p HD"
    else -> "${height}p FHD"
}
