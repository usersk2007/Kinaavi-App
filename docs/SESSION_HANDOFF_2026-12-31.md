# Kinaavi Overhaul — Session Handoff (2026-12-31)

> Read this first in the next session. It records where the code actually lives after
> the `D:\kinaavi-app` folder was repeatedly emptied, exactly what shipped, and the
> precise insertion points for what remains.

## 0. WORKSPACE LOCATION (important)

- **Active repo now: `D:\kinaavi-live`** — full copy of the last green tree + this session's work.
- **Backup / sync copy: `G:\My Drive\Projects\kinaavi-app`** (Google Drive) — also complete, contains `local.properties` with the Spotify ID.
- `D:\kinaavi-app` (the OLD path, and the path Jarvis/scripts point at) was **emptied twice by an external process** on 2026-12-31 (~09:29 and ~16:19), while neighbouring `D:\kinaavi-media-test` survived. Likely a Google-Drive/Jarvis/Kilo sync or cleanup tied to that exact path. **Do not work in `D:\kinaavi-app` until that process is identified and stopped.**
- To keep Jarvis working, repoint `D:\jarvis\skills\core\actions.ps1` (`$script:KinaaviRepo = 'D:\kinaavi-app'`) and `D:\jarvis\memory\projects.md` to `D:\kinaavi-live`, OR stop the wiper and restore the repo to `D:\kinaavi-app`.
- Git HEAD baseline: `55abb5aa` ("fix: TopPicks click signature + VideosScreen Box imports"). All overhaul work is **uncommitted** in the working tree.

### Build / test commands (machine has ~7 GB RAM — run Gradle in background, `--offline`)
```powershell
cd D:\kinaavi-live
.\gradlew.bat --offline :app:compileProdDebugKotlin -x processProdDebugResources   # fast Kotlin check
.\gradlew.bat --offline :app:processProdDebugResources :app:compileProdDebugKotlin  # also validates res/manifest
.\gradlew.bat --offline :shared:jvmTest --tests "com.music.kinaavi.data.*"          # data/radio tests
```
A full Kotlin compile is ~8–12 min cold, ~2–5 min warm. Gradle daemon has been killed by machine restarts (exit `-1` / `4294967295`) — that is environmental, not a code error; just rerun.

## 1. CREDENTIALS

- **Spotify Client ID is configured** in `local.properties` (`SPOTIFY_CLIENT_ID=911099…4ade`, 32 chars). `local.properties` is git-ignored. PKCE public client — **no client secret**. Redirect URI registered in app + dashboard: `kinaavi://spotify-callback`. Dashboard app must add that exact URI; the developer's own account works in Dev Mode.
- Cricfy/Firebase keys are **not shipped**: read from `-Dcricfy.firebase.api.key` / `CRICFY_FIREBASE_API_KEY` and app-id equivalents, empty default. The keyless public sports mirror now loads as a fallback (see below).
- Podcast Index key/secret are still hardcoded (public OSS pair) in `PodcastClient.kt:58-59` — **move to `local.properties`/BuildConfig** like Spotify if strict no-embedded-keys is required.

## 2. SHIPPED THIS SESSION (compiles green; data tests pass)

### Security / foundation
- `CricfyClient.kt`: Firebase key/App-ID/AES secrets no longer hardcoded; env/sysprop with empty fallback; `loadCricfyShelves()` no longer returns empty before the public mirror — when creds are absent it serves `fallbackShelves()` (public sports M3U), so the "World Live TV" box is never empty.
- `AndroidManifest.xml`: removed `REQUEST_INSTALL_PACKAGES` (Play-Protect claim now accurate).
- `.gitignore`: `hs_err_pid*.log`, `replay_pid*.log`.
- Website `src/App.jsx`: TV/Leanback card → Android Phone & Tablet (SDK 36 / min 26).

