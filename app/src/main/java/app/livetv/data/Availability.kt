package app.livetv.data

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Which stream servers answer on one network (per-network channel check).
 * BDIX servers are reachable only inside some ISPs, so the app checks servers itself on every network it joins
 * and remembers the result per network. [hosts]: "host:port" -> answered.
 */
@Serializable
data class ScanResult(
    val network: String,
    val checkedAt: Long,
    val hosts: Map<String, Boolean> = emptyMap(),
    val complete: Boolean = false,
) {
    val reachableCount: Int get() = hosts.count { it.value }
}

/** "host:port" of a stream URL (default ports filled in), the unit the check works on. */
fun streamHost(url: String): String =
    url.toHttpUrlOrNull()?.let { "${it.host}:${it.port}" } ?: url.substringAfter("://").substringBefore('/')

/** Up to [perHost] links per server to check, tested links first (one answering link means the server is reachable). */
fun probesByHost(list: ChannelList, perHost: Int = 2): Map<String, List<Stream>> {
    val out = LinkedHashMap<String, MutableList<Stream>>()
    val all = list.channels.flatMap { it.streams }.sortedBy { it.unverified }
    for (s in all) {
        val l = out.getOrPut(streamHost(s.url)) { mutableListOf() }
        if (l.size < perHost && l.none { it.url == s.url }) l += s
    }
    return out
}

/** Reachability of one link on this network: true / false / null (not checked yet). */
fun ScanResult?.reaches(s: Stream): Boolean? = this?.hosts?.get(streamHost(s.url))

/**
 * The list as this network sees it.
 * - Links on servers that answered here come first, unchecked ones next, servers that didn't answer last.
 * - A channel is hidden when none of its links can play here: every server checked and silent, or (before any check)
 *   only unverified links. [showAll] keeps every channel (links still reordered).
 */
fun ChannelList.forNetwork(scan: ScanResult?, showAll: Boolean): ChannelList {
    if (scan == null && showAll) return this
    val chans = channels.mapNotNull { ch ->
        val ranked = ch.streams.sortedBy { s ->
            when (scan.reaches(s)) { true -> 0; null -> if (s.unverified) 2 else 1; false -> 3 }
        }
        val playable = ranked.any { s ->
            when (scan.reaches(s)) { true -> true; false -> false; null -> !s.unverified }
        }
        if (!playable && !showAll) null else if (ranked == ch.streams) ch else ch.copy(streams = ranked)
    }
    return copy(channels = chans)
}
