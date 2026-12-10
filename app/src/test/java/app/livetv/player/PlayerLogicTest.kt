package app.livetv.player

import androidx.media3.common.TrackSelectionParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerLogicTest {

    @Test fun errorMovesToNextLinkThenAllFailed() {
        val f = Failover(3)
        assertEquals(Failover.Action.Play(0, Failover.Reason.TUNE), f.start(0))
        assertEquals(Failover.Action.Play(1, Failover.Reason.ERROR), f.onError(100))
        assertEquals(Failover.Action.Play(2, Failover.Reason.ERROR), f.onError(200))
        assertEquals(Failover.Action.AllFailed, f.onError(300))
        assertTrue(f.isFailed)
        assertNull(f.onError(400))
    }

    @Test fun startTimeoutAfter10s() {
        val f = Failover(2)
        f.start(0)
        assertNull(f.tick(9_999))
        assertEquals(Failover.Action.Play(1, Failover.Reason.START_TIMEOUT), f.tick(10_000))
    }

    @Test fun stallOnlyAfterHavingPlayed() {
        val f = Failover(2)
        f.start(0)
        f.onReady()
        f.onBuffering(1_000)
        assertNull(f.tick(6_999))
        assertEquals(Failover.Action.Play(1, Failover.Reason.STALL), f.tick(7_000))
        // new link hasn't played yet: buffering doesn't count as a stall, only the start timeout does
        f.onBuffering(7_100)
        assertNull(f.tick(12_000))
    }

    @Test fun recoveryClearsStall() {
        val f = Failover(2)
        f.start(0); f.onReady(); f.onBuffering(1_000); f.onReady()
        assertNull(f.tick(20_000))
    }

    @Test fun tuneResetsToFirstLink() {
        val f = Failover(3)
        f.start(0); f.onError(1); f.onError(2)
        assertEquals(Failover.Action.Play(0, Failover.Reason.TUNE), f.start(5))
        assertFalse(f.isFailed)
    }

    @Test fun signalThresholds() {
        assertEquals(SignalLevel.Level.SMOOTH, SignalLevel.of(3_000_000, 2_000_000, false))
        assertEquals(SignalLevel.Level.OK, SignalLevel.of(2_000_000, 2_000_000, false))
        assertEquals(SignalLevel.Level.WEAK, SignalLevel.of(1_900_000, 2_000_000, false))
        assertEquals(SignalLevel.Level.WEAK, SignalLevel.of(9_000_000, 2_000_000, true))
    }

    @Test fun qualityToTrackParams() {
        val base = TrackSelectionParameters.Builder().build()
        val saver = base.withQuality(Quality.DataSaver)
        assertEquals(854, saver.maxVideoWidth); assertEquals(480, saver.maxVideoHeight); assertEquals(1_000_000, saver.maxVideoBitrate)
        assertTrue(base.withQuality(Quality.Best).forceHighestSupportedBitrate)
        val fixed = base.withQuality(Quality.Fixed(720))
        assertEquals(720, fixed.maxVideoHeight); assertEquals(720, fixed.minVideoHeight)
        val auto = saver.withQuality(Quality.Auto)
        assertEquals(Int.MAX_VALUE, auto.maxVideoHeight); assertFalse(auto.forceHighestSupportedBitrate)
    }

    @Test fun resolutionBadge() {
        assertEquals("480p SD", resolutionLabel(480))
        assertEquals("720p HD", resolutionLabel(720))
        assertEquals("1080p FHD", resolutionLabel(1080))
    }
}
