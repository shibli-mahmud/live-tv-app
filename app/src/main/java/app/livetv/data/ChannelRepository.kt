package app.livetv.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where the list on screen came from. */
enum class ListSource { NONE, ASSET, CACHE, NETWORK }

data class RepoState(
    val list: ChannelList? = null,
    val source: ListSource = ListSource.NONE,
    val updating: Boolean = false,
    /** Last refresh failed: UI shows "Showing channels from 3 hours ago". */
    val refreshFailed: Boolean = false,
    /** When we last got a good answer from the server (epoch ms), 0 = never. */
    val fetchedAt: Long = 0,
)

/** Raw text + validator of the stored list. */
interface ListStore {
    fun readCached(): Pair<String, ListMeta>?
    fun writeCached(text: String, meta: ListMeta)
    fun readAsset(): String?
    fun clear()
}

data class ListMeta(val etag: String? = null, val lastModified: String? = null, val fetchedAt: Long = 0)

sealed interface FetchResult {
    data class Fresh(val text: String, val etag: String?, val lastModified: String?) : FetchResult
    data object NotModified : FetchResult
    data class Failed(val reason: String) : FetchResult
}

fun interface ListFetcher {
    suspend fun fetch(etag: String?, lastModified: String?): FetchResult
}

/**
 * Cache -> bundled asset -> background refresh (HANDOVER §2.2).
 * The list is shown immediately; refresh never blocks the UI and never replaces a good list with a bad one.
 */
class ChannelRepository(
    private val store: ListStore,
    private val fetcher: ListFetcher,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(RepoState())
    val state: StateFlow<RepoState> = _state.asStateFlow()
    private val mutex = Mutex()
    private var meta = ListMeta()

    /** Load the cached list, or the bundled snapshot. Safe to call repeatedly. */
    suspend fun load() = withContext(io) {
        if (_state.value.list != null) return@withContext
        val cached = runCatching { store.readCached() }.getOrNull()
        val fromCache = cached?.let { (text, m) -> runCatching { parseChannelList(text) }.getOrNull()?.takeIf { it.channels.isNotEmpty() }?.also { meta = m } }
        if (fromCache != null) {
            _state.update { it.copy(list = fromCache, source = ListSource.CACHE, fetchedAt = meta.fetchedAt) }
            return@withContext
        }
        val fromAsset = runCatching { store.readAsset()?.let(::parseChannelList) }.getOrNull()?.takeIf { it.channels.isNotEmpty() }
        if (fromAsset != null) _state.update { it.copy(list = fromAsset, source = ListSource.ASSET) }
    }

    /** Fetch from the server. Returns true when the list on screen is now current. */
    suspend fun refresh(): Boolean = mutex.withLock {
        withContext(io) {
            _state.update { it.copy(updating = true) }
            val result = runCatching { fetcher.fetch(meta.etag, meta.lastModified) }
                .getOrElse { FetchResult.Failed(it.message ?: "error") }
            when (result) {
                is FetchResult.Fresh -> {
                    val parsed = runCatching { parseChannelList(result.text) }.getOrNull()
                    if (parsed == null || parsed.channels.isEmpty()) {
                        _state.update { it.copy(updating = false, refreshFailed = true) }
                        false
                    } else {
                        meta = ListMeta(result.etag, result.lastModified, now())
                        runCatching { store.writeCached(result.text, meta) }
                        _state.update { RepoState(parsed, ListSource.NETWORK, false, false, meta.fetchedAt) }
                        true
                    }
                }
                FetchResult.NotModified -> {
                    meta = meta.copy(fetchedAt = now())
                    _state.value.list?.let { l ->
                        // re-store meta only; the text is unchanged
                        runCatching { store.readCached()?.first?.let { store.writeCached(it, meta) } }
                        _state.update { it.copy(list = l, updating = false, refreshFailed = false, fetchedAt = meta.fetchedAt) }
                    }
                    true
                }
                is FetchResult.Failed -> {
                    _state.update { it.copy(updating = false, refreshFailed = true) }
                    false
                }
            }
        }
    }

    suspend fun clearCache() = withContext(io) {
        store.clear()
        meta = ListMeta()
    }
}
