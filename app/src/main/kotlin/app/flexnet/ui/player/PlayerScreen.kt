package app.flexnet.ui.player

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import app.flexnet.ui.components.tvClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import app.flexnet.LocalGraph
import app.flexnet.api.Episode
import app.flexnet.api.MediaDetails
import app.flexnet.api.SegmentType
import app.flexnet.api.SkipSegment
import app.flexnet.api.StreamSource
import app.flexnet.api.StreamType
import app.flexnet.data.ResizeMode
import app.flexnet.data.SkipMode
import app.flexnet.ui.components.AppButton
import app.flexnet.ui.components.ChoiceDialog
import app.flexnet.ui.settings.languageName
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Menu { SUBTITLES, QUALITY, AUDIO, SPEED, SOURCE, EPISODES, RESIZE }

private data class TrackOption(val label: String, val group: androidx.media3.common.Tracks.Group?, val index: Int, val selected: Boolean)

private fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(key: String, initialEpisodeId: String?, back: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember { context.findActivity() }
    val scope = rememberCoroutineScope()
    val data by graph.profiles.data.collectAsState()
    val settings = data.settings
    val stepMs = settings.seekStepSeconds * 1000L
    val isTv = remember {
        (context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    // ---------- content state ----------
    var details by remember { mutableStateOf<MediaDetails?>(null) }
    var episode by remember { mutableStateOf<Episode?>(null) }
    var streams by remember { mutableStateOf<List<StreamSource>>(emptyList()) }
    var streamIndex by remember { mutableIntStateOf(0) }
    var segments by remember { mutableStateOf<List<SkipSegment>>(emptyList()) }
    // The episode whose media is in the player. Null while switching, so the old episode's
    // position, duration and credits can't trigger anything for the new one.
    var loadedEpisodeId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadingStreams by remember { mutableStateOf(true) }

    // ---------- player state ----------
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(settings.audioLanguage.ifEmpty { null })
                .setPreferredTextLanguage(settings.subtitleLanguage.ifEmpty { null })
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, settings.subtitleLanguage.isEmpty())
                .apply { if (settings.maxQuality > 0) setMaxVideoSize(Int.MAX_VALUE, settings.maxQuality) }
                .build()
            setPlaybackSpeed(settings.playbackSpeed)
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var bufferedPos by remember { mutableLongStateOf(0L) }
    var tracksTick by remember { mutableIntStateOf(0) }
    var speed by remember { mutableFloatStateOf(settings.playbackSpeed) }
    var resize by remember { mutableStateOf(settings.resizeMode) }

    // ---------- UI state ----------
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var hud by remember { mutableStateOf<Hud?>(null) }
    // 2 = brightness, 3 = volume: which side slider to flash while swiping.
    var sideFlash by remember { mutableStateOf<Int?>(null) }
    var hudTick by remember { mutableIntStateOf(0) }
    var scrub by remember { mutableStateOf<Long?>(null) }
    var showNext by remember { mutableStateOf(false) }
    var nextDismissed by remember { mutableStateOf(false) }
    var nextCountdown by remember { mutableStateOf<Int?>(null) }
    val skipped = remember { mutableSetOf<String>() }

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val skipFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }

    fun poke() { lastInteraction = SystemClock.uptimeMillis() }
    fun showHud(h: Hud) { hud = h; hudTick++ }

    // ---------- brightness & volume ----------
    val window = activity?.window
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume) }
    var brightness by remember {
        mutableFloatStateOf(
            when {
                settings.rememberBrightness && settings.savedBrightness >= 0f -> settings.savedBrightness
                (window?.attributes?.screenBrightness ?: -1f) >= 0f -> window!!.attributes.screenBrightness
                else -> runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
            },
        )
    }
    fun applyBrightness(v: Float) {
        brightness = v.coerceIn(0.01f, 1f)
        window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = brightness } }
    }
    fun applyVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVolume).roundToInt(), 0) }
    }

    // ---------- helpers ----------
    val allEpisodes = remember(details) { details?.allEpisodes().orEmpty() }
    val nextEpisode = remember(details, episode) {
        val ep = episode ?: return@remember null
        allEpisodes.getOrNull(allEpisodes.indexOfFirst { it.id == ep.id } + 1)
    }
    val provider = details?.let { graph.extensions.provider(it.item.providerId) }

    fun saveProgress() {
        val d = details ?: return
        // While switching episodes the player still holds the previous one.
        if (loadedEpisodeId == null || loadedEpisodeId != (episode?.id ?: "")) return
        val dur = player.duration
        if (dur <= 0) return
        graph.profiles.saveProgress(d.item, episode, player.currentPosition, dur)
    }

    fun seekTo(ms: Long) {
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo(ms.coerceIn(0, dur))
        position = player.currentPosition
    }

    fun seekBy(deltaMs: Long) {
        poke()
        seekTo(player.currentPosition + deltaMs)
        showHud(Hud.Jump(deltaMs > 0, (abs(deltaMs) / 1000).toInt()))
    }

    fun togglePlay() {
        poke()
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.isPlaying) player.pause() else player.play()
    }

    fun playEpisode(ep: Episode) {
        val d = details ?: return
        // Leaving an episode near its end counts as watched.
        if (player.duration > 0 && player.currentPosition >= player.duration * 0.9) {
            graph.profiles.finished(d.item, episode, ep)
        } else saveProgress()
        showNext = false; nextDismissed = false; nextCountdown = null
        skipped.clear()
        loadedEpisodeId = null; segments = emptyList(); position = 0L; duration = 0L
        episode = ep
    }

    // ---------- load details, episode, streams ----------
    LaunchedEffect(key) {
        runCatching { graph.cache.details(key) }
            .onSuccess { d ->
                details = d
                val eps = d.allEpisodes()
                val hist = graph.profiles.history(d.item)
                episode = eps.firstOrNull { it.id == initialEpisodeId }
                    ?: eps.firstOrNull { it.id == hist?.episodeId }
                    ?: eps.firstOrNull()
            }
            .onFailure { error = it.message ?: "Could not load this title"; loadingStreams = false }
    }

    LaunchedEffect(details, episode) {
        val d = details ?: return@LaunchedEffect
        val p = graph.extensions.provider(d.item.providerId) ?: run { error = "Extension not available"; return@LaunchedEffect }
        loadingStreams = true; error = null; segments = emptyList(); streams = emptyList()
        loadedEpisodeId = null
        player.stop()
        // Also drop the old media, so position and duration don't carry over to the new episode.
        player.clearMediaItems()
        runCatching { p.streams(d, episode) }
            .onSuccess { list ->
                if (list.isEmpty()) error = "No streams found" else { streamIndex = 0; streams = list }
            }
            .onFailure { error = it.message ?: "Could not load streams" }
        loadingStreams = false
    }

    LaunchedEffect(streams, streamIndex) {
        val s = streams.getOrNull(streamIndex) ?: return@LaunchedEffect
        val d = details ?: return@LaunchedEffect
        error = null
        val http = OkHttpDataSource.Factory(graph.http)
            .setUserAgent(s.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
                ?: "Mozilla/5.0 (Linux; Android 14) FlexNet/1.0")
            .setDefaultRequestProperties(s.headers.filterKeys { !it.equals("User-Agent", true) })
        val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
        val mime = when (s.type) {
            StreamType.HLS -> MimeTypes.APPLICATION_M3U8
            StreamType.DASH -> MimeTypes.APPLICATION_MPD
            StreamType.PROGRESSIVE -> null
            StreamType.AUTO -> when {
                s.url.contains(".m3u8", true) -> MimeTypes.APPLICATION_M3U8
                s.url.contains(".mpd", true) -> MimeTypes.APPLICATION_MPD
                else -> null
            }
        }
        val subs = s.subtitles.map { t ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(t.url))
                .setMimeType(t.mimeType ?: when {
                    t.url.contains(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
                    t.url.contains(".ass", true) || t.url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
                    t.url.contains(".ttml", true) || t.url.contains(".xml", true) -> MimeTypes.APPLICATION_TTML
                    else -> MimeTypes.TEXT_VTT
                })
                .setLanguage(t.language)
                .setLabel(t.label ?: t.language?.let { languageName(it, it) })
                .build()
        }
        val item = MediaItem.Builder().setUri(s.url).setMimeType(mime).setSubtitleConfigurations(subs).build()
        val resumeAt = if (streamIndex > 0 && player.currentPosition > 0) player.currentPosition else {
            graph.profiles.history(d.item)?.takeIf { it.episodeId == episode?.id && !it.finished && !it.upNext }?.positionMs ?: 0L
        }
        // ExoPlayer must only be touched on the main thread.
        withContext(Dispatchers.Main.immediate) {
            player.setMediaSource(factory.createMediaSource(item), resumeAt)
            player.prepare()
            player.playWhenReady = true
        }
        loadedEpisodeId = episode?.id ?: ""
    }

    // Skip segments, once the duration is known.
    val durationKnown = duration > 0
    val mediaReady = loadedEpisodeId != null && loadedEpisodeId == (episode?.id ?: "")
    LaunchedEffect(details, episode, durationKnown, mediaReady) {
        val d = details ?: return@LaunchedEffect
        val p = provider ?: return@LaunchedEffect
        if (!durationKnown || !mediaReady) return@LaunchedEffect
        segments = runCatching { graph.skip.segments(p, d, episode, player.duration) }.getOrDefault(emptyList())
    }

    // ---------- player listener ----------
    val latestNext by rememberUpdatedState(nextEpisode)
    val latestSettings by rememberUpdatedState(settings)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) {
                    val d = details ?: return
                    // Ignore an end reported while the next episode is being loaded.
                    if (loadedEpisodeId == null || loadedEpisodeId != (episode?.id ?: "")) return
                    val next = latestNext
                    if (next != null) {
                        graph.profiles.finished(d.item, episode, next)
                        showNext = true
                        nextCountdown = if (latestSettings.autoplayNext) latestSettings.autoplayCountdown.coerceAtMost(5) else null
                    } else {
                        graph.profiles.finished(d.item, episode, null)
                        controlsVisible = true
                    }
                }
            }
            override fun onPlayerError(e: PlaybackException) {
                error = if (streamIndex < streams.lastIndex) "${e.errorCodeName}. Try another source." else e.errorCodeName
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { tracksTick++ }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Position polling and progress saving.
    LaunchedEffect(player) {
        var lastSave = 0L
        while (true) {
            if (loadedEpisodeId != null) {
                position = player.currentPosition
                duration = player.duration.coerceAtLeast(0)
                bufferedPos = player.bufferedPosition
            }
            val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
            if (abs(v - volume) > 0.02f && sideFlash == null) volume = v
            val now = SystemClock.uptimeMillis()
            if (player.isPlaying && now - lastSave > 5000) { saveProgress(); lastSave = now }
            delay(250)
        }
    }

    // ---------- window setup ----------
    DisposableEffect(Unit) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val oldOrientation = activity?.requestedOrientation
        if (!isTv) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            saveProgress()
            if (latestSettings.rememberBrightness) graph.profiles.updateSettings { it.copy(savedBrightness = brightness) }
            window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = oldOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            player.release()
        }
    }
    LaunchedEffect(Unit) {
        if (settings.rememberBrightness && settings.savedBrightness >= 0f) applyBrightness(settings.savedBrightness)
    }

    // ---------- skip intro / credits ----------
    val activeSkip = segments.firstOrNull { s ->
        s.type != SegmentType.CREDITS && position >= s.startMs && position < s.endMs - 1000 &&
            (if (s.type == SegmentType.RECAP) settings.skipRecap else settings.skipIntro) != SkipMode.OFF
    }
    val activeSkipMode = activeSkip?.let { if (it.type == SegmentType.RECAP) settings.skipRecap else settings.skipIntro }
    fun doSkip(s: SkipSegment) {
        poke()
        skipped += "${s.type}${s.startMs}"
        seekTo(s.endMs)
    }
    LaunchedEffect(activeSkip) {
        val s = activeSkip ?: return@LaunchedEffect
        if (activeSkipMode == SkipMode.AUTO && "${s.type}${s.startMs}" !in skipped) {
            doSkip(s)
            Toast.makeText(context, "Skipped ${s.type.name.lowercase()}", Toast.LENGTH_SHORT).show()
        }
    }
    val inCredits = mediaReady && segments.any { it.type == SegmentType.CREDITS && position >= it.startMs && position < it.endMs }
    LaunchedEffect(inCredits, nextEpisode) {
        if (inCredits && settings.nextOnCredits && nextEpisode != null && !nextDismissed && !showNext) {
            showNext = true
            nextCountdown = if (settings.autoplayNext) settings.autoplayCountdown else null
        }
    }
    val showSkipButton = activeSkip != null && activeSkipMode == SkipMode.BUTTON

    // ---------- auto hide & focus ----------
    LaunchedEffect(controlsVisible, lastInteraction, isPlaying, menu, scrub) {
        if (controlsVisible && isPlaying && menu == null && scrub == null) {
            delay(4500)
            controlsVisible = false
        }
    }
    LaunchedEffect(controlsVisible, showNext, showSkipButton) {
        delay(60)
        runCatching {
            when {
                controlsVisible -> playFocus.requestFocus()
                showNext -> nextFocus.requestFocus()
                showSkipButton -> skipFocus.requestFocus()
                else -> rootFocus.requestFocus()
            }
        }
    }
    LaunchedEffect(hudTick) {
        if ((hud != null || sideFlash != null) && scrub == null) { delay(800); hud = null; sideFlash = null }
    }

    BackHandler {
        when {
            menu != null -> menu = null
            showNext -> { showNext = false; nextDismissed = true }
            controlsVisible && isTv -> controlsVisible = false
            else -> back()
        }
    }

    // ---------- layout ----------
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                poke()
                when (e.key) {
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause, Key.Spacebar -> { togglePlay(); true }
                    Key.MediaFastForward -> { seekBy(stepMs); true }
                    Key.MediaRewind -> { seekBy(-stepMs); true }
                    Key.MediaNext -> { nextEpisode?.let { playEpisode(it) }; true }
                    else -> if (!controlsVisible && !showNext && menu == null) {
                        when (e.key) {
                            Key.DirectionLeft -> { seekBy(-stepMs); true }
                            Key.DirectionRight -> { seekBy(stepMs); true }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (showSkipButton) doSkip(activeSkip!!) else controlsVisible = true
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown, Key.Menu -> { controlsVisible = true; true }
                            else -> false
                        }
                    } else false
                }
            }
            .focusRequester(rootFocus)
            .focusable(),
    ) {
        // Video
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    this.player = player
                }
            },
            update = { pv ->
                pv.resizeMode = when (resize) {
                    ResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    ResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    ResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
                pv.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * settings.subtitleScale)
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Gesture layer: tap, double tap, swipes.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(settings.doubleTapSeek, stepMs) {
                    detectTapGestures(
                        onTap = { poke(); controlsVisible = !controlsVisible },
                        onDoubleTap = { off ->
                            if (!settings.doubleTapSeek) { controlsVisible = !controlsVisible; return@detectTapGestures }
                            when {
                                off.x < size.width * 0.4f -> seekBy(-stepMs)
                                off.x > size.width * 0.6f -> seekBy(stepMs)
                                else -> togglePlay()
                            }
                        },
                    )
                }
                .pointerInput(settings.swipeGestures) {
                    if (!settings.swipeGestures) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Leave the screen edges to the system's back / notification gestures.
                        val edge = 24.dp.toPx()
                        if (down.position.y < edge || down.position.y > size.height - edge ||
                            down.position.x < edge || down.position.x > size.width - edge) return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        var mode = 0 // 1 seek, 2 brightness, 3 volume
                        var dx = 0f
                        var dy = 0f
                        val startPos = player.currentPosition
                        val startBrightness = brightness
                        val startVolume = volume
                        val dur = player.duration.coerceAtLeast(0)
                        var target = startPos
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            val d = c.positionChange()
                            dx += d.x; dy += d.y
                            if (mode == 0) {
                                if (abs(dx) > slop && abs(dx) > abs(dy)) mode = if (dur > 0) 1 else -1
                                else if (abs(dy) > slop) mode = if (down.position.x < size.width / 2) 2 else 3
                            }
                            when (mode) {
                                1 -> {
                                    c.consume()
                                    // A full-width swipe moves up to 3 minutes (or the whole video if shorter).
                                    val range = minOf(dur, 180_000L).toFloat()
                                    target = (startPos + dx / size.width * range).toLong().coerceIn(0, dur)
                                    scrub = target
                                    hud = Hud.Seek(target, target - startPos)
                                }
                                2 -> {
                                    c.consume()
                                    applyBrightness(startBrightness - dy / (size.height * 0.75f))
                                    sideFlash = 2
                                }
                                3 -> {
                                    c.consume()
                                    applyVolume(startVolume - dy / (size.height * 0.75f))
                                    sideFlash = 3
                                }
                            }
                        }
                        if (mode == 1) { seekTo(target); scrub = null }
                        if (mode > 0) hudTick++
                    }
                },
        )

        // Buffering / errors
        if ((buffering || loadingStreams) && error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(56.dp), color = MaterialTheme.colorScheme.primary)
        }
        error?.let { msg ->
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(14.dp)).background(Color(0xDD141418)).padding(24.dp).widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Playback problem", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(msg, color = Color(0xFFB8B8C0))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (streamIndex < streams.lastIndex) AppButton("Next source", primary = true) { streamIndex++ }
                    else if (streams.isNotEmpty()) AppButton("Retry", primary = true) { error = null; player.prepare(); player.play() }
                    AppButton("Back", onClick = back)
                }
            }
        }

        hud?.let { HudView(it, Modifier.align(Alignment.Center)) }

        // While swiping brightness / volume, show only that side's slider (the controls' own
        // sliders already move when the controls are visible).
        val flash = sideFlash
        if (flash != null && !(controlsVisible && settings.showSideSliders)) {
            val h = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.4f).dp.coerceIn(120.dp, 230.dp)
            if (flash == 2) {
                VerticalSlider(brightness, Icons.Filled.BrightnessMedium, "Brightness",
                    Modifier.align(Alignment.CenterStart).padding(start = 20.dp).height(h), onInteract = ::poke) { applyBrightness(it) }
            } else {
                VerticalSlider(volume, Icons.AutoMirrored.Filled.VolumeUp, "Volume",
                    Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).height(h), onInteract = ::poke) { applyVolume(it) }
            }
        }

        // Controls
        AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xCC000000), 0.25f to Color(0x33000000), 0.7f to Color(0x33000000), 1f to Color(0xDD000000))))

                // Top bar: back, subtitles / quality / audio / speed, title panel.
                Row(Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    PlayerIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", size = 48, onClick = back)
                    Spacer(Modifier.width(8.dp))
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        val labels = remember(tracksTick) { currentLabels(player) }
                        PlayerTextButton(labels.first, Icons.Filled.Subtitles) { poke(); menu = Menu.SUBTITLES }
                        PlayerTextButton(labels.second, Icons.Filled.HighQuality) { poke(); menu = Menu.QUALITY }
                        PlayerTextButton(labels.third, Icons.Filled.Audiotrack) { poke(); menu = Menu.AUDIO }
                        PlayerTextButton("${speed}x", Icons.Filled.Speed) { poke(); menu = Menu.SPEED }
                    }
                    details?.let { d -> TitlePanel(d, episode) }
                }

                // Centre: -10s, play/pause, +10s
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    PlayerIcon(Icons.Filled.Replay10, "Back ${settings.seekStepSeconds} seconds", size = 64) { seekBy(-stepMs) }
                    PlayPauseButton(isPlaying, Modifier.focusRequester(playFocus)) { togglePlay() }
                    PlayerIcon(Icons.Filled.Forward10, "Forward ${settings.seekStepSeconds} seconds", size = 64) { seekBy(stepMs) }
                }

                // Side sliders (shorter on phones in landscape so they clear the top and bottom bars)
                val sliderHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.4f).dp.coerceIn(120.dp, 230.dp)
                if (settings.showSideSliders) {
                    VerticalSlider(
                        brightness, Icons.Filled.BrightnessMedium, "Brightness",
                        Modifier.align(Alignment.CenterStart).padding(start = 20.dp).height(sliderHeight),
                        onInteract = ::poke,
                    ) { applyBrightness(it) }
                    VerticalSlider(
                        volume, Icons.AutoMirrored.Filled.VolumeUp, "Volume",
                        Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).height(sliderHeight),
                        onInteract = ::poke,
                    ) { applyVolume(it) }
                }

                // Bottom: seek bar and actions.
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(scrub ?: position), color = Color.White, fontSize = 14.sp, modifier = Modifier.width(64.dp))
                        SeekBar(
                            position, bufferedPos, duration, scrub, segments, stepMs,
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                            onInteract = ::poke,
                            onScrub = { scrub = it },
                            onSeek = { scrub = null; seekTo(it) },
                        )
                        Text(formatTime(duration), color = Color.White, fontSize = 14.sp, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        if (allEpisodes.isNotEmpty()) PlayerTextButton("Episodes", Icons.Filled.VideoLibrary) { poke(); menu = Menu.EPISODES }
                        nextEpisode?.let { ep -> PlayerTextButton("Next Episode", Icons.Filled.SkipNext) { playEpisode(ep) } }
                        PlayerTextButton(resize.label, Icons.Filled.AspectRatio) {
                            // One press moves to the next mode: Fit -> Zoom -> Stretch -> Fit.
                            poke()
                            resize = ResizeMode.entries[(resize.ordinal + 1) % ResizeMode.entries.size]
                        }
                        if (streams.size > 1) {
                            PlayerTextButton(streams.getOrNull(streamIndex)?.let { it.quality ?: it.name } ?: "Source", Icons.Filled.Dns) { poke(); menu = Menu.SOURCE }
                        }
                    }
                }
            }
        }

        // Skip intro button (visible with or without controls).
        if (showSkipButton && !showNext) {
            SkipButton(activeSkip!!.type, skipFocus, Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = if (controlsVisible) 120.dp else 40.dp)) {
                doSkip(activeSkip)
            }
        }

        // Next episode card.
        val next = nextEpisode
        if (showNext && next != null) {
            NextUpCard(
                next, nextCountdown, nextFocus,
                Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = if (controlsVisible) 120.dp else 40.dp),
                onPlay = { playEpisode(next) },
                onCancel = { showNext = false; nextDismissed = true; nextCountdown = null },
            )
        }

        if (menu == Menu.EPISODES && details != null) {
            EpisodesPanel(
                details = details!!,
                current = episode,
                progress = data.episodeProgress,
                onClose = { menu = null; poke() },
            ) { ep ->
                menu = null
                if (ep.id != episode?.id) playEpisode(ep)
            }
        }
    }

    // ---------- menus ----------
    when (menu) {
        Menu.SUBTITLES -> {
            val options = listOf(TrackOption("Off", null, -1, player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))) +
                trackOptions(player, C.TRACK_TYPE_TEXT)
            ChoiceDialog("Subtitles", options, options.firstOrNull { it.selected } ?: options.first(), { it.label }, onDismiss = { menu = null }) { o ->
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
                    if (o.group == null) clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    else setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(o.group.mediaTrackGroup, o.index))
                }.build()
                menu = null
            }
        }
        Menu.QUALITY -> {
            val tracks = trackOptions(player, C.TRACK_TYPE_VIDEO).distinctBy { it.label }
            val hasOverride = player.trackSelectionParameters.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }
            val auto = TrackOption("Auto" + (player.videoFormat?.height?.let { " (${it}p)" } ?: ""), null, -1, !hasOverride)
            val options = listOf(auto) + tracks
            ChoiceDialog("Quality", options, if (hasOverride) tracks.firstOrNull { it.selected } else auto, { it.label }, onDismiss = { menu = null }) { o ->
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
                    if (o.group == null) clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    else setOverrideForType(TrackSelectionOverride(o.group.mediaTrackGroup, o.index))
                }.build()
                menu = null
            }
        }
        Menu.AUDIO -> {
            val options = trackOptions(player, C.TRACK_TYPE_AUDIO)
            if (options.isEmpty()) { Toast.makeText(context, "No other audio tracks", Toast.LENGTH_SHORT).show(); menu = null }
            else ChoiceDialog("Audio", options, options.firstOrNull { it.selected }, { it.label }, onDismiss = { menu = null }) { o ->
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(o.group!!.mediaTrackGroup, o.index)).build()
                menu = null
            }
        }
        Menu.SPEED -> ChoiceDialog("Playback speed", listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f), speed, { "${it}x" }, onDismiss = { menu = null }) {
            speed = it; player.setPlaybackSpeed(it); menu = null
        }
        Menu.RESIZE -> menu = null
        Menu.SOURCE -> ChoiceDialog("Source", streams.indices.toList(), streamIndex,
            { i -> streams[i].let { s -> listOfNotNull(s.name, s.quality).joinToString(" · ") } }, onDismiss = { menu = null }) {
            streamIndex = it; menu = null
        }
        Menu.EPISODES -> Unit // drawn inside the player box as a side panel
        null -> Unit
    }
}

