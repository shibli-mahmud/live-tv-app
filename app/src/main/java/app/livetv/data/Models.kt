package app.livetv.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Shape of channels.json published by the my-bdix-playlist build. Unknown fields are ignored. */
@Serializable
data class ChannelList(
    val updated: String = "",
    val categories: List<String> = emptyList(),
    val channels: List<Channel> = emptyList(),
)

@Serializable
data class Channel(
    val id: String,
    val name: String,
    val category: String = "Others",
    val logo: String = "",
    val tvgId: String = "",
    val streams: List<Stream> = emptyList(),
    /** Fixed cable-style number from the build (may be absent in older lists). */
    val number: Int? = null,
    val hd: Boolean = false,
    val popularity: Int = 0,
)

@Serializable
data class Stream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val kodiprops: List<String> = emptyList(),
    /** "hls" | "dash" | "direct" */
    val type: String = "hls",
    val smooth: Boolean = false,
    val speedKbps: Int = 0,
    val bitrateKbps: Int = 0,
    val startMs: Int = 0,
    val source: String = "",
    val lowBandwidth: Boolean? = null,
    val adaptive: Boolean = false,
    val height: Int = 0,
    val maxHeight: Int = 0,
    val variants: List<Variant> = emptyList(),
    /** The server didn't answer the build network; it may work on another ISP (checked on each network by the app). */
    val unverified: Boolean = false,
    /** ISO time a build network last played this link. */
    val verified: String? = null,
)

@Serializable
data class Variant(val kbps: Int = 0, val height: Int = 0, val codecs: String = "")

val ChannelJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

fun parseChannelList(text: String): ChannelList = ChannelJson.decodeFromString(ChannelList.serializer(), text)

// ---------------------------------------------------------------- derived values (HANDOVER §2.3)

/** "Not smooth" indicator: the best link didn't download comfortably faster than it plays. */
val Channel.notSmooth: Boolean get() = streams.firstOrNull()?.smooth == false

/** Fits a slow connection: the build's flag when present, else smooth && 1..1500 kbps. */
val Stream.fitsSlowInternet: Boolean get() = lowBandwidth ?: (smooth && bitrateKbps in 1..1500)

/** HD badge in lists. */
val Channel.isHd: Boolean
    get() = hd || name.contains("HD") ||
        streams.any { it.bitrateKbps >= 1500 || it.maxHeight >= 720 || it.height >= 720 }

val Channel.isRadio: Boolean get() = category.equals("Radio", ignoreCase = true)

/** Best resolution any link of this channel can reach (0 = unknown). */
val Channel.bestHeight: Int get() = streams.maxOfOrNull { maxOf(it.maxHeight, it.height) } ?: 0

/** Monogram initials: first letter of the first two words after stripping non-alphanumerics, upper case. */
fun monogramInitials(name: String): String {
    val words = name.split(Regex("\\s+"))
        .map { w -> w.filter { it.isLetterOrDigit() } }
        .filter { it.isNotEmpty() }
    return words.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}

/** Java-style string hash (x = x*31 + char) as unsigned 32-bit, mod 8 -> gradient index. */
fun monogramColorIndex(name: String, count: Int = 8): Int {
    var x = 0
    for (ch in name) x = x * 31 + ch.code
    return ((x.toLong() and 0xFFFFFFFFL) % count).toInt()
}

/** ClearKey keys from #KODIPROP lines ("kid:key" hex pairs, comma separated). Empty when no ClearKey. */
fun Stream.clearKeys(): List<Pair<String, String>> {
    val type = kodiprops.firstNotNullOfOrNull { prop ->
        Regex("license_type=(.+)$").find(prop)?.groupValues?.get(1)?.trim()
    }
    val key = kodiprops.firstNotNullOfOrNull { prop ->
        Regex("license_key=(.+)$").find(prop)?.groupValues?.get(1)?.trim()
    } ?: return emptyList()
    if (type != null && !type.contains("clearkey", ignoreCase = true)) return emptyList()
    if (key.startsWith("http", ignoreCase = true)) return emptyList()
    return key.split(',').mapNotNull { pair ->
        val p = pair.trim().split(':')
        if (p.size == 2 && p[0].isHex() && p[1].isHex()) p[0].lowercase() to p[1].lowercase() else null
    }
}

private fun String.isHex() = isNotEmpty() && all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
