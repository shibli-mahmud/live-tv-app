package app.livetv.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.livetv.ui.screens.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import app.livetv.ui.phone.PhoneHome
import app.livetv.ui.phone.PhonePlayer
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.LtvTheme
import app.livetv.ui.tv.home.TvHome
import app.livetv.ui.tv.player.RKey
import app.livetv.ui.tv.player.TvPlayerScreen

@Composable
fun AppRoot(vm: AppViewModel, onExit: () -> Unit) {
    val isTv = vm.graph.isTv
    LtvTheme(isTv) {
        val screen by vm.screen.collectAsState()
        LaunchedEffect(Unit) { vm.exit.collect { onExit() } }
        val machine by vm.machine.collectAsState()
        val lineup by vm.lineup.collectAsState()
        val scanState by vm.scan.collectAsState()
        val m = machine
        val l = lineup
        when {
            screen == Screen.NO_LIST -> NoListScreen(isTv, vm::retry)
            screen == Screen.SPLASH || m == null || l == null -> SplashScreen(isTv)
            screen == Screen.ONBOARDING -> TvOnboarding(vm::onboardingDone)
            screen == Screen.SETTINGS -> {
                val prefs by vm.prefs.collectAsState()
                val repo by vm.repoState.collectAsState()
                Box(Modifier.fillMaxSize()) {
                    SettingsScreen(isTv, l, l.list.categories, prefs, repo.updating, vm, scanState, vm::back)
                    if (!isTv) PhoneToastHost(vm)
                }
            }
            screen == Screen.CATEGORY || screen == Screen.SEARCH || screen == Screen.FAVORITES -> {
                val prefs by vm.prefs.collectAsState()
                val start by vm.categoryArg.collectAsState()
                when {
                    screen == Screen.CATEGORY && isTv -> TvCategory(l, prefs, start, vm::play, vm::back, vm::setCategoryOrder)
                    screen == Screen.CATEGORY -> PhoneCategory(l, prefs, start, vm::play, vm::back, vm::setCategoryOrder)
                    screen == Screen.SEARCH && isTv -> TvSearch(l, prefs, vm::play, vm::back)
                    screen == Screen.SEARCH -> PhoneSearch(l, prefs, vm::play, vm::back)
                    isTv -> TvFavorites(l, prefs, { vm.setFavorites(it) }, { vm.toggleFavorite(it) }, vm::back)
                    else -> PhoneFavorites(l, prefs, vm::play, { vm.setFavorites(it) }, { vm.toggleFavorite(it) }, vm::back)
                }
            }
            isTv && screen == Screen.PLAYER -> {
                // Remote BACK arrives via MainActivity.dispatchKeyEvent; this catches gesture/predictive back.
                BackHandler { m.onKey(RKey.BACK) }
                TvPlayerScreen(m, vm.graph.player) { aspect -> VideoSurface(vm.graph.player.player, aspect) }
            }
            isTv -> {
                val previewOn by vm.previewOn.collectAsState()
                BackHandler { vm.home.onKey(RKey.BACK) }
                TvHome(vm.home, previewOn, scanStatus(scanState)) { VideoSurface(vm.graph.player.player, aspect = 2) }
            }
            screen == Screen.PLAYER -> {
                val activity = LocalContext.current as? Activity
                val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                Immersive(landscape)
                PhonePlayer(
                    m, vm.graph.player, landscape,
                    onBack = { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; vm.goHome() },
                    onRotate = {
                        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    },
                ) { aspect -> VideoSurface(vm.graph.player.player, aspect) }
            }
            else -> {
                val prefs by vm.prefs.collectAsState()
                val toast by vm.toast.collectAsState()
                PhoneHome(
                    l,
                    prefs, toast, onPlay = vm::play, status = scanStatus(scanState),
                    onSearch = { vm.open(Screen.SEARCH) }, onSettings = { vm.open(Screen.SETTINGS) },
                    onFavorites = { vm.open(Screen.FAVORITES) }, onAllChannels = { vm.open(Screen.CATEGORY, it) },
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PhoneToastHost(vm: AppViewModel) {
    val t by vm.toast.collectAsState()
    t?.let { app.livetv.ui.phone.PhoneToast(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) }
}

/** Landscape phone player: hide the system bars (swipe to peek). */
@Composable
private fun Immersive(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        val window = (view.context as? Activity)?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        if (on) {
            ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl?.hide(WindowInsetsCompat.Type.systemBars())
        } else ctl?.show(WindowInsetsCompat.Type.systemBars())
        onDispose { ctl?.show(WindowInsetsCompat.Type.systemBars()) }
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
