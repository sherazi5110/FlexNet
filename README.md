# FlexNet

An Android TV and phone/tablet streaming app. Media3 ExoPlayer is built in, and content comes from **CloudStream extensions** (`.cs3`), which you install from CloudStream repositories. FlexNet ships with no content of its own.

Every screen works with touch and with a TV remote's D-pad.

**Startup:** on launch, the FlexNet logo animation plays. The "F" builds up stroke by stroke, the camera dives into it, and it bursts into streaks of coloured light that collapse into one red beam. Then "Who's watching?" opens so you can pick a profile. A tap or any key skips the animation, and **Settings → Appearance → Startup animation** turns it off.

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

**Skip Intro / Recap / Credits** works for movies, series and anime. Segments are looked up in this order:
1. the extension itself, if it provides them,
2. [TheIntroDB](https://theintrodb.org), using `GET https://api.theintrodb.org/v4/media?tmdb_id=…&season=…&episode=…`. This needs `tmdbId` or `imdbId`. An API key is optional and is set in Settings.
3. [AniSkip](https://api.aniskip.com), using `GET /v2/skip-times/{malId}/{episode}`. This needs `malId`.

Extensions often don't provide these ids. The IMDb metadata lookup (below) fills them in.

**IMDb metadata**: when a title opens, FlexNet looks it up on IMDb through [Cinemeta](https://v3-cinemeta.strem.io), which serves IMDb data as JSON with no key. It adds the IMDb id and **IMDb rating** (shown as a yellow IMDb badge), the TMDB id, plot, genres, cast, runtime, and episode titles, plots and stills. For anime it also finds the MyAnimeList id through [Jikan](https://jikan.moe), which AniSkip needs. It only fills fields the extension left empty. You can turn it off in **Settings → Metadata → IMDb metadata**.

**Profiles**: "Who's watching?" screen, add/edit/delete profiles with a name, colour and emoji avatar. Each profile has its own settings, history, Continue Watching, Up next and My List.

**Home**: hero banner, Continue Watching with progress bars, Up next, My List and the rows of the selected extension. Use the extension picker at the top right to switch extensions.

**Search**: searches only the extension selected in the chip row.

**Settings**: Appearance (accent colour, AMOLED black, poster size, ratings/titles on posters, hero banner, focus zoom), Player & playback (all of the options above, plus preferred audio and subtitle language, max quality, subtitle size) and Extensions.

**Extensions page**: Installed and Repositories tabs. You can add a CloudStream repository and install, update or reinstall its extensions, or install a `.cs3` from a URL or a file. Extensions can be enabled, disabled, removed and reloaded, and they auto-update from their repositories.

## Extensions (CloudStream)

FlexNet runs [CloudStream](https://github.com/recloudstream/cloudstream) extensions. Add a repository in **Extensions → Add repository**. All of these work:

- a `repo.json` URL, e.g. `https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json`
- a `cloudstreamrepo://…` or `https://cs.repo/?…` link
- a repository short code, which is resolved through cutt.ly, or through py.md when it starts with `!`

Then open the **Repositories** tab, press **Browse** and install extensions. You can also install a single `.cs3` with **Extension URL** or **Extension file**.

How it works:

- The app bundles CloudStream's extension library (`com.github.recloudstream.cloudstream:library-android`, set by `cloudstreamVersion` in [`app/build.gradle.kts`](app/build.gradle.kts)). It also provides the few classes that CloudStream keeps in its app instead of the library: `plugins.Plugin`, `CloudStreamApp` / `AcraApplication` (context and key storage), `utils.DataStore` and `CommonActivity.showToast`.
- A `.cs3` file is loaded the way CloudStream loads it. FlexNet reads `manifest.json`, loads `classes.dex`, creates `pluginClassName` and calls `load(context)`.
- Each `MainAPI` the extension registers shows up as a source in the extension picker on Home and Search ([`CloudStreamProvider`](app/src/main/kotlin/app/flexnet/ext/cloudstream/CloudStreamProvider.kt)). Its home rows, search, details, episodes, links and subtitles are all mapped. Built-in and extension-registered extractors work as they do in CloudStream.
- Not supported: torrent and magnet links, and extension settings screens that need CloudStream's own UI classes. Those show an error instead of opening. For anime offered both subbed and dubbed, FlexNet shows the subbed episodes.

Extensions run code inside the app. Only install extensions from repositories you trust. CloudStream and its library are GPL-3.0 licensed.

## Build

Requires JDK 17+ and the Android SDK (platform 35). Dependencies come from Google, Maven Central and JitPack (for the CloudStream library).

```bash
./gradlew :app:assembleRelease            # app/build/outputs/apk/release/app-release.apk
./gradlew :app:recordRoborazziDebug       # renders screenshots of each screen to app/build/outputs/roborazzi
```

### Signing and releases

Every APK, debug and release, is signed with the same FlexNet key, so builds install over each other. The key is never committed: `keystore/` is git-ignored. Keep a safe backup of it, because Android only accepts an update signed with the same key.

- **Local builds** read `keystore/flexnet.jks` and `keystore/signing.properties` (`storePassword`, `keyAlias`, `keyPassword`). Without them, Android's debug key is used.
- **GitHub Actions** reads the repository secrets `FLEXNET_KEYSTORE_BASE64` (the .jks file, base64-encoded), `FLEXNET_STORE_PASSWORD`, `FLEXNET_KEY_ALIAS` and `FLEXNET_KEY_PASSWORD`.

Pushing a tag such as `v1.0.0` runs [`.github/workflows/release.yml`](.github/workflows/release.yml). It runs the tests, builds both APKs, checks that they share one signing certificate and publishes them as a GitHub release. Bump `versionCode` and `versionName` in `app/build.gradle.kts` before tagging a new version.

## Credits

The logo font is Graphique (`app/src/main/res/font/graphique.ttf`), from [oNline Web Fonts](http://www.onlinewebfonts.com), licensed under CC BY 3.0. The launcher icon, TV banner and wordmark (`res/drawable/ic_launcher_foreground.xml`, `banner.xml`, `logo_wordmark.xml`, `splash_icon.xml`) are traced from its glyphs.
