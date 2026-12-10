package app.livetv.player

import androidx.media3.common.TrackSelectionParameters

/** Quality mode -> track selector parameters (HANDOVER §5). */
fun TrackSelectionParameters.withQuality(q: Quality): TrackSelectionParameters {
    val b = buildUpon()
        .clearVideoSizeConstraints()
        .setMaxVideoBitrate(Int.MAX_VALUE)
        .setMinVideoSize(0, 0)
        .setForceHighestSupportedBitrate(false)
        .setForceLowestBitrate(false)
    when (q) {
        Quality.Auto -> Unit
        Quality.DataSaver -> b.setMaxVideoSize(854, 480).setMaxVideoBitrate(1_000_000)
        Quality.Best -> b.setForceHighestSupportedBitrate(true)
        is Quality.Fixed -> b.setMaxVideoSize(Int.MAX_VALUE, q.height).setMinVideoSize(0, q.height)
    }
    return b.build()
}
