package app.flexnet.api

/**
 * A source of titles and streams, as the UI sees it.
 *
 * Every installed CloudStream extension registers one or more `MainAPI`s, and each is
 * wrapped in a [MediaProvider] by `app.flexnet.ext.cloudstream.CloudStreamProvider`.
 */
interface MediaProvider {
    /** Stable, unique id. */
    val id: String
    val name: String

    suspend fun home(): List<HomeSection>

    suspend fun search(query: String): List<MediaItem>

    suspend fun details(item: MediaItem): MediaDetails

    /** Streams for a movie ([episode] null) or for one episode of a series. */
    suspend fun streams(details: MediaDetails, episode: Episode?): List<StreamSource>

    /**
     * Intro / recap / credits timestamps the provider already knows.
     * The app also asks TheIntroDB and AniSkip.
     */
    suspend fun skipSegments(details: MediaDetails, episode: Episode?): List<SkipSegment> = emptyList()
}
