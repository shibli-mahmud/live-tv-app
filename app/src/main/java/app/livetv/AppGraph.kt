package app.livetv

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import app.livetv.data.ChannelRepository
import app.livetv.data.FileListStore
import app.livetv.data.NetworkScans
import app.livetv.data.OkHttpListFetcher
import app.livetv.data.UserPrefs
import app.livetv.player.PlayerController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Tiny manual DI: one instance of each long-lived object for the app's lifetime. */
class AppGraph private constructor(context: Context) {
    val app: Context = context.applicationContext
    /** TV UI when the system says TV, or the box has Leanback, or there is no touchscreen (cheap boxes often report "phone"). */
    val isTv: Boolean = (app.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType ==
        Configuration.UI_MODE_TYPE_TELEVISION ||
        app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        !app.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true).followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
    val repository = ChannelRepository(FileListStore(app), OkHttpListFetcher(http))
    val prefs = UserPrefs(app, isTv)
    /** App-lifetime scope for background work that outlives screens (per-network channel check). */
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    val scans = NetworkScans(app, http, repository, scope)
    /** Created on first use (main thread). */
    val player: PlayerController by lazy { PlayerController(app, http) }

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph = instance ?: synchronized(this) {
            instance ?: AppGraph(context).also { instance = it }
        }
    }
}
