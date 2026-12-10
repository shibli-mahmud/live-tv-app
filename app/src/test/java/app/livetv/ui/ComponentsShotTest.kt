package app.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.livetv.data.Channel
import app.livetv.data.Stream
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.DotsLoader
import app.livetv.ui.common.Heart
import app.livetv.ui.common.KeyCap
import app.livetv.ui.common.KeyHint
import app.livetv.ui.common.LiveTag
import app.livetv.ui.common.ResBadge
import app.livetv.ui.common.Signal
import app.livetv.ui.common.SignalBars
import app.livetv.ui.common.ToastPill
import app.livetv.ui.theme.LtvColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

fun sampleChannel(name: String, logo: String = "") = Channel(id = name.lowercase(), name = name, category = "Bangla News", logo = logo, streams = listOf(Stream("http://x")))

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = TV_QUALIFIERS)
class ComponentsShotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun components() = compose.shot("p2-2-components", isTv = true) {
        Column(Modifier.background(LtvColors.bgBase).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ChannelTile(sampleChannel("Jamuna TV"), 104.dp, 65.dp, 8.dp)
                ChannelTile(sampleChannel("Somoy TV"), 48.dp, 30.dp, 5.dp)
                ChannelTile(sampleChannel("বিটিভি"), 48.dp, 30.dp, 5.dp)
                ChannelTile(sampleChannel("Independent TV"), 48.dp, 30.dp, 5.dp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                SignalBars(Signal.SMOOTH); SignalBars(Signal.OK); SignalBars(Signal.WEAK)
                LiveTag(); ResBadge("720p HD"); KeyCap("OK"); KeyHint("▶", "Info & links"); Heart(11.dp)
            }
            ToastPill("Weak signal · switched to backup link")
            DotsLoader()
        }
    }
}