### Liquid Glass theme (the "selecting Liquid Glass changes nothing" bug)
The old `KinaaviTheme()` still used the flat Apple-red scheme + small shapes, so the toggle only affected glass effects. The **base theme itself** is now the new system:
- `app/.../ui/theme/KinaaviColors.kt` — true-black `#05070A`, surfaces, cyan/emerald/violet/amber/rose accents, text/glass tokens.
- `app/.../ui/theme/Theme.kt` — `DarkColors`/`LightColors` rebuilt on those tokens with full M3 surface-container roles; `KinaaviShapes` enlarged (10/14/18/26/34 dp); **default font switched from SF `LegacyTypography` to Outfit `KinaaviTypography`** (SF remains the `LEGACY` option). Apple rose `#FA586A` kept as `primary`; `accentSeed` (AI/cover) override preserved.
- `KinaaviTheme.kt` (`NewKinaavi*`/`KinaaviShapesNew`/`KinaaviNewTheme`), `DynamicCoverTheme.kt` (`LocalPlayAccent`, `LocalDynamicThemingEnabled`), `CoverArtTheme.kt` — new primitives (currently available; `DynamicCoverTheme` not yet wrapped at the root — see TODO).
- **Removed the buggy custom photo-background layer** in `MainActivity.kt` (~L504-548): `hasCustomPhoto` forced false; deleted the full-bleed `AsyncImage` branch; custom photo now falls back to the stable themed/gradient base.

### Home cards (Apple-Music-style, large artist treatment)
- `app/.../ui/components/HomeCard.kt` — `KinaaviShelfCard`, `KinaaviVerticalCard`, `KinaaviBadge`, `KinaaviSectionHeader` (self-contained, compiles; note the REAL home is sharedUi — these are app-module primitives for app surfaces).
- `app/.../ui/components/HeroCard.kt` — `KinaaviHeroCard`, `KinaaviHeroChip` fixed (removed invalid Coil result-lambda, correct `TextOverflow`, `Offset` gradients, imports).
- **Real Home** = `sharedUi/.../ui/screens/HomeScreen.kt`: added a dedicated large **`FeaturedArtistCard`** (212×286, 800px art via `artworkAt(800)`, glass ARTIST tag, bottom scrim) and switched `FeaturedArtistsRow` to it (was a 168dp square `ShelfCard`).

### Notification full-cover redesign
Root cause of "small cover on black": the old custom layout **cropped the square sleeve into a 2.25:1 banner** and used one 178dp layout for collapsed+expanded.
- New `res/layout/notification_media_compact.xml` (64dp: full 46dp square cover + 2 lines + keys) and rebuilt `notification_media_fullbleed.xml` (192dp: **blurred cover fills the whole shade** + **full uncropped 104dp cover** + text + transport).
- New `res/drawable/notification_scrim_full.xml`.
- `PlaybackService.kt`: `buildMediaRemoteViews(..., expanded)` replaces `buildFullBleedRemoteViews`; new `compositeCoverBackdrop()` (downscale→upscale blur + darken); cover scaled to 256px; compact vs expanded IDs guarded. Xiaomi/Redmi/Poco keep MediaStyle (HyperOS drops custom RemoteViews) — Realme/Stock/Samsung/Pixel use the custom card. Existing `compositeFullBleedCardBitmap` left in place (now unused by the active path).

### New brand icon
- `res/drawable/ic_launcher_foreground.xml` — original **"Resonance Wave"**: gradient waveform ribbon inside a glass disc + peak node (not a heart, not a letter).
- `res/drawable/ic_launcher_background.xml` — deep glass base with cyan/violet/rose radial glows.
- `res/drawable/ic_notification_logo.xml` — bold monochrome waveform (status bar / monochrome launcher layer). Adaptive XML in `mipmap-anydpi/ic_launcher*.xml` already references these; minSdk 26 means adaptive icons always win (legacy PNGs unused).

