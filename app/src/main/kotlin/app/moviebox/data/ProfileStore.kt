package app.moviebox.data

import app.moviebox.api.Episode
import app.moviebox.api.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Profiles and each profile's settings, watch history and My List, saved as JSON files. */
class ProfileStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val profilesFile = File(dir, "profiles.json")

    private val _profiles = MutableStateFlow(loadProfiles())
    val profiles: StateFlow<ProfilesFile> = _profiles.asStateFlow()

    private val _current = MutableStateFlow<Profile?>(null)
    val current: StateFlow<Profile?> = _current.asStateFlow()

    private val _data = MutableStateFlow(ProfileData())
    val data: StateFlow<ProfileData> = _data.asStateFlow()

    val settings: ProfileSettings get() = _data.value.settings

    init {
        if (_profiles.value.profiles.isEmpty()) {
            val p = Profile(UUID.randomUUID().toString(), "Profile 1", 0)
            _profiles.value = ProfilesFile(listOf(p), p.id)
            saveProfiles()
        }
        // Load the last profile so the app never runs without one.
        val last = _profiles.value.let { f -> f.profiles.firstOrNull { it.id == f.lastProfileId } ?: f.profiles.first() }
        select(last)
    }

    private fun loadProfiles(): ProfilesFile =
        runCatching { json.decodeFromString<ProfilesFile>(profilesFile.readText()) }.getOrDefault(ProfilesFile())

    private fun dataFile(id: String) = File(dir, "profile_$id.json")

    private fun write(file: File, text: String) {
        scope.launch {
            writeLock.withLock {
                val tmp = File(file.path + ".tmp")
                tmp.writeText(text)
                tmp.renameTo(file)
            }
        }
    }

    private fun saveProfiles() = write(profilesFile, json.encodeToString(ProfilesFile.serializer(), _profiles.value))

    private fun saveData() {
        val p = _current.value ?: return
        write(dataFile(p.id), json.encodeToString(ProfileData.serializer(), _data.value))
    }

    fun select(profile: Profile) {
        _current.value = profile
        _data.value = runCatching { json.decodeFromString<ProfileData>(dataFile(profile.id).readText()) }
            .getOrDefault(ProfileData())
        _profiles.update { it.copy(lastProfileId = profile.id) }
        saveProfiles()
    }

    fun create(name: String, colorIndex: Int, avatar: String): Profile {
        val p = Profile(UUID.randomUUID().toString(), name.trim().ifEmpty { "Profile" }, colorIndex, avatar)
        _profiles.update { it.copy(profiles = it.profiles + p) }
        saveProfiles()
        return p
    }

    fun update(profile: Profile) {
        _profiles.update { f -> f.copy(profiles = f.profiles.map { if (it.id == profile.id) profile else it }) }
        if (_current.value?.id == profile.id) _current.value = profile
        saveProfiles()
    }

    fun delete(id: String) {
        if (_profiles.value.profiles.size <= 1) return
        _profiles.update { f -> f.copy(profiles = f.profiles.filterNot { it.id == id }) }
        dataFile(id).delete()
        if (_current.value?.id == id) select(_profiles.value.profiles.first())
        saveProfiles()
    }

    fun updateSettings(transform: (ProfileSettings) -> ProfileSettings) {
        _data.update { it.copy(settings = transform(it.settings)) }
        saveData()
    }

    fun toggleMyList(item: MediaItem) {
        _data.update { d ->
            val inList = d.myList.any { itemKey(it) == itemKey(item) }
            d.copy(myList = if (inList) d.myList.filterNot { itemKey(it) == itemKey(item) } else listOf(item) + d.myList)
        }
        saveData()
    }

    fun inMyList(item: MediaItem): Boolean = _data.value.myList.any { itemKey(it) == itemKey(item) }

    fun history(item: MediaItem): HistoryEntry? = _data.value.history.firstOrNull { it.key == itemKey(item) }

    fun saveProgress(item: MediaItem, episode: Episode?, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val entry = HistoryEntry(
            item = item,
            episodeId = episode?.id,
            season = episode?.season,
            episode = episode?.number,
            episodeTitle = episode?.title,
            thumbnail = episode?.thumbnail,
            positionMs = positionMs,
            durationMs = durationMs,
            updatedAt = System.currentTimeMillis(),
        )
        _data.update { d ->
            val ep = episode?.id
            d.copy(
                history = listOf(entry) + d.history.filterNot { it.key == entry.key },
                episodeProgress = if (ep != null) d.episodeProgress + (ep to entry.progress) else d.episodeProgress,
            )
        }
        saveData()
    }

    /** The episode was finished: queue [next] in "Up next", or drop the title from Continue Watching. */
    fun finished(item: MediaItem, episode: Episode?, next: Episode?) {
        _data.update { d ->
            val others = d.history.filterNot { it.key == itemKey(item) }
            val progress = if (episode != null) d.episodeProgress + (episode.id to 1f) else d.episodeProgress
            if (next == null) {
                d.copy(history = others, episodeProgress = progress)
            } else {
                val e = HistoryEntry(
                    item = item, episodeId = next.id, season = next.season, episode = next.number,
                    episodeTitle = next.title, thumbnail = next.thumbnail, positionMs = 0, durationMs = 0,
                    updatedAt = System.currentTimeMillis(), upNext = true,
                )
                d.copy(history = listOf(e) + others, episodeProgress = progress)
            }
        }
        saveData()
    }

    fun removeFromHistory(item: MediaItem) {
        _data.update { d -> d.copy(history = d.history.filterNot { it.key == itemKey(item) }) }
        saveData()
    }

    fun clearHistory() {
        _data.update { it.copy(history = emptyList(), episodeProgress = emptyMap()) }
        saveData()
    }
}
