package app.moviebox.skip

import app.moviebox.api.Episode
import app.moviebox.api.MediaDetails
import app.moviebox.api.MediaProvider
import app.moviebox.api.SegmentType
import app.moviebox.api.SkipSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds intro / recap / credits segments. Sources, in order of preference:
 * 1. the extension itself (e.g. a Jellyfin server running Intro Skipper),
 * 2. TheIntroDB (TMDB / IMDb ids, movies and episodes),
 * 3. AniSkip (MyAnimeList id, anime).
 */
class SkipService(
    private val client: OkHttpClient,
    private val theIntroDbKey: () -> String,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, List<SkipSegment>>()

    suspend fun segments(
        provider: MediaProvider,
        details: MediaDetails,
        episode: Episode?,
        durationMs: Long,
    ): List<SkipSegment> {
        val key = "${provider.id}|${details.item.id}|${episode?.id}"
        cache[key]?.let { return it }
        val result = coroutineScope {
            val own = async { runCatching { provider.skipSegments(details, episode) }.getOrDefault(emptyList()) }
            val tidb = async { runCatching { theIntroDb(details, episode, durationMs) }.getOrDefault(emptyList()) }
            val ani = async { runCatching { aniSkip(details, episode, durationMs) }.getOrDefault(emptyList()) }
            merge(listOf(own.await(), tidb.await(), ani.await()))
        }
        cache[key] = result
        return result
    }

    /** For each segment type keep the first source that has it. */
    private fun merge(sources: List<List<SkipSegment>>): List<SkipSegment> =
        SegmentType.entries.flatMap { type ->
            sources.firstOrNull { list -> list.any { it.type == type } }?.filter { it.type == type }.orEmpty()
        }.filter { it.endMs > it.startMs }.sortedBy { it.startMs }

    private suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): JsonObject? =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "MovieBox/1.0")
            headers.forEach { (k, v) -> b.header(k, v) }
            client.newCall(b.build()).execute().use { r ->
                if (!r.isSuccessful) null else json.parseToJsonElement(r.body!!.string()).jsonObject
            }
        }

    /** GET https://api.theintrodb.org/v4/media?tmdb_id=..&season=..&episode=.. */
    private suspend fun theIntroDb(details: MediaDetails, episode: Episode?, durationMs: Long): List<SkipSegment> {
        val idParam = when {
            details.tmdbId != null -> "tmdb_id=${details.tmdbId}"
            details.imdbId != null -> "imdb_id=${details.imdbId}"
            else -> return emptyList()
        }
        val q = buildString {
            append(idParam)
            if (episode != null) append("&season=${episode.season}&episode=${episode.number}")
            if (durationMs > 0) append("&duration_ms=$durationMs")
        }
        val key = theIntroDbKey().trim()
        val headers = if (key.isNotEmpty()) mapOf("Authorization" to "Bearer $key") else emptyMap()
        val obj = getJson("https://api.theintrodb.org/v4/media?$q", headers) ?: return emptyList()
        fun read(name: String, type: SegmentType): List<SkipSegment> =
            (obj[name] as? JsonArray).orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val start = o["start_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val end = o["end_ms"]?.jsonPrimitive?.longOrNull ?: durationMs.takeIf { it > 0 } ?: return@mapNotNull null
                SkipSegment(type, start, end)
            }
        return read("intro", SegmentType.INTRO) + read("recap", SegmentType.RECAP) +
            read("credits", SegmentType.CREDITS) + read("preview", SegmentType.PREVIEW)
    }

    /** GET https://api.aniskip.com/v2/skip-times/{malId}/{episode}?types=op&types=ed&types=recap&episodeLength=.. */
    private suspend fun aniSkip(details: MediaDetails, episode: Episode?, durationMs: Long): List<SkipSegment> {
        val mal = details.malId ?: return emptyList()
        val number = episode?.number ?: 1
        val url = "https://api.aniskip.com/v2/skip-times/$mal/$number" +
            "?types=op&types=ed&types=recap&types=mixed-op&types=mixed-ed&episodeLength=${durationMs / 1000}"
        val obj = getJson(url) ?: return emptyList()
        val results = obj["results"]?.jsonArray.orEmpty()
        return results.mapNotNull { el ->
            val o = el.jsonObject
            val interval = o["interval"]?.jsonObject ?: return@mapNotNull null
            val start = interval["startTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val end = interval["endTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val type = when (o["skipType"]?.jsonPrimitive?.content) {
                "op", "mixed-op" -> SegmentType.INTRO
                "ed", "mixed-ed" -> SegmentType.CREDITS
                "recap" -> SegmentType.RECAP
                else -> return@mapNotNull null
            }
            SkipSegment(type, (start * 1000).toLong(), (end * 1000).toLong())
        }
    }
}
