package app.livetv

import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** P3.1 temporary: plays Jamuna TV to verify the player core. Replaced in P3.2. */
class MainActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val repo by graph.repository.state.collectAsState()
            val ps by graph.player.state.collectAsState()
            val sig by graph.player.signal.collectAsState()
            LaunchedEffect(Unit) { graph.repository.load() }
            LaunchedEffect(repo.list) {
                val ch = repo.list?.channels?.firstOrNull { it.name.equals("Jamuna TV", true) } ?: return@LaunchedEffect
                graph.player.tune(ch)
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(-1, -1)
                        player = graph.player.player
                    }
                }, modifier = Modifier.fillMaxSize())
                Text("${ps.channelId} link ${ps.link + 1}/${ps.linkCount} ${ps.phase} ${ps.height}p $sig",
                    color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(16.dp))
            }
        }
    }

    override fun onStart() { super.onStart(); if (graph.player.state.value.channelId != null) graph.player.resume() }
    override fun onStop() { super.onStop(); graph.player.stop() }
}
