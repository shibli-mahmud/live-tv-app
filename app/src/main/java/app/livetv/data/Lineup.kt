package app.livetv.data

/**
 * The channel lineup the UI works with: numbered, grouped by category, in category order.
 *
 * Numbering: the fixed cable-style `number` from channels.json when every channel has one
 * (owner decision, see PROGRESS.md); otherwise 1..N in category order, then JSON order (HANDOVER §2.3).
 *
 * Order inside a category: the viewer's own arrangement first ([customOrder], channel ids), then the rest by number.
 * Numbers never change when channels are rearranged; lists, Home rows and Up/Down zapping follow the arrangement.
 */
class Lineup(val list: ChannelList, hiddenCategories: Set<String> = emptySet(), customOrder: List<String> = emptyList()) {

    data class Entry(val channel: Channel, val number: Int, val categoryIndex: Int, val indexInCategory: Int)

    /** Categories that have at least one channel, in the list's category order (unknown categories last). */
    val categories: List<String>

    /** All entries sorted by category order, then by number. */
    val entries: List<Entry>

    private val byId: Map<String, Entry>
    private val byNumber: Map<Int, Entry>
    private val byCategory: Map<String, List<Entry>>
    private val arranged: Set<String> = customOrder.toSet()

    init {
        val order = list.categories.withIndex().associate { it.value to it.index }
        val rank = customOrder.withIndex().associate { it.value to it.index }
        val visible = list.channels.filter { it.category !in hiddenCategories && it.streams.isNotEmpty() }
        val cats = visible.map { it.category }.distinct()
            .sortedBy { order[it] ?: Int.MAX_VALUE }
        val useFixed = list.channels.isNotEmpty() && list.channels.all { it.number != null }

        val grouped = cats.associateWith { cat -> visible.filter { it.category == cat } }
        val out = ArrayList<Entry>(visible.size)
        var n = 0
        cats.forEachIndexed { ci, cat ->
            val chans = grouped.getValue(cat).let { l -> if (useFixed) l.sortedBy { it.number } else l }
                .sortedBy { rank[it.id] ?: Int.MAX_VALUE }   // stable: unarranged channels keep number order
            chans.forEachIndexed { i, ch ->
                n++
                out += Entry(ch, if (useFixed) ch.number!! else n, ci, i)
            }
        }
        categories = cats
        entries = out
        byId = out.associateBy { it.channel.id }
        byNumber = out.associateBy { it.number }
        byCategory = out.groupBy { it.channel.category }
    }

    val size: Int get() = entries.size
    val maxNumber: Int get() = entries.maxOfOrNull { it.number } ?: 0

    operator fun get(id: String): Entry? = byId[id]
    fun byNumber(number: Int): Entry? = byNumber[number]
    fun inCategory(category: String): List<Entry> = byCategory[category].orEmpty()
    fun count(category: String): Int = byCategory[category]?.size ?: 0

    /** True when the viewer has rearranged this category. */
    fun isArranged(category: String): Boolean = inCategory(category).any { it.channel.id in arranged }

    /** "85–100": first and last number in a category. */
    fun numberRange(category: String): IntRange? =
        inCategory(category).takeIf { it.isNotEmpty() }?.let { l -> l.minOf { it.number }..l.maxOf { it.number } }

    /** Zap within the entry's category, wrapping from last to first (and first to last). */
    fun zap(from: Entry, delta: Int): Entry {
        val l = inCategory(from.channel.category)
        if (l.isEmpty()) return from
        val i = ((from.indexInCategory + delta) % l.size + l.size) % l.size
        return l[i]
    }

    /** Entries whose number starts with the typed digits (for the number-entry preview). */
    fun exact(digits: String): Entry? = digits.toIntOrNull()?.let { byNumber(it) }

    /** Search by name, category or number; case- and diacritic-insensitive. */
    fun search(query: String, limit: Int = 200): List<Entry> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return emptyList()
        val num = q.toIntOrNull()
        return entries.filter { e ->
            (num != null && e.number.toString().startsWith(q)) ||
                normalize(e.channel.name).contains(q) ||
                normalize(e.channel.category).contains(q)
        }.sortedWith(compareBy<Entry>({ !normalize(it.channel.name).startsWith(q) }, { it.number })).take(limit)
    }

    companion object {
        fun normalize(s: String): String =
            java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .lowercase()
    }
}
