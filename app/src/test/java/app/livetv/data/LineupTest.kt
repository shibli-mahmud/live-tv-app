package app.livetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LineupTest {

    private val list by lazy { parseChannelList(File("src/main/assets/channels.json").readText()) }
    private val lineup by lazy { Lineup(list) }

    @Test fun parsesEveryChannel() {
        assertEquals(1980, list.channels.size)
        assertEquals(1980, lineup.size)
        assertTrue(list.channels.all { it.streams.isNotEmpty() })
    }

    @Test fun usesFixedCableNumbers() {
        val news = lineup.inCategory("Bangla News")
        assertEquals("Somoy TV", news.first().channel.name)
        assertEquals(301, news.first().number)
        assertEquals(301..313, lineup.numberRange("Bangla News"))
        assertEquals("NTV", lineup.byNumber(101)?.channel?.name)
        assertEquals(lineup.entries.size, lineup.entries.map { it.number }.toSet().size)
    }

    @Test fun fallsBackToSequentialNumbers() {
        val stripped = list.copy(channels = list.channels.map { it.copy(number = null) })
        val l = Lineup(stripped)
        assertEquals((1..l.size).toList(), l.entries.map { it.number })
        // categories keep the list's order
        assertEquals(list.categories.filter { c -> l.count(c) > 0 }, l.categories)
    }

    @Test fun zapWrapsWithinCategory() {
        val news = lineup.inCategory("Bangla News")
        assertEquals(news[1], lineup.zap(news[0], +1))
        assertEquals(news.last(), lineup.zap(news[0], -1))
        assertEquals(news[0], lineup.zap(news.last(), +1))
    }

    @Test fun customOrderComesFirstAndKeepsNumbers() {
        val plain = Lineup(list)
        val cat = plain.categories.first()
        val ids = plain.inCategory(cat).map { it.channel.id }
        val last = ids.last()
        val l = Lineup(list, customOrder = listOf(last, ids[0]))
        val got = l.inCategory(cat).map { it.channel.id }
        assertEquals(listOf(last, ids[0]) + ids.drop(1).dropLast(1), got)
        assertEquals(plain[last]!!.number, l[last]!!.number)          // numbers never change
        assertEquals(last, l.zap(l[ids.last { it != last }]!!, 1).channel.id) // zapping follows the arrangement (wraps to top)
        assertTrue(l.isArranged(cat)); assertFalse(plain.isArranged(cat))
    }

    @Test fun monogram() {
        assertEquals("JT", monogramInitials("Jamuna TV"))
        assertEquals("CI", monogramInitials("Channel i (HD)"))
        assertEquals("N", monogramInitials("NTV"))
        assertEquals("?", monogramInitials("—"))
        // Java hash of "Jamuna TV" as unsigned 32-bit, mod 8
        val expected = ("Jamuna TV".hashCode().toLong() and 0xFFFFFFFFL) % 8
        assertEquals(expected.toInt(), monogramColorIndex("Jamuna TV"))
    }

    @Test fun clearKeyParsing() {
        val s = Stream(
            url = "https://x/manifest.mpd", type = "dash",
            kodiprops = listOf(
                "#KODIPROP:inputstream.adaptive.license_type=org.w3.clearkey",
                "#KODIPROP:inputstream.adaptive.license_key=F6564EC2aee819046328a0e153be574d:ff46a8a1031eb27ef22576a077c98ab7",
            ),
        )
        assertEquals(listOf("f6564ec2aee819046328a0e153be574d" to "ff46a8a1031eb27ef22576a077c98ab7"), s.clearKeys())
        assertTrue(Stream(url = "x").clearKeys().isEmpty())
    }

    @Test fun searchAndNumbers() {
        assertEquals("Somoy TV", lineup.search("somoy").first().channel.name)
        assertEquals(301, lineup.search("301").first().number)
        assertNull(lineup.byNumber(9999))
    }
}
