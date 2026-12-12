package app.flexnet.ext.cloudstream

import app.flexnet.api.Episode
import app.flexnet.api.HomeSection
import app.flexnet.api.MediaDetails
import app.flexnet.api.MediaItem
import app.flexnet.api.MediaProvider
import app.flexnet.api.MediaType
import app.flexnet.api.Season
import app.flexnet.api.StreamSource
import app.flexnet.api.StreamType
import app.flexnet.api.SubtitleTrack
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.AnimeSearchResponse
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TorrentLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import com.lagradost.cloudstream3.Episode as CsEpisode

/**
 * Shows one CloudStream `MainAPI` (a site registered by a .cs3 extension) as a FlexNet provider.
 *
 * - [MediaItem.id] is the CloudStream URL that `load()` takes.
 * - [Episode.id] is a short hash of the episode's `data` string, which `loadLinks()` takes.
 */
class CloudStreamProvider(val api: MainAPI) : MediaProvider {
    override val id: String = "cs3:${api.name}"
    override val name: String = api.name

    /** Episode id → the data string to pass to loadLinks. */
    private val episodeData = ConcurrentHashMap<String, String>()

    /** Movie / live item id → the data string to pass to loadLinks. */
    private val movieData = ConcurrentHashMap<String, String>()

    override suspend fun home(): List<HomeSection> = withContext(Dispatchers.IO) {
        if (!api.hasMainPage) return@withContext emptyList()
        val results = coroutineScope {
            api.mainPage.map { page ->
                async { runCatching { api.getMainPage(1, MainPageRequest(page.name, page.data, page.horizontalImages)) } }
            }.awaitAll()
        }
        val sections = results.mapNotNull { it.getOrNull() }
            .flatMap { it.items }
            .map { list -> HomeSection(list.name, list.list.map(::toItem), horizontal = list.isHorizontalImages) }
            .filter { it.items.isNotEmpty() }
        if (sections.isEmpty()) results.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it.friendly() }
        sections
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val results = try {
            api.search(query, 1)?.items.orEmpty()
        } catch (t: Throwable) {
            throw t.friendly()
        }
        results.map(::toItem)
    }

    override suspend fun details(item: MediaItem): MediaDetails = withContext(Dispatchers.IO) {
        val r = try {
            api.load(item.id)
        } catch (t: Throwable) {
            throw t.friendly()
        } ?: error("${api.name} couldn't load this title")
        toDetails(item, r)
    }

    override suspend fun streams(details: MediaDetails, episode: Episode?): List<StreamSource> = withContext(Dispatchers.IO) {
        val key = details.item.id
        fun lookup() = if (episode != null) episodeData[episode.id] else movieData[key]
        // The data strings are kept in memory; after a restart, load the title again to get them.
        val data = lookup() ?: run { details(details.item); lookup() }
            ?: error(if (episode != null) "This episode is no longer available" else "Nothing to play for this title")

        val links = Collections.synchronizedList(mutableListOf<ExtractorLink>())
        val subs = Collections.synchronizedList(mutableListOf<SubtitleFile>())
        val failure = runCatching {
            // Extensions call back with links as they find them; keep what arrived if one of them hangs.
            withTimeoutOrNull(LINKS_TIMEOUT_MS) {
                api.loadLinks(data, false, { subs += it }, { links += it })
            }
        }.exceptionOrNull()
        val subtitles = synchronized(subs) { subs.distinctBy { it.url } }.map { s ->
            SubtitleTrack(url = s.url, language = s.lang, label = s.lang)
        }
        val streams = synchronized(links) { links.toList() }
            .filter { it.type != ExtractorLinkType.TORRENT && it.type != ExtractorLinkType.MAGNET }
            .distinctBy { it.url }
            .sortedByDescending { it.quality }
            .map { l -> toStream(l, subtitles) }
        if (streams.isEmpty() && failure != null) throw failure.friendly()
        streams
    }

    private fun toStream(l: ExtractorLink, subtitles: List<SubtitleTrack>) = StreamSource(
        url = l.url,
        name = if (l.name == l.source || l.name.contains(l.source)) l.name else "${l.source} · ${l.name}",
        type = when (l.type) {
            ExtractorLinkType.M3U8 -> StreamType.HLS
            ExtractorLinkType.DASH -> StreamType.DASH
            else -> StreamType.AUTO
        },
        quality = Qualities.getStringByInt(l.quality).ifBlank { null },
        headers = l.getAllHeaders(),
        subtitles = subtitles,
    )

    private fun toItem(s: SearchResponse) = MediaItem(
        id = s.url,
        title = s.name,
        type = mediaType(s.type),
        poster = s.posterUrl,
        year = when (s) {
            is MovieSearchResponse -> s.year
            is TvSeriesSearchResponse -> s.year
            is AnimeSearchResponse -> s.year
            else -> null
        },
        rating = s.score?.toDouble(10),
        badge = s.quality?.name,
        providerId = id,
        posterHeaders = s.posterHeaders.orEmpty(),
    )

    private fun toDetails(item: MediaItem, r: LoadResponse): MediaDetails {
        val episodes: List<CsEpisode> = when (r) {
            is TvSeriesLoadResponse -> r.episodes
            is AnimeLoadResponse -> r.episodes[DubStatus.Subbed]?.takeIf { it.isNotEmpty() }
                ?: r.episodes[DubStatus.Dubbed]?.takeIf { it.isNotEmpty() }
                ?: r.episodes.values.firstOrNull { it.isNotEmpty() }.orEmpty()
            is MovieLoadResponse -> { movieData[item.id] = r.dataUrl; emptyList() }
            is LiveStreamLoadResponse -> { movieData[item.id] = r.dataUrl; emptyList() }
            is TorrentLoadResponse -> error("Torrent titles aren't supported")
            else -> emptyList()
        }
        val seasons = episodes.mapIndexed { i, e ->
            val season = e.season ?: 1
            val number = e.episode ?: (i + 1)
            val epId = "cs-" + hash(e.data)
            episodeData[epId] = e.data
            Episode(
                id = epId,
                season = season,
                number = number,
                title = e.name ?: "Episode $number",
                overview = e.description,
                thumbnail = e.posterUrl,
                runtimeMinutes = e.runTime,
            )
        }.groupBy { it.season }.toSortedMap().map { (n, eps) -> Season(n, null, eps) }

        val ids = LoadResponse
        return MediaDetails(
            item = item.copy(
                title = r.name,
                type = mediaType(r.type),
                poster = r.posterUrl ?: item.poster,
                backdrop = r.backgroundPosterUrl ?: r.posterUrl ?: item.backdrop,
                year = r.year ?: item.year,
                rating = r.score?.toDouble(10) ?: item.rating,
                providerId = id,
            ),
            overview = r.plot,
            genres = r.tags.orEmpty(),
            runtimeMinutes = r.duration,
            ageRating = r.contentRating,
            cast = r.actors.orEmpty().map { it.actor.name },
            seasons = seasons,
            tmdbId = with(ids) { r.getTMDbId() }?.toIntOrNull(),
            imdbId = with(ids) { r.getImdbId() },
            malId = with(ids) { r.getMalId() }?.toIntOrNull(),
        )
    }

    private fun mediaType(t: TvType?): MediaType = when (t) {
        TvType.Anime, TvType.OVA -> MediaType.ANIME
        TvType.TvSeries, TvType.Cartoon, TvType.AsianDrama, TvType.Podcast -> MediaType.SERIES
        else -> MediaType.MOVIE
    }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    private fun Throwable.friendly(): Throwable =
        if (this is NotImplementedError) UnsupportedOperationException("${api.name} doesn't support this") else this

    private companion object {
        const val LINKS_TIMEOUT_MS = 60_000L
    }
}
