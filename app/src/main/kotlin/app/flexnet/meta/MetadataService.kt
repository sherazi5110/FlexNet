package app.flexnet.meta

import app.flexnet.api.Episode
import app.flexnet.api.MediaDetails
import app.flexnet.api.MediaItem
import app.flexnet.api.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Adds IMDb metadata to titles from extensions.
 *
 * - IMDb: Cinemeta (v3-cinemeta.strem.io) serves IMDb data as JSON without a key. It gives the
 *   IMDb id, IMDb rating, the TMDB id, plot, genres, cast, runtime and per-episode titles,
 *   plots and stills.
 * - Anime: Jikan (api.jikan.moe) finds the MyAnimeList id, which AniSkip needs.
 *
 * The ids are what make Skip Intro work: TheIntroDB is looked up by TMDB/IMDb id, AniSkip by MAL id.
 * Only fields the extension left empty are filled in; nothing it provided is replaced.
 */
class MetadataService(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val cache = ConcurrentHashMap<String, MediaDetails>()

    suspend fun enrich(d: MediaDetails): MediaDetails {
        val key = "${d.item.providerId}::${d.item.id}"
        cache[key]?.let { return it }
        val result = withTimeoutOrNull(TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                var out = runCatching { withImdb(d) }.getOrDefault(d)
                if (out.item.type == MediaType.ANIME && out.malId == null) {
                    out = runCatching { withMal(out) }.getOrDefault(out)
                }
                out
            }
        } ?: return d
        cache[key] = result
        return result
    }

    /** Wide background art and the title logo for the Home banner. */
    data class Artwork(val backdrop: String?, val logo: String?)

    private val artCache = ConcurrentHashMap<String, Artwork>()

    /** Looks [item] up on Cinemeta for a backdrop and title logo; null when the lookup fails or times out. */
    suspend fun artwork(item: MediaItem): Artwork? {
        val key = "${item.type}::${normalize(item.title)}::${item.year}"
        artCache[key]?.let { return it }
        val art = withTimeoutOrNull(TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val type = if (item.type == MediaType.MOVIE) "movie" else "series"
                    val other = if (type == "movie") "series" else "movie"
                    val meta = findImdbId(item.title, item.year, type)?.let { fetchMeta(type, it) }
                        ?: findImdbId(item.title, item.year, other)?.let { fetchMeta(other, it) }
                    Artwork(meta?.background, meta?.logo)
                }.getOrNull()
            }
        } ?: return null
        artCache[key] = art
        return art
    }

    // ------------------------------------------------------------------ IMDb (Cinemeta)

    private fun withImdb(d: MediaDetails): MediaDetails {
        val series = d.isSeries || d.item.type != MediaType.MOVIE
        val type = if (series) "series" else "movie"
        val other = if (series) "movie" else "series"
        val imdbId = d.imdbId?.takeIf { it.startsWith("tt") } ?: findImdbId(d.item.title, d.item.year, type)
            ?: (if (d.isSeries) null else findImdbId(d.item.title, d.item.year, other))
            ?: return d
        val meta = fetchMeta(type, imdbId) ?: fetchMeta(other, imdbId) ?: return d

        val rating = meta.imdbRating?.toDoubleOrNull()
        val seasons = if (d.item.type == MediaType.ANIME) d.seasons else d.seasons.map { s ->
            s.copy(episodes = s.episodes.map { e -> enrichEpisode(e, meta.videos) })
        }
        return d.copy(
            item = d.item.copy(
                poster = d.item.poster ?: meta.poster,
                backdrop = d.item.backdrop ?: meta.background,
                year = d.item.year ?: meta.year?.take(4)?.toIntOrNull(),
                rating = d.item.rating?.takeIf { it > 0 } ?: rating,
            ),
            overview = d.overview?.takeIf { it.isNotBlank() } ?: meta.description,
            genres = d.genres.ifEmpty { meta.genres.orEmpty() },
            cast = d.cast.ifEmpty { meta.cast.orEmpty() },
            runtimeMinutes = d.runtimeMinutes ?: meta.runtime?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() },
            seasons = seasons,
            imdbId = imdbId,
            tmdbId = d.tmdbId ?: meta.moviedbId,
            imdbRating = rating,
        )
    }

    private fun enrichEpisode(e: Episode, videos: List<CinemetaVideo>?): Episode {
        val v = videos?.firstOrNull { it.season == e.season && (it.episode ?: it.number) == e.number } ?: return e
        val generic = e.title.isBlank() || e.title.matches(Regex("(?i)(episode|ep\\.?|e)\\s*\\d+"))
        return e.copy(
            title = if (generic) v.name?.takeIf { it.isNotBlank() } ?: e.title else e.title,
            overview = e.overview?.takeIf { it.isNotBlank() } ?: v.overview ?: v.description,
            thumbnail = e.thumbnail ?: v.thumbnail,
        )
    }

    private fun findImdbId(title: String, year: Int?, type: String): String? {
        val query = cleanTitle(title).ifBlank { return null }
        val url = "$CINEMETA/catalog/$type/top/search=${encode(query)}.json"
        val metas = get(url)?.let { json.decodeFromString<CinemetaCatalog>(it).metas }.orEmpty()
        val wanted = normalize(query)
        val matches = metas.filter { it.id.startsWith("tt") && normalize(it.name) == wanted }
        val byYear = year?.let { y ->
            matches.firstOrNull { m -> m.year() == y } ?: matches.firstOrNull { m -> m.year()?.let { kotlin.math.abs(it - y) <= 1 } == true }
        }
        return (byYear ?: matches.firstOrNull())?.id
    }

    private fun fetchMeta(type: String, imdbId: String): CinemetaMeta? =
        get("$CINEMETA/meta/$type/$imdbId.json")?.let { json.decodeFromString<CinemetaMetaResponse>(it).meta }
            ?.takeIf { !it.name.isNullOrBlank() }

    // ------------------------------------------------------------------ MyAnimeList (Jikan)

    private fun withMal(d: MediaDetails): MediaDetails {
        val query = cleanTitle(d.item.title).ifBlank { return d }
        val url = "$JIKAN/anime".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).addQueryParameter("limit", "10").build().toString()
        val results = get(url)?.let { json.decodeFromString<JikanSearch>(it).data }.orEmpty()
        val wanted = normalize(query)
        val match = results.firstOrNull { r ->
            r.allTitles().any { normalize(it) == wanted } && (d.item.year == null || r.year == null || r.year == d.item.year)
        } ?: results.firstOrNull { r -> r.allTitles().any { normalize(it) == wanted } } ?: return d
        return d.copy(malId = match.malId)
    }

    // ------------------------------------------------------------------ helpers

    private fun get(url: String): String? =
        client.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }

    private fun encode(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Drops what extensions often add to titles: "(2019)", "Season 2", "[Dub]", "Hindi Dubbed"… */
    private fun cleanTitle(t: String): String = t
        .replace(Regex("[\\[(][^\\])]*[\\])]"), " ")
        .replace(Regex("(?i)\\b(season|s)\\s*\\d+\\b.*$"), " ")
        .replace(Regex("(?i)\\b(hindi|english|dual audio|dubbed|dub|subbed|sub|uncensored)\\b"), " ")
        .replace(Regex("\\s+"), " ").trim()

    private fun normalize(t: String?): String =
        Normalizer.normalize(t.orEmpty(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            .lowercase().replace("&", "and").replace(Regex("[^a-z0-9]"), "")

    @Serializable
    private data class CinemetaCatalog(val metas: List<CinemetaMeta> = emptyList())

    @Serializable
    private data class CinemetaMetaResponse(val meta: CinemetaMeta? = null)

    @Serializable
    private data class CinemetaMeta(
        val id: String = "",
        val name: String? = null,
        val releaseInfo: String? = null,
        val year: String? = null,
        val description: String? = null,
        val poster: String? = null,
        val background: String? = null,
        val logo: String? = null,
        val genres: List<String>? = null,
        val cast: List<String>? = null,
        val runtime: String? = null,
        val imdbRating: String? = null,
        @kotlinx.serialization.SerialName("moviedb_id") val moviedbId: Int? = null,
        val videos: List<CinemetaVideo>? = null,
    ) {
        fun year(): Int? = (releaseInfo ?: year)?.take(4)?.toIntOrNull()
    }

    @Serializable
    private data class CinemetaVideo(
        val season: Int? = null,
        val episode: Int? = null,
        val number: Int? = null,
        val name: String? = null,
        val overview: String? = null,
        val description: String? = null,
        val thumbnail: String? = null,
    )

    @Serializable
    private data class JikanSearch(val data: List<JikanAnime> = emptyList())

    @Serializable
    private data class JikanAnime(
        @kotlinx.serialization.SerialName("mal_id") val malId: Int,
        val title: String? = null,
        @kotlinx.serialization.SerialName("title_english") val titleEnglish: String? = null,
        val titles: List<JikanTitle> = emptyList(),
        val year: Int? = null,
    ) {
        fun allTitles() = listOfNotNull(title, titleEnglish) + titles.map { it.title }
    }

    @Serializable
    private data class JikanTitle(val title: String = "")

    private companion object {
        const val CINEMETA = "https://v3-cinemeta.strem.io"
        const val JIKAN = "https://api.jikan.moe/v4"
        const val TIMEOUT_MS = 10_000L
    }
}
