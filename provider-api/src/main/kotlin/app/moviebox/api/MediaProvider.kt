package app.moviebox.api

/** Services the app gives to every provider. */
interface ProviderHost {
    val userAgent: String

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    suspend fun post(
        url: String,
        body: String,
        contentType: String = "application/json",
        headers: Map<String, String> = emptyMap(),
    ): String
}

/**
 * An extension: a source of titles and streams.
 *
 * Plugins implement this interface, list the implementing class in
 * `META-INF/services/app.moviebox.api.MediaProvider` and ship as a dexed jar.
 * The class needs a public no-argument constructor.
 */
interface MediaProvider {
    /** Stable, unique id, e.g. "my-jellyfin". */
    val id: String
    val name: String

    /** Called once after loading, before any other call. */
    fun attach(host: ProviderHost) {}

    suspend fun home(): List<HomeSection>

    suspend fun search(query: String): List<MediaItem>

    suspend fun details(item: MediaItem): MediaDetails

    /** Streams for a movie ([episode] null) or for one episode of a series. */
    suspend fun streams(details: MediaDetails, episode: Episode?): List<StreamSource>

    /**
     * Intro / recap / credits timestamps the provider already knows (for example from a
     * Jellyfin server with the Intro Skipper plugin). The app also asks TheIntroDB and AniSkip.
     */
    suspend fun skipSegments(details: MediaDetails, episode: Episode?): List<SkipSegment> = emptyList()
}
