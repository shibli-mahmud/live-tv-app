package app.livetv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

/**
 * Checks whether stream servers answer on the current network. A link "answers" when it returns 2xx with some content
 * (a playlist, a manifest or video bytes); only the first [maxBytes] are read, so a full check costs a few MB.
 */
class LinkScanner(
    client: OkHttpClient,
    private val concurrency: Int = 20,
    private val maxBytes: Int = 4096,
    timeoutMs: Long = 5000,
) {
    private val http = client.newBuilder()
        .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .callTimeout(timeoutMs + 2000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /** One link: true when it answers with content. */
    suspend fun probe(s: Stream): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(s.url).apply {
                header("User-Agent", s.headers["User-Agent"] ?: UA)
                s.headers.forEach { (k, v) -> if (!k.equals("User-Agent", true)) header(k, v) }
            }.build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use false
                val src = r.body?.source() ?: return@use false
                src.request(maxBytes.toLong())
                val head = src.buffer.snapshot().let { it.substring(0, minOf(it.size, maxBytes)) }.utf8()
                when {
                    head.isBlank() -> false
                    s.type == "hls" || head.startsWith("#EXTM3U") -> head.contains("#EXT")
                    else -> true                                   // DASH manifest or video bytes
                }
            }
        }.getOrDefault(false)
    }

    /**
     * Checks every server in [probes] (first answering link wins). [onProgress] gets (done, total) and the results so
     * far, about every [reportEvery] servers and at the end.
     */
    suspend fun scan(
        probes: Map<String, List<Stream>>,
        reportEvery: Int = 40,
        onProgress: suspend (done: Int, total: Int, results: Map<String, Boolean>) -> Unit,
    ): Map<String, Boolean> = coroutineScope {
        val results = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        val done = AtomicInteger()
        val gate = Semaphore(concurrency)
        val total = probes.size
        onProgress(0, total, emptyMap())
        probes.map { (host, links) ->
            async {
                gate.withPermit {
                    coroutineContext.ensureActive()
                    var ok = false
                    for (l in links) if (probe(l)) { ok = true; break }
                    results[host] = ok
                    val n = done.incrementAndGet()
                    if (n % reportEvery == 0 && n < total) onProgress(n, total, HashMap(results))
                }
            }
        }.awaitAll()
        onProgress(total, total, HashMap(results))
        results
    }

    private companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36"
    }
}
