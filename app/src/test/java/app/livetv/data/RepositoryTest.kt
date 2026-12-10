package app.livetv.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryTest {
    private val small = """{"updated":"2026-12-10T00:00:00Z","categories":["A"],"channels":[{"id":"a","name":"A1","category":"A","number":1,"streams":[{"url":"http://x"}]}]}"""
    private val bigger = small.replace("\"A1\"", "\"A2\"")

    private class FakeStore(var cached: Pair<String, ListMeta>? = null, val asset: String? = null) : ListStore {
        var writes = 0
        override fun readCached() = cached
        override fun writeCached(text: String, meta: ListMeta) { cached = text to meta; writes++ }
        override fun readAsset() = asset
        override fun clear() { cached = null }
    }

    @Test fun assetThenSuccessfulRefresh() = runTest {
        val store = FakeStore(asset = small)
        val repo = ChannelRepository(store, { _, _ -> FetchResult.Fresh(bigger, "e1", null) }, StandardTestDispatcher(testScheduler), { 1000L })
        repo.load()
        assertEquals(ListSource.ASSET, repo.state.value.source)
        assertTrue(repo.refresh())
        assertEquals("A2", repo.state.value.list!!.channels[0].name)
        assertEquals(ListSource.NETWORK, repo.state.value.source)
        assertEquals("e1", store.cached!!.second.etag)
        assertFalse(repo.state.value.updating)
    }

    @Test fun failedRefreshKeepsCache() = runTest {
        val store = FakeStore(cached = small to ListMeta("e0", null, 5L))
        val repo = ChannelRepository(store, { _, _ -> FetchResult.Failed("offline") }, StandardTestDispatcher(testScheduler))
        repo.load()
        assertFalse(repo.refresh())
        val s = repo.state.value
        assertEquals("A1", s.list!!.channels[0].name)
        assertEquals(ListSource.CACHE, s.source)
        assertTrue(s.refreshFailed)
        assertEquals(5L, s.fetchedAt)
    }

    @Test fun badBodyIsRejected() = runTest {
        val store = FakeStore(cached = small to ListMeta())
        val repo = ChannelRepository(store, { _, _ -> FetchResult.Fresh("{\"channels\":[]}", null, null) }, StandardTestDispatcher(testScheduler))
        repo.load()
        assertFalse(repo.refresh())
        assertEquals("A1", repo.state.value.list!!.channels[0].name)
        assertEquals(0, store.writes)
    }

    @Test fun notModifiedSendsEtag() = runTest {
        var sent: String? = null
        val store = FakeStore(cached = small to ListMeta("e9", null, 1L))
        val repo = ChannelRepository(store, { e, _ -> sent = e; FetchResult.NotModified }, StandardTestDispatcher(testScheduler), { 99L })
        repo.load()
        assertTrue(repo.refresh())
        assertEquals("e9", sent)
        assertEquals(99L, repo.state.value.fetchedAt)
    }

    @Test fun relativeTimes() {
        assertEquals("2 h ago", relativeTime(0L + 1, 2 * 3600_000L + 1))
        assertEquals("3 hours ago", relativeTimeLong(1L, 3 * 3600_000L + 1))
        assertEquals(1796688000000L, parseIsoMillis("2026-12-08T00:00:00.000Z"))
    }
}
