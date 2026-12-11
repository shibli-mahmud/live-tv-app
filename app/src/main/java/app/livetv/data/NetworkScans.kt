package app.livetv.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Per-network channel check (owner request, 0.4.0): when the device joins a network it hasn't checked in the last
 * 24 h, every stream server in the list is tried once in the background; results are kept per network, so moving
 * between home, office and mobile data switches instantly. New servers in a refreshed list are checked incrementally.
 */
class NetworkScans(
    private val context: Context,
    client: OkHttpClient,
    private val repo: ChannelRepository,
    private val scope: CoroutineScope,
) {
    data class State(
        val network: String? = null,
        /** Last complete check for this network (what the lineup uses). */
        val result: ScanResult? = null,
        val running: Boolean = false,
        val done: Int = 0,
        val total: Int = 0,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scanner = LinkScanner(client)
    private val http = client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
    private val dir = File(context.filesDir, "scans").apply { mkdirs() }
    private val lock = Mutex()
    private var job: Job? = null
    private var debounce: Job? = null

    /** Starts watching the network and the channel list. Call once. */
    fun start() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = changed()
            override fun onLost(network: Network) = changed()
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 24) cm.registerDefaultNetworkCallback(cb)
            else cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb)
        }
        scope.launch { repo.state.map { it.list }.distinctUntilChanged().collect { if (it != null) ensureFresh() } }
    }

    private fun changed() {
        debounce?.cancel()
        debounce = scope.launch { delay(3000); ensureFresh() }
    }

    /** Checks this network if needed ([force]: check everything again now). Returns the running check, if any. */
    suspend fun ensureFresh(force: Boolean = false): Job? = lock.withLock {
        val list = repo.state.value.list ?: return null
        val key = networkKey() ?: return null                     // offline
        val saved = if (_state.value.network == key && _state.value.result != null) _state.value.result else load(key)
        if (_state.value.network != key) { job?.cancel(); job = null }
        if (job?.isActive == true && !force) return job
        _state.value = _state.value.copy(network = key, result = saved, running = false)
        val probes = probesByHost(list)
        val stale = saved == null || !saved.complete || System.currentTimeMillis() - saved.checkedAt > DAY
        val todo = if (force || stale) probes else probes.filterKeys { saved?.hosts?.containsKey(it) != true }
        if (todo.isEmpty()) return null
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            val found = scanner.scan(todo) { done, total, _ -> _state.value = _state.value.copy(running = true, done = done, total = total) }
            val keep = if (force || stale) emptyMap() else saved?.hosts.orEmpty()
            val result = ScanResult(key, System.currentTimeMillis(), keep.filterKeys { it in probes } + found, complete = true)
            save(result)
            _state.value = _state.value.copy(result = result, running = false, done = 0, total = 0)
            Log.i("LiveTv", "network check $key: ${found.count { it.value }}/${found.size} servers answer, ${System.currentTimeMillis() - t0} ms")
            // The list may have been refreshed while this ran: check servers that appeared meanwhile.
            scope.launch { ensureFresh() }
        }
        job
    }

    // ------------------------------------------------------------ network identity

    /**
     * What decides which BDIX servers answer is the ISP, not the router (most homes share 192.168.0.1), so the key is
     * the first half of the public IP (from Cloudflare's 1.1.1.1 trace), with the connection type. Fallback when that
     * can't be fetched: the network's DNS servers and gateway.
     */
    private suspend fun networkKey(): String? = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 23) return@withContext cm.activeNetworkInfo?.takeIf { it.isConnected }?.let { "net:" + hash("${it.typeName}|${it.extraInfo}") }
        val net = cm.activeNetwork ?: return@withContext null
        val caps = cm.getNetworkCapabilities(net) ?: return@withContext null
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "eth"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
            else -> "net"
        }
        publicPrefix()?.let { return@withContext "$type:isp:$it" }
        val lp = cm.getLinkProperties(net) ?: return@withContext "$type:unknown"
        val local = lp.dnsServers.joinToString(",") { it.hostAddress.orEmpty() } + "|" +
            lp.routes.filter { it.isDefaultRoute }.joinToString(",") { it.gateway?.hostAddress.orEmpty() }
        "$type:local:" + hash(local)
    }

    private fun publicPrefix(): String? = runCatching {
        http.newCall(Request.Builder().url("https://1.1.1.1/cdn-cgi/trace").build()).execute().use { r ->
            val ip = r.body?.string()?.lineSequence()?.firstOrNull { it.startsWith("ip=") }?.substringAfter("ip=")?.trim()
            when {
                ip == null -> null
                ':' in ip -> ip.split(':').take(2).joinToString(":")          // IPv6 /32
                else -> ip.split('.').take(2).joinToString(".")              // IPv4 /16
            }
        }
    }.getOrNull()

    // ------------------------------------------------------------ storage (one small file per network, newest 10 kept)

    private fun file(key: String) = File(dir, hash(key) + ".json")

    private fun load(key: String): ScanResult? = runCatching {
        ChannelJson.decodeFromString(ScanResult.serializer(), file(key).readText()).takeIf { it.network == key }
    }.getOrNull()

    private fun save(r: ScanResult) {
        runCatching {
            val tmp = File(dir, "tmp.json")
            tmp.writeText(ChannelJson.encodeToString(ScanResult.serializer(), r))
            tmp.renameTo(file(r.network).also { it.delete() })
            dir.listFiles { f -> f.name != "tmp.json" }?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
        }
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    private companion object { const val DAY = 24 * 60 * 60 * 1000L }
}
