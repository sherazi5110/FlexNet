package app.flexnet.data

import app.flexnet.api.MediaItem
import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val colorIndex: Int = 0,
    /** An emoji, or empty to show the name's first letter. */
    val avatar: String = "",
)

@Serializable
enum class SkipMode(val label: String) { OFF("Off"), BUTTON("Show button"), AUTO("Skip automatically") }

@Serializable
enum class PosterSize(val label: String, val widthDp: Int) { SMALL("Small", 112), MEDIUM("Medium", 140), LARGE("Large", 172) }

@Serializable
enum class ResizeMode(val label: String) { FIT("Fit"), ZOOM("Zoom"), FILL("Stretch") }

@Serializable
data class ProfileSettings(
    // Playback
    val autoplayNext: Boolean = true,
    val autoplayCountdown: Int = 10,
    val skipIntro: SkipMode = SkipMode.BUTTON,
    val skipRecap: SkipMode = SkipMode.BUTTON,
    val nextOnCredits: Boolean = true,
    val seekStepSeconds: Int = 10,
    val doubleTapSeek: Boolean = true,
    val swipeGestures: Boolean = true,
    val showSideSliders: Boolean = true,
    val maxQuality: Int = 0, // 0 = auto, else max height
    val subtitleLanguage: String = "",
    val audioLanguage: String = "",
    val playbackSpeed: Float = 1f,
    val subtitleScale: Float = 1f,
    val resizeMode: ResizeMode = ResizeMode.FIT,
    val rememberBrightness: Boolean = false,
    val savedBrightness: Float = -1f,
    // Appearance
    val accentIndex: Int = 0,
    val posterSize: PosterSize = PosterSize.MEDIUM,
    val showRatings: Boolean = true,
    val showTitles: Boolean = true,
    val showHero: Boolean = true,
    val focusZoom: Boolean = true,
    val amoledBlack: Boolean = false,
    // Metadata
    /** Look titles up on IMDb (through Cinemeta) to fill in ids, ratings, cast, plot and episode info. */
    val imdbMetadata: Boolean = true,
    // Home / search
    val selectedProviderId: String = "",
)

@Serializable
data class HistoryEntry(
    val item: MediaItem,
    val episodeId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val thumbnail: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val updatedAt: Long = 0,
    /** The previous episode was finished and this one is queued. */
    val upNext: Boolean = false,
) {
    val key: String get() = itemKey(item)
    val finished: Boolean get() = durationMs > 0 && positionMs >= durationMs * 0.95
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Serializable
data class ProfileData(
    val settings: ProfileSettings = ProfileSettings(),
    val history: List<HistoryEntry> = emptyList(),
    val myList: List<MediaItem> = emptyList(),
    /** Episode id -> position, for progress bars on the episode list. */
    val episodeProgress: Map<String, Float> = emptyMap(),
)

@Serializable
data class ProfilesFile(val profiles: List<Profile> = emptyList(), val lastProfileId: String? = null)

fun itemKey(item: MediaItem): String = "${item.providerId}::${item.id}"
