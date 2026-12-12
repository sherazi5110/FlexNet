package app.flexnet.api

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType { MOVIE, SERIES, ANIME }

/** A title as it appears on a home row or in search results. [id] must be unique within its provider. */
@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType = MediaType.MOVIE,
    val poster: String? = null,
    val backdrop: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    /** Short label shown on the card, e.g. "New Season" or "Recently added". */
    val badge: String? = null,
    /** Filled in by the app: the id of the provider that returned the item. */
    val providerId: String = "",
    /** HTTP headers the extension says the poster image needs (e.g. a Referer). */
    val posterHeaders: Map<String, String> = emptyMap(),
)

/** A home row. [horizontal] is true when the extension says its images are landscape. */
@Serializable
data class HomeSection(val title: String, val items: List<MediaItem>, val horizontal: Boolean = false)

@Serializable
data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val overview: String? = null,
    val thumbnail: String? = null,
    val runtimeMinutes: Int? = null,
)

@Serializable
data class Season(val number: Int, val title: String? = null, val episodes: List<Episode>)

@Serializable
data class MediaDetails(
    val item: MediaItem,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    val ageRating: String? = null,
    val languages: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    /** Empty for a movie. */
    val seasons: List<Season> = emptyList(),
    /** Ids used to look up skip segments on TheIntroDB (tmdb/imdb) and AniSkip (mal). */
    val tmdbId: Int? = null,
    val imdbId: String? = null,
    val malId: Int? = null,
    /** IMDb user rating out of 10, from the IMDb metadata lookup. */
    val imdbRating: Double? = null,
) {
    val isSeries: Boolean get() = seasons.isNotEmpty()

    fun allEpisodes(): List<Episode> =
        seasons.sortedBy { it.number }.flatMap { s -> s.episodes.sortedBy { it.number } }
}

@Serializable
enum class StreamType { AUTO, HLS, DASH, PROGRESSIVE }

@Serializable
data class SubtitleTrack(
    val url: String,
    val language: String? = null,
    val label: String? = null,
    /** e.g. "text/vtt" or "application/x-subrip"; guessed from the URL when null. */
    val mimeType: String? = null,
)

@Serializable
data class StreamSource(
    val url: String,
    val name: String = "Default",
    val type: StreamType = StreamType.AUTO,
    val quality: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
)

@Serializable
enum class SegmentType { INTRO, RECAP, CREDITS, PREVIEW }

@Serializable
data class SkipSegment(val type: SegmentType, val startMs: Long, val endMs: Long)
