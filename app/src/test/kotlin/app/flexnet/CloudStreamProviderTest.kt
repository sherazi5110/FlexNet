package app.flexnet

import app.flexnet.api.MediaType
import app.flexnet.api.StreamType
import app.flexnet.ext.cloudstream.CloudStreamProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudStreamProviderTest {
    private val p = CloudStreamProvider(FakeSite())

    @Test fun home() = runBlocking {
        val home = p.home()
        assertEquals(listOf("Trending Now", "Top 10 Movies Today", "New releases"), home.map { it.title })
        // The extension's landscape flag reaches the row.
        assertEquals(listOf(false, false, true), home.map { it.horizontal })
        assertEquals(10, home[1].items.size)
        val bbb = home[0].items[0]
        assertEquals("https://fake.example/movie/bbb", bbb.id)
        assertEquals(2008, bbb.year)
        assertEquals("cs3:Fake Site", bbb.providerId)
        assertEquals(MediaType.SERIES, home[0].items[1].type)
    }

    @Test fun rowKinds() {
        assert(app.flexnet.ui.home.isTop10("Top 10 Movies in Netflix Today"))
        assert(app.flexnet.ui.home.isTop10("TOP TEN series"))
        assert(!app.flexnet.ui.home.isTop10("Top Rated"))
        val sections = runBlocking { p.home() }
        // Banner takes the trending row.
        assertEquals(listOf("Big Buck Bunny", "Open Shorts"), app.flexnet.ui.home.bannerItems(sections).map { it.title })
    }

    @Test fun search() = runBlocking {
        assertEquals(listOf("Open Shorts"), p.search("shorts").map { it.title })
    }

    @Test fun movie() = runBlocking {
        val item = p.search("bunny").single()
        val d = p.details(item)
        assertEquals("A giant rabbit takes revenge.", d.overview)
        assertEquals(listOf("Animation", "Comedy"), d.genres)
        assertTrue(!d.isSeries)
        val streams = p.streams(d, null)
        assertEquals(2, streams.size)
        // Best quality first.
        assertEquals(StreamType.HLS, streams[0].type)
        assertEquals("1080p", streams[0].quality)
        assertEquals("https://fake.example", streams[1].headers["referer"])
        assertEquals("English", streams[0].subtitles.single().language)
    }

    @Test fun series() = runBlocking {
        val d = p.details(p.search("shorts").single())
        assertEquals(listOf(1, 2), d.seasons.map { it.number })
        val ep = d.seasons[0].episodes[1]
        assertEquals("Tears of Steel", ep.title)
        assertEquals("Episode 1", d.seasons[1].episodes[0].title)
        val streams = p.streams(d, ep)
        assertEquals(listOf("https://fake.example/ep:1:2/master.m3u8", "https://fake.example/ep:1:2/720.mp4"), streams.map { it.url })
    }
}
