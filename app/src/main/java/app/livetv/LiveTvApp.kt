package app.livetv

import android.app.Application
import app.livetv.data.RefreshWorker
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okio.Path.Companion.toOkioPath

class LiveTvApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        val graph = AppGraph.get(this)
        runCatching { RefreshWorker.schedule(this) }
        graph.scans.start()
    }

    /** Logos: 15% memory cache, 50 MB disk cache, shared OkHttp client (HANDOVER §6). */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val graph = AppGraph.get(this)
        return ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.15).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("logos").toOkioPath()).maxSizeBytes(50L * 1024 * 1024).build() }
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { graph.http })) }
            .build()
    }
}
