# Kinaavi Overhaul — Deep Audit & Plan (2026-12-27)

> Phase 0 deliverable. No APK was built or released for this phase.
> Decisions recorded from the owner (2026-12-27): mixed new theme (Liquid Glass +
> audiophile studio + a fresh third direction, *not* prism-gradient, *not* pure Apple);
> Lyrics AI in Now Playing + full-screen + tap-line dialog (romanization + meaning
> translation fitted to beat, creates/syncs missing lyrics, verifies instrumental
> tags/timings, corrections sync to the central lyrics DB/website);
> voice AI all-languages, natural tone, storage-efficient, no bundled API keys;
> Spotify OAuth-once + silent refresh + podcast RSS streaming;
> navigation Home · Explore · Videos · Radio · Library; downloads to public storage.

## 1. Verified baseline (evidence, not opinion)

| Check | Result |
|---|---|
| `:shared:jvmTest :sharedUi:jvmTest` | ✅ PASS (cached) |
| `:app:testProdDebugUnitTest` (incl. uncommitted changes) | ✅ PASS in 9m24s, many deprecation warnings only |
| GitHub Actions (last 10 runs) | ❌ ALL FAIL — `android-actions/setup-android@v3` runs `sdkmanager tools`, removed in cmdline-tools 16.0 |
| Repo website `npm run build` | ❌ FAIL — `vite` not found (`node_modules` absent; no web CI job, no Pages workflow) |
| Local vs remote | `main` == `origin/main` @ `6d76c8c7`; 38 modified + 9 untracked paths uncommitted |
| Emulator | ✅ AVDs `kinaavi_api35`, `Pixel_3a` exist in `D:\Android\Sdk`; `adb` just isn't on PATH |
| Disk | C: 37 GB free, D: 57 GB free — no storage risk |
| TODO/FIXME | 136 markers in tracked Kotlin |

## 2. Flaw registry

