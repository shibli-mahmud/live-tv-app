package app.livetv.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.livetv.ui.common.DotsLoader
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.LtvTheme
import app.livetv.ui.tv.home.TvHome
import app.livetv.ui.tv.player.TvPlayerScreen

@Composable
fun AppRoot(vm: AppViewModel, onExit: () -> Unit) {
    val isTv = vm.graph.isTv
    LtvTheme(isTv) {
        val screen by vm.screen.collectAsState()
        androidx.compose.runtime.LaunchedEffect(Unit) { vm.exit.collect { onExit() } }
        val machine by vm.machine.collectAsState()
        val m = machine
        when {
            screen == Screen.SPLASH || m == null -> Box(Modifier.fillMaxSize().background(LtvColors.bgBase), contentAlignment = Alignment.Center) {
                DotsLoader()
            }
            screen == Screen.PLAYER -> {
                // Remote BACK arrives via MainActivity.dispatchKeyEvent; this catches gesture/predictive back.
                BackHandler { m.onKey(app.livetv.ui.tv.player.RKey.BACK) }
                TvPlayerScreen(m, vm.graph.player) { aspect -> VideoSurface(vm.graph.player.player, aspect) }
            }
            else -> {
                val previewOn by vm.previewOn.collectAsState()
                BackHandler { vm.home.onKey(app.livetv.ui.tv.player.RKey.BACK) }
                TvHome(vm.home, previewOn) { VideoSurface(vm.graph.player.player, aspect = 2) }
            }
        }
    }
}

/** The video: PlayerView with a SurfaceView (not TextureView) and no controls. */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(player: ExoPlayer, aspect: Int) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setKeepContentOnPlayerReset(true)
                keepScreenOn = true
                isFocusable = false
                this.player = player
            }
        },
        update = {
            it.resizeMode = when (aspect) {
                1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}
