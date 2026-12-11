package app.livetv.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.livetv.AppGraph
import app.livetv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Cached list in filesDir, bundled snapshot in assets/channels.json. */
class FileListStore(private val context: Context) : ListStore {
    private val file get() = File(context.filesDir, "channels.json")
    private val metaFile get() = File(context.filesDir, "channels.meta.json")

    override fun readCached(): Pair<String, ListMeta>? {
        if (!file.exists()) return null
        val meta = runCatching {
            val o = JSONObject(metaFile.readText())
            ListMeta(o.optString("etag").ifEmpty { null }, o.optString("lastModified").ifEmpty { null }, o.optLong("fetchedAt"))
        }.getOrDefault(ListMeta())
        return file.readText() to meta
    }

    override fun writeCached(text: String, meta: ListMeta) {
        val tmp = File(context.filesDir, "channels.json.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        metaFile.writeText(
            JSONObject().put("etag", meta.etag ?: "").put("lastModified", meta.lastModified ?: "").put("fetchedAt", meta.fetchedAt).toString(),
        )
    }

    override fun readAsset(): String? = runCatching { context.assets.open("channels.json").bufferedReader().use { it.readText() } }.getOrNull()

    override fun clear() {
        file.delete(); metaFile.delete()
    }
}

/** GET CHANNELS_URL with ETag / If-Modified-Since, 20 s timeout. OkHttp handles gzip transparently. */
class OkHttpListFetcher(private val client: OkHttpClient, private val url: String = BuildConfig.CHANNELS_URL) : ListFetcher {
    override suspend fun fetch(etag: String?, lastModified: String?): FetchResult = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).apply {
            etag?.let { header("If-None-Match", it) }
            lastModified?.let { header("If-Modified-Since", it) }
        }.build()
        val c = client.newBuilder().callTimeout(20, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
        try {
            c.newCall(req).execute().use { r ->
                when {
                    r.code == 304 -> FetchResult.NotModified
                    r.isSuccessful -> FetchResult.Fresh(r.body?.string().orEmpty(), r.header("ETag"), r.header("Last-Modified"))
                    else -> FetchResult.Failed("HTTP ${r.code}")
                }
            }
        } catch (e: Exception) {
            FetchResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}

/** Periodic background refresh every 6 h on any network (HANDOVER §2.2). */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = AppGraph.get(applicationContext)
        val repo = graph.repository
        repo.load()
        val ok = repo.refresh()
        // Also keep this network's channel check fresh (once a day; new servers in a refreshed list right away).
        runCatching { graph.scans.ensureFresh()?.join() }
        return if (ok) Result.success() else Result.retry()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("channel-refresh", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