| # | Area | Flaw | Evidence | Severity | Fix phase |
|---|---|---|---|---|---|
| F1 | GitHub CI | Every CI/Release run dies at SDK setup, before compiling | run logs 2026-12-20/21, `Failed to find package 'tools'` | **Blocker** | 0 — ✅ fixed in working tree (direct `sdkmanager` installs, both workflows) |
| F2 | Security | GitHub PAT embedded in plaintext in `origin` remote URL; token scopes include `delete_repo`/`admin:*` | `git remote -v`, `gh auth status` | **High** | Owner: revoke/rotate token; then clean remote URL (gh keyring login already works) |
| F3 | Security/legal | `CricfyClient` hardcodes a *third-party app's* Firebase API key/app-id and decrypts its catalogue | `shared/.../radio/CricfyClient.kt:47-49` | **High** | 5 — audit only; do not expand. Legit sources + user M3U only (Play Protect/takedown risk) |
| F4 | CI | Actions pinned to Node-20 majors (`checkout@v4` etc.) → deprecation warnings, forced Node 24 | run logs | Medium | 0 — bump majors with F1 |
| F5 | Website | Repo-root Vite site is a 3-file scaffold; real sites live in `D:\kinaavi-lyrics-website` / `D:\kinaavi-lyrics-platform`, not wired to this repo; no deploy workflow | `src/App.jsx` only; `npm run build` fails | Medium | 6 — one website source of truth + Pages/CI |
| F6 | Repo hygiene | JVM crash logs (`hs_err_*.log`, `replay_*.log`) in root + `shared/`; odd folders (`gradle_extracted/`, `b5bf2e…/`); README says v0.10.7, code is v0.10.9 | directory listing | Low | 0 — gitignore + cleanup commit |
| F7 | App | 136 TODO/FIXME; heavy deprecation debt (MediaSession `FOLDER_TYPE_*`, `Locale(String,String)` ×20 in Voice AI) | compiler warnings | Medium | 1 — warnings-as-errors sweep per module |
| F8 | Voice AI | No bundled ASR/TTS model: entirely dependent on device's Google SpeechRecognizer (absent/broken on many Xiaomi/Realme builds); robotic prosody risk | `voice/`, `PrismVoiceAi.kt` are interfaces over system APIs; only ONNX models shipped are beat-tracking + vocal separation | **High** | 3 — hybrid: system fallback + optional small per-language Whisper/Vosk downloads + natural TTS profiles |
| F9 | Spotify | PKCE OAuth exists, but silent-refresh/expiry handling is the repeat-login suspect; podcast search (RSS-era) ≠ Spotify catalogue | `SpotifyPkceOAuth.kt`, `SpotifyToken.kt`, `PodcastClient.kt` | **High** | 4 — persist refresh token, proactive refresh, hide login UI when connected, Spotify-metata ↔ RSS episode matching |
| F10 | Radio/TV | Clients exist (`RadioBrowserClient`, `IptvClient`, `EpgTimeline`) but channels show blank: dead/tokenized/DRM/geo streams are never probed or pruned; no HLS quality-variant picker UI | `shared/.../radio/` | **High** | 5 — stream probing/health, ExoPlayer buffer/retry tuning, quality selection from HLS variants, auto-EPG (iptv-org guides), user M3U/EPG |
| F11 | Lyrics | Sync quality varies by source; untracked `AiVocalTranscriber.kt` is a stub pipeline; no correction feedback loop to central DB; translation is word-level, not beat-fitted meaning | `data/lyrics/`, `shared/.../lyrics/ai/` (untracked) | **High** | 2 — monitor: fetch → verify vs audio (vocal activity/instrumental gaps) → re-sync offset → create if missing → romanize + meaning-translate per line; push corrections to lyrics-platform DB |
| F12 | UI perf | Lag/battery: Haze blur + backdrop gestures + heavy Now Playing recomposition; `PlaybackService.kt` is a 10k-line god-class | build warnings, file sizes | **High** | 1 — new theme budget: blur only on bars/cards (GPU-cheap), static player art, recomposition audits, split PlaybackService |
| F13 | Notifications | Custom notification manager + full-bleed layouts exist, but OEM battery killers (Xiaomi/Realme/Poco) kill the service → "system notification dependence" failures, cropped art | `notification/`, `res/layout/notification_*` | Medium | 1 — verify MediaStyle+RemoteViews combo, full-bleed art w/o crop, in-setup OEM autostart/battery guidance wizard |
| F14 | Audio claims | "Force Dolby Atmos on any phone" is physically limited: phones w/o E-AC-3 JOC decoder/license can't render true Atmos; honest path = software decode (already vendored FFmpeg) → PCM → spatial/binaural upmix, labelled honestly. 24-bit/192 kHz availability depends on source (Monochrome/addons), USB bit-perfect path exists | `app/build.gradle.kts` FFmpeg notes, native targets | Medium | 7 — decode+spatialize pipeline, quality badge reflects *actual* delivered stream, never mislabel |
| F15 | Metadata | Artist pages miss cross-language discography; Last.fm needs a key (owner wants zero bundled keys) | `DetailScreen.kt`, `ArtistCredits.kt` | Medium | 4 — keyless union: MusicBrainz + Wikidata/Wikipedia + iTunes Search + Deezer APIs; official-video-first search ranking (YouTube/YT Music) |
| F16 | Downloads | Engine exists (audio/video/FLAC+lyrics tagging, MediaStore) but no Videos tab; download dialog UX is the requested 3D-style picker | `download/`, `VideoDownloader.kt` | Medium | 4 — Videos tab, quality/format dialog, public Music/Movies, embedded `.lrc`+tags options |

