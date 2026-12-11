package app.livetv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class QualityMode { AUTO, DATA_SAVER, BEST }

data class Prefs(
    val favorites: List<String> = emptyList(),
    /** Most recent first, max 8. */
    val recent: List<String> = emptyList(),
    val lastChannel: String? = null,
    val autoplayLast: Boolean = false,
    val hiddenCategories: Set<String> = emptySet(),
    val defaultCategory: String? = null,
    val quality: QualityMode = QualityMode.AUTO,
    val livePreview: Boolean = true,
    val onboardingSeen: Boolean = false,
    /** Channel ids the viewer arranged, in order (per category, see Lineup). */
    val customOrder: List<String> = emptyList(),
    /** Show channels whose links don't answer on this network (per-network check). */
    val showUnavailable: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "prefs")

/** Favorites, recent, last channel (by channel id) and settings in DataStore (HANDOVER §2.3, §4.4-5). */
class UserPrefs(private val context: Context, private val isTv: Boolean) {
    private object K {
        val favorites = stringPreferencesKey("favorites")
        val recent = stringPreferencesKey("recent")
        val last = stringPreferencesKey("last_channel")
        val autoplay = booleanPreferencesKey("autoplay_last")
        val hidden = stringPreferencesKey("hidden_categories")
        val defaultCat = stringPreferencesKey("default_category")
        val quality = stringPreferencesKey("quality")
        val preview = booleanPreferencesKey("live_preview")
        val onboarding = booleanPreferencesKey("onboarding_seen")
        val order = stringPreferencesKey("custom_order")
        val showUnavailable = booleanPreferencesKey("show_unavailable")
    }

    val prefs: Flow<Prefs> = context.dataStore.data.map { p ->
        Prefs(
            favorites = p[K.favorites].splitIds(),
            recent = p[K.recent].splitIds(),
            lastChannel = p[K.last],
            // Owner request: open where you left off, like cable TV. Default ON for TV.
            autoplayLast = p[K.autoplay] ?: isTv,
            hiddenCategories = p[K.hidden].splitIds().toSet(),
            defaultCategory = p[K.defaultCat],
            quality = p[K.quality]?.let { runCatching { QualityMode.valueOf(it) }.getOrNull() } ?: QualityMode.AUTO,
            livePreview = p[K.preview] ?: true,
            onboardingSeen = p[K.onboarding] ?: false,
            customOrder = p[K.order].splitIds(),
            showUnavailable = p[K.showUnavailable] ?: false,
        )
    }

    suspend fun toggleFavorite(id: String): Boolean {
        var added = false
        context.dataStore.edit { p ->
            val l = p[K.favorites].splitIds().toMutableList()
            if (l.remove(id)) added = false else { l.add(id); added = true }
            p[K.favorites] = l.joinIds()
        }
        return added
    }

    suspend fun setFavorites(ids: List<String>) = context.dataStore.edit { it[K.favorites] = ids.joinIds() }

    /** Called on every tune: remember last channel and push to recent (max 8). */
    suspend fun watched(id: String) = context.dataStore.edit { p ->
        p[K.last] = id
        p[K.recent] = (listOf(id) + p[K.recent].splitIds().filter { it != id }).take(8).joinIds()
    }

    suspend fun setAutoplay(v: Boolean) = context.dataStore.edit { it[K.autoplay] = v }
    suspend fun setHidden(cats: Set<String>) = context.dataStore.edit { it[K.hidden] = cats.toList().joinIds() }
    suspend fun setDefaultCategory(c: String?) = context.dataStore.edit { if (c == null) it.remove(K.defaultCat) else it[K.defaultCat] = c }
    suspend fun setQuality(q: QualityMode) = context.dataStore.edit { it[K.quality] = q.name }
    suspend fun setLivePreview(v: Boolean) = context.dataStore.edit { it[K.preview] = v }
    suspend fun setCustomOrder(ids: List<String>) = context.dataStore.edit { if (ids.isEmpty()) it.remove(K.order) else it[K.order] = ids.joinIds() }
    suspend fun setShowUnavailable(v: Boolean) = context.dataStore.edit { it[K.showUnavailable] = v }
    suspend fun setOnboardingSeen() = context.dataStore.edit { it[K.onboarding] = true }

    private fun String?.splitIds() = this?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    private fun List<String>.joinIds() = joinToString("\n")
}

/** "2 h ago", "just now", "3 days ago". */
fun relativeTime(thenMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (thenMs <= 0) return "a while ago"
    val m = (nowMs - thenMs) / 60_000
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        m < 60 * 24 -> "${m / 60} h ago"
        else -> "${m / (60 * 24)} days ago"
    }
}

/** "3 hours ago" style used in the "Showing channels from …" message. */
fun relativeTimeLong(thenMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (thenMs <= 0) return "a while ago"
    val m = (nowMs - thenMs) / 60_000
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m minute${if (m == 1L) "" else "s"} ago"
        m < 60 * 24 -> (m / 60).let { "$it hour${if (it == 1L) "" else "s"} ago" }
        else -> (m / (60 * 24)).let { "$it day${if (it == 1L) "" else "s"} ago" }
    }
}

/** ISO-8601 "2026-12-10T18:11:03.247Z" -> epoch ms (0 if unparsable). Works on API 21. */
fun parseIsoMillis(iso: String): Long = runCatching {
    val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
    f.timeZone = java.util.TimeZone.getTimeZone("UTC")
    f.parse(iso.take(19))?.time ?: 0L
}.getOrDefault(0L)
