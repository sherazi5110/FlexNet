# MovieBox

An Android TV and phone/tablet streaming app with a plugin system. Media3 ExoPlayer is built in, and you add your own content sources as extensions. The app comes with one built-in demo extension that plays the Blender open movies, which are Creative Commons licensed.

Every screen works with touch and with a TV remote's D-pad.

## Features

**Player**
- Swipe on the left half of the video for brightness, the right half for volume, and sideways to seek.
- Brightness and volume sliders on the sides. You can drag them, tap them, or focus them and press Up/Down.
- A seek bar you can tap or drag. With a remote, focus it and press Left/Right.
- −10s / +10s buttons, and double tap on the left or right side to jump. The step is configurable: 5, 10, 15 or 30 s.
- **Skip Intro / Skip Recap**, either as a button or automatically.
- **Next Episode** button and an Episodes list. Autoplay of the next episode, with a countdown, starts when the credits begin or when the video ends.
- Menus for subtitles, quality, audio track, playback speed, video size (Fit/Zoom/Stretch) and source.
- With a remote and the controls hidden: Left/Right seek, OK opens the controls (or skips the intro), and the media keys work.
- Resumes where you left off.

**Skip segments** are looked up in this order:
1. the extension itself (`MediaProvider.skipSegments`), for example a Jellyfin server running Intro Skipper,
2. [TheIntroDB](https://theintrodb.org), using `GET https://api.theintrodb.org/v4/media?tmdb_id=…&season=…&episode=…`. This needs `tmdbId` or `imdbId`. An API key is optional and is set in Settings.
3. [AniSkip](https://api.aniskip.com), using `GET /v2/skip-times/{malId}/{episode}`. This needs `malId`.

**Profiles**: "Who's watching?" screen, add/edit/delete profiles with a name, colour and emoji avatar. Each profile has its own settings, history, Continue Watching, Up next and My List.

**Home**: hero banner, Continue Watching with progress bars, Up next, My List and the rows of the selected extension. Use the extension picker at the top right to switch extensions.

**Search**: searches only the extension selected in the chip row.

**Settings**: Appearance (accent colour, AMOLED black, poster size, ratings/titles on posters, hero banner, focus zoom), Player & playback (all of the options above, plus preferred audio and subtitle language, max quality, subtitle size) and Extensions.

**Extensions page**: Installed and Repositories tabs, installing from a catalog URL, plugin URL or plugin file, plus enable/disable, remove and reload.

## Extensions

There are two kinds of extension.

### 1. JSON catalog (no code)

Host a JSON file and add it with **Extensions → Catalog URL**. The format matches [`app/src/main/assets/demo_catalog.json`](app/src/main/assets/demo_catalog.json):

```json
{
  "id": "my-catalog",
  "name": "My Catalog",
  "sections": [ { "title": "Movies", "items": ["m1"] } ],
  "items": [
    {
      "id": "m1", "title": "Title", "type": "MOVIE", "year": 2024, "rating": 7.2,
      "poster": "https://…/poster.jpg", "backdrop": "https://…/backdrop.jpg",
      "overview": "…", "genres": ["Drama"], "runtimeMinutes": 100, "tmdbId": 12345,
      "streams": [
        { "name": "1080p", "url": "https://…/master.m3u8", "type": "HLS",
          "headers": { "Referer": "https://…" },
          "subtitles": [ { "url": "https://…/en.vtt", "language": "en" } ] }
      ],
      "skip": [ { "type": "INTRO", "startMs": 30000, "endMs": 95000 } ]
    }
  ]
}
```

A series uses `"type": "SERIES"` and `"seasons": [{ "number": 1, "episodes": [{ "id", "number", "title", "thumbnail", "streams", "skip" }] }]`.

### 2. Plugin (Kotlin code)

Implement `app.moviebox.api.MediaProvider` from the [`provider-api`](provider-api) module. Use the `ProviderHost` passed to `attach()` for HTTP requests. See [`sample-plugin`](sample-plugin) for a working example.

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :sample-plugin:dexJar      # → sample-plugin/build/plugin/sample-plugin.jar
```

Install the jar with **Extensions → Plugin file**, or host it and use **Plugin URL**. Plugins must depend on `provider-api` with `compileOnly` and must list their class in `META-INF/services/app.moviebox.api.MediaProvider`. A plugin runs code inside the app, so only install plugins you trust.

### Repositories

A repository is a JSON list of installable extensions:

```json
{ "name": "My repo", "description": "…",
  "extensions": [ { "name": "My Plugin", "url": "https://…/my-plugin.jar", "kind": "PLUGIN", "version": "1.0" },
                  { "name": "My Catalog", "url": "https://…/catalog.json", "kind": "CATALOG" } ] }
```

## Build

Requires JDK 17+ and the Android SDK (platform 35).

```bash
./gradlew :app:assembleRelease            # app/build/outputs/apk/release/app-release.apk (debug-signed)
./gradlew :app:recordRoborazziDebug       # renders screenshots of each screen to app/build/outputs/roborazzi
```
