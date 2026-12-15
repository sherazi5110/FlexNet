# FlexNet

<p align="center"><img src="docs/banner.png" alt="FlexNet" width="420"></p>

<p align="center"><b>A streaming app for Android TV, phones and tablets, powered by CloudStream extensions.</b></p>

FlexNet is a streaming app built around a full-featured Media3 (ExoPlayer) player. Content comes from **CloudStream extensions** (`.cs3`), which you install from CloudStream repositories. FlexNet ships with no content of its own.

Every screen works with touch and with a TV remote's D-pad. The layout follows the screen: phones get a top bar with All / Movies / TV Shows filters, a poster-style banner card and a bottom bar (Home, Search, Library, My FlexNet); portrait tablets keep the wide banner with the same bars; TVs and landscape screens use the side rail. It runs on Android 6.0 (API 23) and newer.

<p align="center"><img src="docs/screenshots/home.jpg" width="100%" alt="Home: sliding banner, Top 10 row and landscape rows"></p>

<p align="center">
  <img src="docs/screenshots/profiles.png" width="49%" alt="Who's watching?">
  <img src="docs/screenshots/details.png" width="49%" alt="Title details">
  <img src="docs/screenshots/extensions.png" width="49%" alt="Extensions">
  <img src="docs/screenshots/settings.png" width="49%" alt="Settings">
</p>

## Contents