| F17 | Startup/ANR | Live emulator capture (`Pixel_3a`, installed dev build) shows “Kinaavi Dev isn't responding”; ANR trace: *executing service …PlaybackService*, RSS 421 MB. **Reproduced on the fresh Phase-1 build** (2026-12-27 15:30, RSS 368 MB): main thread *Runnable* inside `DefaultMediaNotificationProvider.<init>` ← `PlaybackService.onCreate` — no deadlock, just extremely slow cold start. Same session: Pixel Launcher, SystemUI and GMS also ANRing — host CPU saturated (two AVDs + build), debug build unoptimized. Verdict: real startup-weight problem, magnitude unjudgeable on this host; retest on a real device / benchmark build. Mitigations landed: cookie load deferred to IO. Still needed: lazy player creation, startup profiling | `/data/anr/anr_2026-12-27-15-30-01-478`, `docs/overhaul/emulator-baseline-home.png`, `emulator-phase1-home2.png` | **High** | 1 — defer heavy PlaybackService init off main/service-start path, trim startup allocations; baseline screenshot also confirms today's Home = horizontal hero cards + permanent Replay week-row + tabs Home·Explore·Radio·Podcast·TV·Library (Podcast present, Videos missing) |

| F18 | Build | **MethodTooLargeException**: giant `KinaaviApp` composable (~6,400 lines) at JVM 64 KB limit — any added feature breaks the build. Root cause: `-Xmax-inline-size=1000` inlined huge bodies into it | `app/build.gradle.kts:272`, compile logs 2026-12-27 | **Blocker** | 0/1 — ✅ fixed: inline size **64** (128 proved borderline — the error returned after trivial edits; 64 + clean compile verified) + extracted `VideosTabDestination`/`MixesTabDestination` (Radio/Podcast/TV branches). `:app:compileProdDebugKotlin` (clean) + full unit tests (`:app`, `:shared`, `:sharedUi`) green 2026-12-27. Proper long-term cure = split `KinaaviApp` into per-tab files (Phase 1 remainder) |

## Phase 1 progress (2026-12-27, owner: “do next, complete all phases”)