### Language-first Radio + TV (the biggest content ask)
- `RadioBrowserClient.kt`: `RadioStation` gained `language/countryCode/tags`; parser reads them; added `LANGUAGE_ISO_CODES`, `stationMatchesLanguage()`, and **`loadLanguageRadioShelves(box)`** which calls `/json/stations/bylanguage/<name>?order=clickcount…` (10-min cache) and merges curated/registry matches.
- `IptvClient.kt`: added **`TV_LANGUAGE_BOXES`** = Cricfy live + All-Languages index + every `/languages/*.m3u` and `index_lang:` explorer. The 100+ country/genre boxes are hidden from the grid (channels remain reachable via search + the language playlists).
- `MixesScreen.kt`: `RADIO_BOX_NAMES` is now 24 languages + All Radio (removed country/region/genre boxes); Radio box-open merges the dedicated language shelf with curated matches; TV grid + art mapping use `TV_LANGUAGE_BOXES`.
- Existing `RegionalLanguageFilter` (Home/AutoPlay/Voice) already does strict script/keyword/anchor-artist filtering, Made-For-You removal, history-first ranking. **Known leak:** `YtMusicRepository.quickPicks()` L371 `.ifEmpty { rawShelves }` reintroduces mixed shelves when filtering empties — decide strict-empty vs fallback.

### Download button
- `sharedUi/.../components/DownloadButton.kt`: replaced generic Material `Download`/`DownloadDone` with the custom **`AuroraIcons.DownloadTray` / `DownloadedCheck`**; OneTap container is now a circular glass button (was a 16dp square "box"). The full download **options dialog** (`DownloadOptionsPrompt.kt`) still needs the visual redesign the owner asked for.

## 3. EXACT REMAINING WORK (with insertion points)

### Podcasts (owner: covers blank, episodes slow, Spotify feed)
- `PodcastClient.kt` (`shared/.../data/radio/`):
  - `PodcastShow` L33-39 has **no language**; add it, populate from PI `language` (L307/325), LibriVox (L1130).
  - Strict language filter is bypassed at **L500-508** (the `langIso in setOf("ta","hi",…)` clause passes all Indian languages) and search merge **L1071-1073**. Replace with a canonical predicate.
  - Curated Spotify-RSS shows are created with **`artworkUrl = null`** at **L111** → blank covers. Enrich via keyless `searchItunesPodcasts(title,1)` / `lookupItunesPodcast` (L1150-1160) in parallel before building the shelf at L589-590.
  - `episodesForShow()` L616-731 fans out PI+iTunes-US/IN+fyyd+RSS+Spotify and only returns at the end → detail spinner. Add a **fast RSS/PI-first flow** (return first successful source, then enrich) or a callback/Flow.
- `MainViewModel.openPodcastPage` **L3446-3473** shows one Loading until the whole fan-out returns; change to progressive `DetailPage.copy(songs=…)` emissions (cached/RSS first, directory enrichment second).
- Spotify personal shows/episodes already work via `SpotifyLibrary` + `SpotifyOAuthRefresher` (single-flight, proactive refresh, only `invalid_grant` clears tokens). With the Client ID now set, verify on device.

### Back/navigation smoothness
- Nav is a custom `mutableStateList` stack + one giant `AnimatedContent` in `MainActivity.kt` (~L3218), NOT NavHost. Pop itself is O(1) (`AppNavigator.pop` L130-136; `MainViewModel.closeDetail` L3863).
- `MainViewModel.openDetail` **L3250+** does possibly-blocking store reads on `viewModelScope` (Main): `LocalPlaylistStore.getPlaylist` L3312, `remoteLibrary` L3313, `downloadedCopyOf` L3320, `OfflinePlaylists.get` L3336, `localPageState` L3337. Wrap the disk/SP cluster in `withContext(Dispatchers.IO)` and hop back for `_detailStack` updates.
- Glass/Haze blur + `pageBackdrop.capture()` on menu open (MainActivity ~L4806) and the always-composed Now Playing sheet are the other jank sources; consider reducing blur passes on low-RAM devices (there is already a high-performance mode).

### Notifications (further)
- Active path: `PlaybackService.createFullBleedNotificationProvider` L4345-4429; RemoteViews L4436+; compositor L4543+ (new `compositeCoverBackdrop`). Legacy `KinaaviCustomNotificationManager` media builders are dead code (only Replay notifications used). Download notifications actually post from `DownloadService.kt` channel `"downloads"` with `ic_notification_logo`.