@Composable
private fun PlayPauseButton(playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    // Like the screenshot: a rounded box that gets an accent border when focused.
    Box(
        modifier
            .size(84.dp)
            .then(if (focused) Modifier.border(3.dp, accent, RoundedCornerShape(14.dp)) else Modifier)
            .tvClickable(RoundedCornerShape(14.dp), zoom = 1.08f, onFocus = { focused = it }, onClick = onClick)
            .background(Color(0x44000000)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            if (playing) "Pause" else "Play",
            tint = Color.White, modifier = Modifier.size(52.dp),
        )
    }
}

@Composable
private fun TitlePanel(d: MediaDetails, episode: Episode?) {
    Row(Modifier.widthIn(max = 380.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(start = 12.dp)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.width(14.dp))
        Column {
            Text("You're watching", color = Color(0xFFC8C8D0), fontSize = 13.sp)
            Text(d.item.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (episode != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "S${episode.season} · E${episode.number}", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = 8.dp, vertical = 3.dp),
                        softWrap = false,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(episode.title, color = MaterialTheme.colorScheme.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun trackOptions(player: ExoPlayer, type: Int): List<TrackOption> {
    val out = mutableListOf<TrackOption>()
    var n = 1
    for (g in player.currentTracks.groups) {
        if (g.type != type) continue
        for (i in 0 until g.length) {
            if (!g.isTrackSupported(i)) continue
            val f = g.getTrackFormat(i)
            val lang = f.language?.let { languageName(it, it) }
            val label = when (type) {
                C.TRACK_TYPE_VIDEO -> if (f.height > 0) "${f.height}p" else "Track ${n}"
                C.TRACK_TYPE_AUDIO -> "${n}. " + listOfNotNull(f.label ?: lang ?: "Audio", if (f.channelCount > 2) "${f.channelCount}ch" else null).joinToString(" · ")
                else -> f.label ?: lang ?: "Subtitle $n"
            }
            out += TrackOption(label, g, i, g.isTrackSelected(i))
            n++
        }
    }
    return if (type == C.TRACK_TYPE_VIDEO) out.sortedByDescending { it.label.removeSuffix("p").toIntOrNull() ?: 0 } else out
}

/** Labels for the top bar, like the screenshot: "Subtitles Off", "1080p", "1. English". */
@OptIn(UnstableApi::class)
private fun currentLabels(player: ExoPlayer): Triple<String, String, String> {
    val textOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    val text = if (textOff) null else trackOptions(player, C.TRACK_TYPE_TEXT).firstOrNull { it.selected }?.label
    val video = player.videoFormat?.height?.takeIf { it > 0 }?.let { "${it}p" } ?: "Quality"
    val audio = trackOptions(player, C.TRACK_TYPE_AUDIO).firstOrNull { it.selected }?.label ?: "Audio"
    return Triple(text ?: "Subtitles Off", video, audio)
}
