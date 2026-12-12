package app.moviebox.sample

import app.moviebox.api.Episode
import app.moviebox.api.HomeSection
import app.moviebox.api.MediaDetails
import app.moviebox.api.MediaItem
import app.moviebox.api.MediaProvider
import app.moviebox.api.MediaType
import app.moviebox.api.ProviderHost
import app.moviebox.api.StreamSource
import app.moviebox.api.StreamType

/**
 * Minimal plugin. Copy this module to start your own extension:
 * 1. implement MediaProvider,
 * 2. list the class in META-INF/services/app.moviebox.api.MediaProvider,
 * 3. run ./gradlew :sample-plugin:dexJar and install build/plugin/sample-plugin.jar
 *    from Extensions > Plugin file (or host it and use Plugin URL).
 *
 * Use host.get()/post() for network calls (it runs on a background thread).
 */
class SamplePlugin : MediaProvider {
    override val id = "sample-plugin"
    override val name = "Sample Plugin"

    private lateinit var host: ProviderHost

    override fun attach(host: ProviderHost) {
        this.host = host
    }

    private val items = listOf(
        MediaItem(
            id = "bbb", title = "Big Buck Bunny (plugin)", type = MediaType.MOVIE, year = 2008, rating = 6.5,
            poster = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c5/Big_buck_bunny_poster_big.jpg/800px-Big_buck_bunny_poster_big.jpg",
        ),
    )

    override suspend fun home() = listOf(HomeSection("From the sample plugin", items))

    override suspend fun search(query: String) = items.filter { it.title.contains(query, ignoreCase = true) }

    override suspend fun details(item: MediaItem) = MediaDetails(
        item = item,
        overview = "Served by a plugin loaded at runtime.",
        genres = listOf("Animation"),
        runtimeMinutes = 10,
        tmdbId = 10378,
    )

    override suspend fun streams(details: MediaDetails, episode: Episode?) = listOf(
        StreamSource("https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", "HLS", StreamType.HLS),
    )
}