### IPTV / TV
- `IptvChannel` L24-35 lacks `language/country`; parser `parseM3uBody` L854-943 reads `group-title` and only uses `tvg-language` as a group fallback (L878-880); **`tvg-country` is never parsed**. Add fields + parse, then strict-filter `merged` before `probeAlive` at **L695** and in `searchIptv` L705-724.
- EPG: production parser is `parseGuideTimed` L1017-1073 + hardcoded `EPG_GUIDES` L961-965. `AppSettings.xmltvUrl` (L779) is **not consumed** — wire it into `epgNowFor`. Standalone `XmltvParser.kt`/`EpgTimeline.kt` are test-only.
- Quality: picker appears only when ExoPlayer reports ≥2 heights (`MusicVideoLayout.kt` L362); `HlsQuality.parseMasterPlaylist/select` and `IptvClient.getQualityVariant` are unused. Wire HLS variant parsing for streams whose tracks ExoPlayer doesn't expose.

### Lyrics AI + sync (owner: lyrics out of sync; wants AI generation in seconds)
- Existing stack (do NOT rewrite): `LyricsSyncEngine.kt`, `LyricClock.kt`, `LyricFocus.kt`, `LyricsOffsetSheet.kt`, `LyricsRepository` + 7 providers (`BetterLyrics/Bini/LyricsPlus/SimpMusic/YouTube/TTML/Musixmatch`), `AutomaticLyricsTranscriber.kt`, `ai/LyricsAiMonitor.kt`, `LyricsTranslation.kt`.
- Sync complaint is likely source-timestamp quality + offset; the offset sheet already exists — consider an "AI auto-align" that maps line timestamps to detected vocal onsets. Small on-device model chosen: **~40–80 MB (Vosk small ta+en or Whisper-tiny)**. No model is bundled yet; add a first-run download (WorkManager) rather than shipping weights.

### Voice AI
- `app/.../voice/VoiceAiEngine.kt` (Locale deprecation warnings only), `VoiceWakeService`, `AppVoiceCommandExecutor` (already uses `RegionalLanguageFilter.filterAndRankCandidates`). Owner wants natural multilingual/Tanglish conversation, not canned replies — route through the configured AI endpoint with a system prompt for Tanglish/code-switching; keep on-device commands offline.

### Replay / Wrapped
- `data/stats/ListeningStats.kt` (`summary(ReplayPeriod)` L324, `ReplayPeriod` L1147), `ui/replay/ReplayScreen.kt` L96, `ui/replay/year/ReplayYear*`, and **`ui/player/ReplayShareVideo.kt` already renders a video** — extend it into the Spotify-style full-screen auto-advancing Replay story (Jan 1–Dec 31 stats already modeled; verify date window uses the selected year, not rolling 12 months).

### Fonts / corrupted glyphs
- Bundled fonts (`res/font/*.ttf/.otf`) are **Latin-only**; Tamil/CJK fall back to system. To guarantee no tofu/metric mismatch on OEM ROMs, bundle **Noto Sans Tamil** (and rely on system for CJK or add Noto Sans CJK subset) and prepend it to the Outfit `FontFamily` fallback chain in `Theme.kt`.

### Updater / website / icon
- `AppUpdateChecker.kt` L44-45 already points at the correct `usersk2007/Kinaavi-App` releases; asset prefix `app-`; version `0.10.20` / code 102 in root `build.gradle.kts` L20-21.
- **Wrong repo in `AutomixModels.kt:50`**: downloads model from `usersk2007/Kinaavi` (no `-App`) → likely 404; fix to `Kinaavi-App` or host models elsewhere.
- Website is `src/App.jsx` + Vite (`package.json`, `vite.config.js`, `tailwind.config.js`); `npm install` needed (no `node_modules` in backup). Sync the new feature list/screenshots and the new icon.
- Icon: adaptive vectors done; if the owner wants PNGs regenerated, render the vectors into `mipmap-*` (minSdk 26 makes legacy PNGs unnecessary).

