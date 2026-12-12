package app.moviebox.ext

import app.moviebox.api.Episode
import app.moviebox.api.HomeSection
import app.moviebox.api.MediaDetails
import app.moviebox.api.MediaItem
import app.moviebox.api.MediaProvider
import app.moviebox.api.MediaType
import app.moviebox.api.Season
import app.moviebox.api.SkipSegment
import app.moviebox.api.StreamSource
import kotlinx.serialization.Serializable

/**
 * A no-code extension: one JSON file listing titles and their stream URLs.
 * The format is documented in the README ("JSON catalog extensions").
 */
@Serializable
data class Catalog(
    val id: String,
    val name: String,
    val sections: List<CatalogSection> = emptyList(),
    val items: List<CatalogItem> = emptyList(),
)

@Serializable
data class CatalogSection(val title: String, val items: List<String>)

@Serializable
data class CatalogItem(
    val id: String,
    val title: String,
    val type: MediaType = MediaType.MOVIE,
    val poster: String? = null,
    val backdrop: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val badge: String? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    val ageRating: String? = null,
    val languages: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val tmdbId: Int? = null,
    val imdbId: String? = null,
    val malId: Int? = null,
    val streams: List<StreamSource> = emptyList(),
    val skip: List<SkipSegment> = emptyList(),
    val seasons: List<CatalogSeason> = emptyList(),
)

@Serializable
data class CatalogSeason(val number: Int, val title: String? = null, val episodes: List<CatalogEpisode>)

@Serializable
data class CatalogEpisode(
    val id: String,
    val number: Int,
    val title: String,
    val overview: String? = null,
    val thumbnail: String? = null,
    val runtimeMinutes: Int? = null,
    val streams: List<StreamSource> = emptyList(),
    val skip: List<SkipSegment> = emptyList(),
)

class JsonCatalogProvider(private val catalog: Catalog, idOverride: String? = null) : MediaProvider {
    override val id: String = idOverride ?: catalog.id
    override val name: String = catalog.name

    private val byId = catalog.items.associateBy { it.id }

    private fun CatalogItem.toItem() = MediaItem(
        id = id, title = title, type = type, poster = poster, backdrop = backdrop,
        year = year, rating = rating, badge = badge, providerId = this@JsonCatalogProvider.id,
    )

    override suspend fun home(): List<HomeSection> {
        if (catalog.sections.isEmpty()) return listOf(HomeSection("All titles", catalog.items.map { it.toItem() }))
        return catalog.sections.map { s -> HomeSection(s.title, s.items.mapNotNull { byId[it]?.toItem() }) }
    }

    override suspend fun search(query: String): List<MediaItem> {
        val q = query.trim()
        return catalog.items.filter {
            it.title.contains(q, true) || it.genres.any { g -> g.contains(q, true) } || it.cast.any { c -> c.contains(q, true) }
        }.map { it.toItem() }
    }

    override suspend fun details(item: MediaItem): MediaDetails {
        val c = byId[item.id] ?: error("Unknown title ${item.id}")
        return MediaDetails(
            item = c.toItem(),
            overview = c.overview,
            genres = c.genres,
            runtimeMinutes = c.runtimeMinutes,
            ageRating = c.ageRating,
            languages = c.languages,
            cast = c.cast,
            seasons = c.seasons.map { s ->
                Season(s.number, s.title, s.episodes.map { e ->
                    Episode(e.id, s.number, e.number, e.title, e.overview, e.thumbnail, e.runtimeMinutes)
                })
            },
            tmdbId = c.tmdbId, imdbId = c.imdbId, malId = c.malId,
        )
    }

    private fun episodeOf(details: MediaDetails, episode: Episode?): CatalogEpisode? {
        if (episode == null) return null
        return byId[details.item.id]?.seasons?.firstOrNull { it.number == episode.season }
            ?.episodes?.firstOrNull { it.id == episode.id }
    }

    override suspend fun streams(details: MediaDetails, episode: Episode?): List<StreamSource> =
        episodeOf(details, episode)?.streams ?: byId[details.item.id]?.streams.orEmpty()

    override suspend fun skipSegments(details: MediaDetails, episode: Episode?): List<SkipSegment> =
        episodeOf(details, episode)?.skip ?: byId[details.item.id]?.skip.orEmpty()
}
