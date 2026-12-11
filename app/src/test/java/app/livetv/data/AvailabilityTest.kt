package app.livetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AvailabilityTest {
    private fun st(url: String, unverified: Boolean = false) = Stream(url = url, unverified = unverified)
    private val bdix = st("http://10.16.100.5:8080/somoy/index.m3u8", unverified = true)
    private val cdn = st("https://cdn.example.com/somoy.m3u8")
    private val list = ChannelList(
        channels = listOf(
            Channel("somoy", "Somoy", streams = listOf(cdn, bdix)),
            Channel("ftp", "FTP only", streams = listOf(st("http://172.16.50.2/live/ch1.m3u8", unverified = true))),
            Channel("ntv", "NTV", streams = listOf(st("https://tv.example.org:8443/ntv.m3u8"))),
        ),
    )

    @Test fun hostKeys() {
        assertEquals("cdn.example.com:443", streamHost(cdn.url))
        assertEquals("10.16.100.5:8080", streamHost(bdix.url))
        assertEquals("tv.example.org:8443", streamHost("https://tv.example.org:8443/ntv.m3u8"))
    }

    @Test fun beforeAnyCheckOnlyTestedChannelsShow() {
        val got = list.forNetwork(null, showAll = false).channels.map { it.id }
        assertEquals(listOf("somoy", "ntv"), got)
        assertSame(list, list.forNetwork(null, showAll = true))
    }

    @Test fun checkedNetworkHidesSilentChannelsAndReordersLinks() {
        val scan = ScanResult("wifi:isp:103.4", 1, mapOf(
            "cdn.example.com:443" to false, "10.16.100.5:8080" to true, "172.16.50.2:80" to true, "tv.example.org:8443" to false,
        ), complete = true)
        val l = list.forNetwork(scan, showAll = false)
        assertEquals(listOf("somoy", "ftp"), l.channels.map { it.id })           // NTV's only server is silent here
        assertEquals(bdix.url, l.channels[0].streams[0].url)                     // the BDIX link that answers comes first
        val all = list.forNetwork(scan, showAll = true)
        assertEquals(3, all.channels.size)
    }

    @Test fun probesPreferTestedLinksPerServer() {
        val l = ChannelList(channels = listOf(Channel("a", "A", streams = listOf(
            st("http://h:1/a", unverified = true), st("http://h:1/b"), st("http://h:1/c"), st("http://h:1/d"),
        ))))
        val p = probesByHost(l)
        assertEquals(listOf("http://h:1/b", "http://h:1/c"), p["h:1"]!!.map { it.url })
        assertNull(ScanResult("x", 0).reaches(st("http://h:1/a")))
    }
}
