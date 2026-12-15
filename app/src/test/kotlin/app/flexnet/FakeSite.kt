package app.flexnet

import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink

/** A CloudStream source written like a real extension, for tests. */
class FakeSite : MainAPI() {
    override var name = "Fake Site"
    override var mainUrl = "https://fake.example"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val mainPage = mainPageOf(
        "trending" to "Trending Now",
        "top10" to "Top 10 Movies Today",
        "new" to "New releases",
    )

    private val blender = "https://download.blender.org/demo/movies"

    private fun titles(): List<SearchResponse> = listOf(
        newMovieSearchResponse("Big Buck Bunny", "$mainUrl/movie/bbb", TvType.Movie) {
            posterUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg"
            year = 2008
        },
        newTvSeriesSearchResponse("Open Shorts", "$mainUrl/series/shorts", TvType.TvSeries) { year = 2010 },
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse = when (request.data) {
        "top10" -> newHomePageResponse(request.name, (1..10).map { i -> titles()[i % 2] }.mapIndexed { i, t ->
            newMovieSearchResponse("${t.name} $i", "${t.url}?rank=$i", TvType.Movie) { posterUrl = t.posterUrl }
        })
        // A row the extension marks as landscape.
        "new" -> newHomePageResponse(HomePageList(request.name, titles(), isHorizontalImages = true), hasNext = false)
        else -> newHomePageResponse(request.name, titles())
    }

    override suspend fun search(query: String): List<SearchResponse> =
        titles().filter { it.name.contains(query, ignoreCase = true) }

    override suspend fun load(url: String): LoadResponse = when {
        url.endsWith("/bbb") -> newMovieLoadResponse("Big Buck Bunny", url, TvType.Movie, "$blender/BBB/bbb.mp4") {
            plot = "A giant rabbit takes revenge."
            year = 2008
            duration = 10
            tags = listOf("Animation", "Comedy")
        }
        else -> newTvSeriesLoadResponse("Open Shorts", url, TvType.TvSeries, listOf(
            newEpisode("ep:1:1") { name = "Sintel"; season = 1; episode = 1 },
            newEpisode("ep:1:2") { name = "Tears of Steel"; season = 1; episode = 2 },
            newEpisode("ep:2:1") { season = 2; episode = 1 },
        )) { plot = "Blender open movies." }
    }

    override suspend fun loadLinks(
        data: String, isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit,
    ): Boolean {
        callback(newExtractorLink(name, "$name 720p", "$data/720.mp4", ExtractorLinkType.VIDEO) {
            quality = Qualities.P720.value
            referer = mainUrl
        })
        callback(newExtractorLink(name, "$name HLS", "$data/master.m3u8", ExtractorLinkType.M3U8) {
            quality = Qualities.P1080.value
        })
        subtitleCallback(newSubtitleFile("English", "$data/en.vtt"))
        return true
    }
}