- [Install](#install)
- [Quick start](#quick-start)
- [Startup and logo](#startup-and-logo)
- [Features](#features)
- [Extensions (CloudStream)](#extensions-cloudstream)
- [Build](#build)
- [Signing and releases](#signing-and-releases)
- [Project layout](#project-layout)
- [Credits and licences](#credits-and-licences)

## Install

1. Open the [Releases](../../releases) page and download `FlexNet-<version>.apk` from the newest release. The `-debug.apk` is for troubleshooting only.
2. **Phone or tablet:** open the APK and allow your browser or file manager to install unknown apps when Android asks.
3. **Android TV / Google TV / Fire TV:** install the [Downloader](https://www.aftvnews.com/downloader/) app (or any file manager), turn on *Install unknown apps* for it in the TV's settings, and open the APK link with it. You can also install from a computer with `adb install FlexNet-<version>.apk`.

Every FlexNet APK is signed with the same key, so a newer version installs over an older one and keeps your profiles, history and extensions.

## Quick start

1. Launch FlexNet. After the logo animation, pick or create a profile on **Who's watching?**.
2. Go to **Settings → CloudStream extensions → Add repository** and enter a CloudStream repository, for example the official one:
   `https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json`
3. Open the **Repositories** tab, press **Browse** and **Install** the extensions you want.
4. Go back to **Home** and choose a source with the extension picker at the top right. **Search** covers the selected source.

## Startup and logo

<p align="center"><img src="docs/screenshots/intro.png" alt="Startup animation frames" width="100%"></p>

When the app opens, the FlexNet logo animation plays. The "F" builds up stroke by stroke, the camera dives into it, and it bursts into streaks of coloured light that collapse into one red beam. Then **Who's watching?** opens so you can pick a profile. It shows on every launch.

- A tap or any remote key skips the animation, and **Settings → Appearance → Startup animation** turns it off.
- On Android 12 and newer, the system splash screen shows the same "F" on black, so there is no white flash before the animation.
- The launcher icon (with a themed monochrome version for Android 13), the Android TV banner and the wordmark are all traced from the Graphique font. See [Credits](#credits-and-licences).

<p align="center"><img src="docs/screenshots/logo.png" alt="Launcher icon, TV banner and wordmark" width="80%"></p>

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

**Home**: big banners that slide automatically through the extension's trending movies and series (swipe to change; backdrops and title logos come from IMDb metadata when the extension has none), Continue Watching with progress bars, Up next, My List and the rows of the selected extension. Each row uses portrait or landscape cards to match the images the extension provides, and "Top 10" rows show large 1–10 ranks next to each poster. Use the extension picker at the top right to switch extensions.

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
./gradlew :app:testDebugUnitTest          # unit tests, including the CloudStream adapter
./gradlew :app:recordRoborazziDebug       # renders screenshots of each screen to app/build/outputs/roborazzi
```

## Signing and releases

Every APK, debug and release, is signed with the same FlexNet key, so builds install over each other. The key is never committed: `keystore/` is git-ignored. Keep a safe backup of it, because Android only accepts an update signed with the same key.

- **Local builds** read `keystore/flexnet.jks` and `keystore/signing.properties` (`storePassword`, `keyAlias`, `keyPassword`). Without them, Android's debug key is used.
- **GitHub Actions** reads the repository secrets `FLEXNET_KEYSTORE_BASE64` (the .jks file, base64-encoded), `FLEXNET_STORE_PASSWORD`, `FLEXNET_KEY_ALIAS` and `FLEXNET_KEY_PASSWORD`.

### Publishing a release on GitHub

The [`release.yml`](.github/workflows/release.yml) workflow builds and publishes releases. It runs when a tag starting with `v` (such as `v1.0.0`) is pushed, or when a release with a new tag is published on GitHub. It runs the unit tests, builds the release and debug APKs, checks that they share one signing certificate, and attaches them as `FlexNet-<version>.apk` and `FlexNet-<version>-debug.apk` to the release.

**One-time setup:** add the four signing secrets in the repository's **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Value |
| --- | --- |
| `FLEXNET_KEYSTORE_BASE64` | the keystore file, base64-encoded (`base64 -w0 keystore/flexnet.jks`) |
| `FLEXNET_STORE_PASSWORD` | the keystore password |
| `FLEXNET_KEY_ALIAS` | the key alias (`flexnet`) |
| `FLEXNET_KEY_PASSWORD` | the key password |

If they are missing, the workflow stops instead of publishing APKs signed with a different key.

**Each release:**

1. Raise `versionCode` (by at least 1) and `versionName` in [`app/build.gradle.kts`](app/build.gradle.kts), and push.
2. On GitHub, open **Releases → Draft a new release**. Under **Choose a tag**, create a tag like `v1.0.1` on the branch you are releasing, then click **Publish release**. Alternatively, push the tag yourself: `git tag v1.0.1 && git push origin v1.0.1`.
3. Follow the build in the **Actions** tab. It takes about 10 minutes, then the APKs appear on the release.

If a run fails because of a missing secret, add the secret, open the run and click **Re-run all jobs**.

## Project layout

```
app/src/main/kotlin/
├── app/flexnet/
│   ├── FlexNetApp.kt, MainActivity.kt   app start, navigation, side menu
│   ├── api/                             internal models (MediaItem, MediaDetails, StreamSource…)
│   ├── ext/ExtensionManager.kt          installs, loads and updates .cs3 extensions and repositories
│   ├── ext/cloudstream/                 CloudStreamProvider: maps a MainAPI to FlexNet's screens
│   ├── meta/MetadataService.kt          IMDb (Cinemeta) and MyAnimeList (Jikan) lookups
│   ├── skip/SkipService.kt              TheIntroDB and AniSkip
│   ├── data/                            profiles, settings, history, My List
│   └── ui/                              intro, profiles, home, search, details, player, settings
└── com/lagradost/cloudstream3/          the CloudStream app classes extensions expect
app/src/main/res/font/graphique.ttf      logo font
app/src/test/                            adapter tests and Roborazzi screenshot tests
.github/workflows/release.yml            signed release builds
```

## Credits and licences

The logo font is Graphique (`app/src/main/res/font/graphique.ttf`), from [oNline Web Fonts](http://www.onlinewebfonts.com), licensed under CC BY 3.0. The launcher icon, TV banner and wordmark (`res/drawable/ic_launcher_foreground.xml`, `banner.xml`, `logo_wordmark.xml`, `splash_icon.xml`) are traced from its glyphs.

CloudStream's extension library is GPL-3.0 licensed and is bundled in the app. Extensions are made by third parties: FlexNet does not host, provide or control any content.