Done & verified (compile + unit tests green):
- **Theme A hero stack**: featured artist = vertical portrait box (`HomeSpotlightHero` 16:10 → 4:5, first in stack); New Releases vertical card kept; Deep Cuts vertical too.
- **Replay seasonal**: `HomeReplayWeekCard` now gated by `showReplayWeek` (caller's month-end window) and moved to a separate card after the heroes — no longer permanent at top.
- **Bigger cards**: `SHELF_CARD_WIDTH` 150dp → 168dp (all 3 duplicate constants) + Featured Artists row 168dp.
- **Videos tab added**: nav is now Home·Explore·**Videos**·Radio·Podcast·TV·Library (`TAB_VIDEOS=2`, constants shifted symbolically; saved-tab migration: a previously saved Library (5) lands on TV once). Content = Home feed's VIDEO-layout shelves (raw `homeState`, bypasses Hide-Videos-on-Home), tap plays as video.
- **PlaybackService startup**: encrypted-prefs cookie load moved off `onCreate` to `Dispatchers.IO` (ANR risk F17 mitigation; fresh-build repro still pending emulator result).
- **MethodTooLarge fixed** (F18 above) — this was blocking *any* new feature.
- Repo hygiene: README 0.10.7→0.10.9; `.gitignore` emulator captures; CI `setup-android` fix (Phase 0, in working tree).

Phases 2–7 progress (2026-12-27, “do it full, no breaks” round — pure cores + wiring, tests green unless noted):

- **P2 Lyrics AI**: `LyricsAiMonitor` (shared, tested) — offset estimation vs vocal segments (median, clamped), suspect-line flagging, instrumental-gap reporting, offset application incl. words. Builds on existing `LyricsSyncEngine` (beat-grid/vocal frames) + untracked `AiVocalTranscriber` endpoint path. Remaining: tap-line dialog UI in Now Playing + romanization/meaning-translation surfacing + correction push to the lyrics-platform DB (`D:\kinaavi-lyrics-platform`).
- **P3 Voice AI**: `VoiceLanguageDetector` (shared, tested) — script detection (Tamil/Devanagari/Telugu/Malayalam/Kannada/Bengali/Gujarati/Urdu/Hebrew/Russian/CJK/Thai/Greek) + romanized Tanglish/Hinglish/Teglish/Manglish token scoring. `OnDeviceAsrModels` catalog (Whisper tiny/base multilingual + Vosk EN small; nothing bundled, opt-in downloads). Remaining: wire detector into `VoiceAiEngine` locale choice + model-download UI.
- **P4 Spotify**: 🎯 root cause was *no code ever called refresh*. Added `SpotifyOAuthRefresher` (single-flight, PKCE public-client refresh, keeps old refresh token when Spotify doesn't rotate, clears only on `invalid_grant`), freshness helpers in `SpotifyPkceOAuth` (tested), startup refresh in `KinaaviApplication`, and connected-state now keys off the *refresh* token (Podcast tab + Profile). Remaining: live-account verification.
- **P5 Radio/TV**: `XmltvParser` (tested; feeds existing `EpgTimeline`, complements `IptvClient.loadEpgForChannel`) + `HlsQuality` (master-playlist renditions, labels, ceiling-aware selection; tested). Remaining: wire quality picker into the TV player UI + stream-probing/pruning of dead channels (needs network runs).
- **P6 Brand/website**: root website now builds ✅ (`npm install` regenerated the out-of-sync lockfile — `picomatch` mismatch was breaking `npm ci`; `vite build` green, badge bumped to v0.10.9). App icon already has a full variant system (liquid/pixel/samsung × glass/neon, adaptive + themed icons) — left untouched. Remaining: Pages deploy workflow decision + unify with `D:\kinaavi-lyrics-website`.
- **P7 Audio honesty**: `AudioQualityLabel` (tested) — Atmos only claimed for real JOC (software-decode labelled), Lossless only for bit-exact codecs, everything else named by codec+bitrate. Remaining: wire into the existing badge UI (replaces ad-hoc strings).

Honestly pending (next iterations, in roadmap order):
- Split `KinaaviApp` god-composable properly; verify no recomposition/perf regression from inline-size 128 on a real device/emulator FPS check.
- Phase 2 Lyrics AI create/sync/verify + tap-line dialog + DB sync (stub `AiVocalTranscriber` exists untracked — needs the real pipeline).
- Phase 3 Voice AI hybrid (system + optional Whisper/Vosk downloads, Tanglish parser exists in `VoiceCommandParser`).
- Phase 4 Spotify silent-refresh hardening + podcast RSS matching + keyless artist union.
- Phase 5 Radio/TV probing + HLS quality picker + auto-EPG (clients exist; needs network testing per stream).
- Phase 6 Brand/icon/website unification (repo website needs `npm ci` + a deploy workflow; real sites in `D:\kinaavi-lyrics-*`).
- Phase 7 Audio labelling; Phase 8 release (nothing released in Phase 1 — dev-debug emulator install only).

## 3. On-device AI inventory

| Model | Shipped? | Size | Purpose | Verdict |
|---|---|---|---|---|
| `beat_this_final0_q8.onnx` | ✅ assets | 23 MB | Automix beat/downbeat | Keep; downloaded-on-demand already designed |
| `vocals_umxhq_int8.onnx` | ✅ assets | 9 MB | Vocal separation (lyrics AI support) | Keep — useful for Lyrics AI verification |
| Whisper / Vosk ASR | ❌ | — | Voice recognition all languages | Phase 3: optional per-language downloads (tiny.en ≈75 MB, base ≈140 MB; Vosk small ≈50 MB/lang) |
| Neural TTS | ❌ (system TTS) | — | Natural voice replies | Phase 3: system TTS + prosody profiles now; Piper/small neural voices optional download later |
| Lyrics AI transcriber | 🚧 untracked stub | — | Create/sync lyrics | Phase 2: wav2vec2/Whisper-tiny on-device for gap-filling only, corrections to server DB |

## 4. Feature integration matrix (target state)

| Feature | Exists today | Target | Phase |
|---|---|---|---|
| Home cards (featured artist, regional new releases) | Partial (Apple-style hero cards) | New-theme cards w/ real cover art, region/language-aware rows (Tamil, Telugu, Hindi…) | 1 |
| Now Playing (half + full-screen art) | ✅ | Full-bleed art both states, cheap blur budget, download dialog | 1 |
| Lyrics AI monitor (+fullscreen +tap-line dialog) | Sync display ✅, AI create/sync 🚧 | Beat-fitted sync, romanization, meaning translation, server DB loop | 2 |
| Prism Voice AI (all languages, Tanglish) | System-API wrappers ✅ | Hybrid offline + optional model downloads, natural prosody | 3 |
| Spotify (login once) | OAuth ✅, refresh fragile | Silent refresh, connected-state everywhere, no repeat login screens | 4 |
| Podcasts | RSS client ✅ | Spotify search → RSS episode streaming in-app | 4 |
| Artist pages (all languages/albums) | Partial | Keyless multi-source union discography + bio | 4 |
| YouTube Videos tab + official-first search | Player exists, no tab | Dedicated tab, audio-only/video downloads any quality | 4 |
| Radio (world, all languages) | ✅ Radio Browser | Language/country browse, health-checked streams, zero-buffer tuning | 5 |
| Live TV / IPTV + EPG + quality | Clients ✅, blank channels | FTA/public playlists + user M3U, auto-EPG, HLS quality picker, probing | 5 |
| Cricfy | Client ✅ (third-party keys) | **Audit only — not expanded** (legal/Play-Protect) | 5 |
| Custom notifications (OEM-safe) | ✅ manager + layouts | Full-bleed uncropped art, OEM setup wizard | 1 |
| Dolby/high-res playback | FFmpeg decode ✅, USB bit-perfect ✅ | Decode+spatialize on any phone, honest quality badges | 7 |
| Website + GitHub unification | Scaffold ⚠️ | One site, Pages deploy, same emblem/theme as app | 6 |
| App icon / brand | Emblem jpg | New unified emblem (app + site + repo social preview) | 6 |

## 5. Theme — DECIDED: A · Crystal Deck (refined, owner 2026-12-27)

See `docs/overhaul/theme-examples.html` — open in a browser. Owner refinements on A:
- **Featured artist = vertical portrait box** (tall rectangle, Apple-Music-style), not a wide banner.
- **New releases cards bigger** (easier tap/read), also surfaced inside the featured-cards area.
- **Replay = separate seasonal card** only (Dec 31–Jan 7 window; Monthly Replay at month-end) — never a permanent Home tile.
- **Now Playing mini-bar = liquid glass** over the artwork backdrop.
- **Bottom bar = all main features**: Home · Explore · Videos · Radio · Podcast · Library.
  Reality check: code already ships Home·Explore·Radio·Podcast·TV·Library (`MainActivity.kt:1479`, tabs 0–5);
  **Videos is the one genuinely missing tab** (Phase 1 adds it; TV stays reachable, decide keep/merge then).
- Colours: clean deep blue-charcoal + gold (owner: current background “not ok”, no messy symbols/icons; attractive 3D glass depth OK).
**B · Vinyl Room** and **C · Editorial/Magazine** remain in the mockup for comparison only.

## 6. Phased roadmap (no release until gates pass)

0. **Trust baseline** — CI fix ✅(working tree), tests green, this audit, theme pick.
1. **New shell + performance** — new theme on Home/Explore/NowPlaying, nav (Home·Explore·Videos·Radio·Library), blur budget, god-class split starts, notifications verify, setup wizard (incl. OEM battery/autostart) asking *every* preference up-front. Gate: 60 fps scroll on emulator, no jank in macrobenchmarks.
2. **Lyrics AI monitor** — create/sync/verify pipeline, tap-line dialog, romanization/meaning translation, central DB sync. Gate: word/line sync error < 150 ms on test set.
3. **Voice AI** — hybrid engine, Tanglish/code-mix parser, optional ASR model downloads, natural TTS. Gate: offline Tamil/Tanglish/Hindi/English commands.
4. **Spotify + Podcasts + Videos + Metadata** — refresh-token hardening, RSS matching, Videos tab, keyless artist union. Gate: fresh login → zero re-login prompts; podcast play in-app.
5. **Radio + legitimate TV** — probing, quality picker, auto-EPG, buffer tuning. Gate: channels list shows only playable streams.
6. **Brand unification** — icon, website, repo social preview, README v-bump.
7. **Audio honesty pass** — Atmos decode+spatialize labelling, hi-res badges from real stream data.
8. **Release** — only after 0–7 gates; signed `app-prod-release.apk`, CI green.

## 6b. Remaining items & Dolby Atmos sources (2026-12-27, for v0.10.10)

**Still remaining after v0.10.10 (prioritised):**
1. Push CI fix live & watch the run go green (workflows changed locally).
2. Split `KinaaviApp` god-composable per-tab (F18 long-term cure); lazy player creation + startup profiling for F17 (verify on a real device — emulator host saturates).
3. Lyrics AI: wire `LyricsAiMonitor` into `LyricsRepository` flow; tap-line dialog (romanization + meaning translation) in Now Playing; push corrections to `D:\kinaavi-lyrics-platform` DB.
4. Voice AI: wire `VoiceLanguageDetector` into `VoiceAiEngine` locale choice; ASR model download UI (catalog ready).
5. Spotify: live-account verification of silent refresh; then hide Connect buttons when a refresh token exists (done in Podcast/Profile states).
6. Radio/TV: quality-picker UI using `HlsQuality`; dead-stream probing/pruning; EPG via existing `IptvClient.loadEpgForChannel` + `XmltvParser`.
7. Audio: wire `AudioQualityLabel` into badges; replace placeholder HRTF (below).
8. Website: GitHub Pages workflow; merge root Vite site with `D:\kinaavi-lyrics-website`.
9. Security (owner): revoke the PAT in the old `origin` URL (remote cleaned at release time; keyring auth via `gh`).

**Dolby Atmos — listen/download legitimately (either/or, owner's choice):**
- *Stream Atmos songs:* **Apple Music** (largest Atmos catalogue), **Amazon Music Unlimited** (Atmos + 360 Reality Audio), **YouTube Music** (E-AC-3 JOC Atmos streams — Kinaavi already extracts and plays these), Deezer/Tidal catalogues vary by region — check their apps for the Atmos badge.
- *Download Atmos / hi-res files:* **2L (https://www.2l.no/)** — Norwegian label selling/downloading immersive formats (Dolby Atmos, DTS:X, Auro-3D) and hi-res FLAC/DSD per album from its catalogue pages; **HDtracks (https://www.hdtracks.com)** for hi-res downloads (Atmos where listed). Download an Atmos (.m4a E-AC-3 JOC / MKV) file to your phone's Music folder and Kinaavi's local library plays it today via the FFmpeg decode path below.
- *In-app path today:* vendored FFmpeg decodes E-AC-3 JOC → 7.1 PCM → native `atmos_spatializer.cpp` downmix (its HRTF coefficients are still the code's own placeholders) and/or Android `Spatializer` on supported devices; USB bit-perfect passthrough exists for Atmos-capable DACs/AVRs.
- *Plugin upgrade path (next audio iteration):* (a) enable FFmpeg `sofalizer` (needs libmysofa in `native/ffmpeg/build.sh`) for measured-SOFA binaural rendering of 7.1, or (b) replace the placeholder coefficients in `atmos_spatializer.cpp` with a proper SOFA HRIR convolution. There is no legitimate free "Atmos plugin" that renders object audio like a licensed Dolby renderer — anyone selling one is repackaging these same open pieces.

## 7. Hard boundaries (stated plainly)

- No pirated streams/playlists will be added or expanded; "all popular channels" is bounded by what's legally playable (FTA/official/user-supplied). Blank channels today are mostly DRM/geo/token-locked — technical, not a UI bug.
- Spotify audio cannot be streamed by third parties; we stream the same episodes via official RSS.
- "Forced Dolby Atmos" = decode + spatial rendering where hardware lacks a decoder; the UI will label what actually plays.
- No API keys bundled in the app (owner requirement) — keyless public APIs + optional user-key cloud features only.