## 4. HONEST LIMITS TO KEEP TELLING THE OWNER
- Third-party IPTV/Cricfy/Radio streams are external: uptime, geo-blocks, DRM and "500+ Tamil channels" are not guaranteed; the app fixes sorting/language/quality/EPG/failover, not source availability.
- Xiaomi/HyperOS/ColorOS force the system media template for active sessions; a fully custom RemoteViews notification cannot replace it there.
- Client-side code cannot be made "un-cloneable"; the realistic bar is no shipped private keys + hardened manifest + R8.
- Do not run release/Play builds unless the owner asks; verification is `compileProdDebugKotlin` + unit tests.

---

## 5. UPDATE (later 2026-12-31) — canonical path moved to G:

- `D:\kinaavi-app` was emptied TWICE by an external sync/agent, and the temporary
  `D:\kinaavi-live` copy also disappeared after a server restart. **The only stable
  copy is `G:\My Drive\Projects\kinaavi-app` (Google Drive). Operate on G: with absolute paths.**
- `GRADLE_USER_HOME=D:\DevTools` (≈15 GB dependency cache already on D:, NOT C:).
- RAM tuning applied in `gradle.properties`: Gradle heap 4096m→**1792m**
  (MaxMetaspace 512m), Kotlin daemon 4096m→**1408m**, workers.max=2, build cache on.
- Build outputs are redirected OFF the Google-Drive tree by
  `D:\DevTools\init.d\kinaavi-builddir.gradle` → `D:\kinaavi-build<modulePath>`.
  Build with:
  `$env:GRADLE_USER_HOME='D:\DevTools'; .\gradlew.bat --offline :app:compileProdDebugKotlin --project-cache-dir=D:\kinaavi-build\pcache`
- Spotify Client ID is in G: `local.properties` (git-ignored).
- **Publish (do NOT keep APKs):** `scripts/Publish-KinaaviRelease.ps1` builds
  `:app:assembleProdRelease` low-RAM, uploads `app-universal-v<ver>.apk` to
  GitHub `usersk2007/Kinaavi-App` via `gh` (already authed as usersk2007, full repo
  scope), then deletes the staged + Gradle APKs. NOT executed yet — run after the
  Replay video work and a green release build, with a version bump + notes.

## 6. REPLAY — what was changed and the remaining VIDEO work (owner's top ask)

Changed now (compiles):
- `ReplayYearModel.yearShown` no longer reveals on Dec 31; the 2026 story unlocks
  **2027-01-01 00:00** and stays prominent Jan 1–3. `ReplaySeasonGateTest` updated.
- `ReplayUnlockScheduler` suppresses the launch notification before 2027-01-01 and
  arms a midnight `AlarmManager` (`setExactAndAllowWhileIdle` with inexact fallback).
- Stats are already an exact calendar year: `ListeningStats.year(2026)` filters
  monthly buckets by `year == 2026` (Jan–Dec).

Still missing (the actual "Instagram-story VIDEO + download at the end"):
- The story player `app/.../ui/replay/year/ReplayYearStories.kt` **auto-closes on the
  last slide** (~L205-217: `if (index == slides.lastIndex) onClose() else goTo(...)`).
  Replace that with an **end card**: Replay again / **Save video** / Done.
- `ReplayYearShareSheet.kt` currently saves a **bitmap card only**
  (`saveToGallery(context, image, ...)` ~L148-170). There is **no MP4 Replay encoder**.
- Reuse the existing on-device video pipeline in
  `app/.../ui/player/LyricsShareVideo.kt` (MediaCodec + EGL/Canvas; FFmpeg skill is
  also available) to render the `ReplayYearSlides` 9:16 frames + motion
  (`ReplayYearMotion.kt`) into an MP4, then save via MediaStore and/or the share sheet.
- `ReplayPoster.kt` / `ReplayShareSheet.kt` show the older image flow; keep them.
- Acceptance: Jan 1 00:00 the Home Replay button + notification open the STORY
  (not the stats `ReplayScreen`); story auto-advances; end card offers Save video;
  exported MP4 is 1080x1920, plays without error, and lands in Gallery/Movies.
