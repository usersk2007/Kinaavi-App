# AI_RULES.md

## Tech Stack Overview

- **Language & Runtime:** Kotlin (v2.3.20) targeting JVM 17 across Android & Kotlin Multiplatform targets, complemented by modern C++ (CMake 3.22) for high-performance audio DSP and native JNI routines.
- **Multi-Module Architecture:** Multiplatform Gradle setup composed of `:shared` (pure Kotlin multiplatform domain models, lyrics engines, and streaming logic), `:sharedUi` (cross-platform Compose components), `:app` (Android Phone application), `:tv` (Android TV application with Compose for TV), and `:audio:decent-usb-audio-driver` (direct USB audio HAL).
- **UI & Design System:** Modern Jetpack Compose (BOM 2024.12.01, Foundation 1.10.0, Material 3) utilizing custom Liquid Glass shaders, Haze progressive blur (`dev.chrisbanes.haze:haze`), and SF Symbols / Material Icons.
- **Media Playback Engine:** AndroidX Media3 / ExoPlayer (v1.11.0) paired with a native C++ audio engine (`lastwave_audio`, `kinaavi_audio`), supporting bit-perfect USB DAC pass-through, hardware/software DSP, DSD decimation, and vendored FFmpeg audio decoders (ALAC, Dolby Atmos E-AC-3 JOC / AC-4).
- **Networking & Serialization:** Asynchronous Ktor Client 3.5.2 (OkHttp engine, WebSockets plugin for Discord RPC, ContentNegotiation) powered strictly by `kotlinx.serialization` (JSON 1.11.0).
- **Stream Extraction & Sources:** InnerTubeX and NewPipeExtractor (custom stripped JAR avoiding duplicate classpath collisions) for YouTube Music stream resolution, along with SMBJ (SMB2/3) and custom WebDAV clients for remote/local storage.
- **Image Loading & Color Extraction:** Coil 3 (`coil-compose`, `coil-network-okhttp`, `coil-svg`) for remote art and SVG signatures, integrated with AndroidX Palette for dynamic theme & mesh gradient palette extraction.
- **Machine Learning & Audio Analysis:** On-device ONNX Runtime (rebuilt stripped 1.28.0 binary optimized for beat tracking / Automix) combined with native C++ mel/vocal spectrogram analyzers.
- **Storage & Background Processing:** AndroidX DataStore Preferences for settings, Jetpack Security (`EncryptedSharedPreferences`) for credentials, and WorkManager (`androidx.work:work-runtime-ktx`) for scheduled background tasks.

---

## Library & Framework Usage Rules

### 1. UI & Theming
- **Jetpack Compose Material 3:** Build all phone UI with Compose Material 3 (`androidx.compose.material3`). Do NOT use legacy XML Views or fragments for new UI features.
- **TV UI:** For Android TV interfaces under `tv/`, use `androidx.tv:tv-material` and `androidx.tv:tv-foundation`.
- **Frosted Glass & Blurs:** Use `dev.chrisbanes.haze:haze` and `haze-materials` for progressive blurs and translucent glass bars.
- **Icons:** Use `androidx.compose.material:material-icons-extended` or Apple SF Symbols via `sfsymbols-android` (`com.music.kinaavi.ui.icons.SfIcons`).
- **Markdown Rendering:** Use `com.halilibo.compose-richtext:richtext-ui-material3` for rich text and release notes to guarantee proper Compose drawing under Haze layers.

### 2. Media Playback & Audio DSP
- **Media Playback Architecture:** Use `androidx.media3` (`media3-exoplayer`, `media3-session`, `media3-datasource-okhttp`). Manage all background playback through `PlaybackService` and `PlayerConnection`.
- **Stream Formats:** Use `media3-exoplayer-hls` and `media3-exoplayer-dash` for adaptive streaming manifests.
- **Native Audio & DSP:**
  - Route parametric equalizer, loudness normalization, and DSD decimation through `com.lastwave.app.playback` and the native JNI bridges (`DirectOutputBridge`, `ParametricEqBridge`, `DsdJniBridge`).
  - Use `:audio:decent-usb-audio-driver` and `BitPerfectAudioSink` for bit-perfect USB audio DAC output.
  - Never bypass Media3's session state machine when modifying standard playback flows.

### 3. Networking, APIs, & Serialization
- **HTTP & WebSockets:** Use **Ktor Client** (`io.ktor:ktor-client-*`) backed by the OkHttp engine for API queries, lyrics lookup, and Discord WebSocket presence.
- **Direct OkHttp:** Use `okhttp3.OkHttpClient` directly only where required by external library integrations (such as Coil's network fetcher or Media3's `OkHttpDataSource.Factory`).
- **Serialization:** Always use **`kotlinx.serialization`**. Never introduce or use Gson, Jackson, or Moshi.
- **HTML Scraping:** Use **Jsoup** (`org.jsoup:jsoup`) for scraping HTML lyrics and remote website metadata.

### 4. Audio Extraction & Storage Drivers
- **YouTube / InnerTube:** Use **InnerTubeX** as the primary client catalog and **NewPipeExtractor** as the cipher/throttling solver. Notice: NewPipeExtractor is consumed via a stripped JAR task to eliminate classpath duplicate collisions with `org.schabi.newpipe.extractor.utils.Utils`.
- **Network Shares:** Use **SMBJ** (`com.hierynomus:smbj`) exclusively for SMB2/3 network shares. Use `WebDavClient` for WebDAV shares.

### 5. Image Loading & Visual Assets
- **Image Pipeline:** Always use **Coil 3** (`io.coil-kt.coil3:coil-compose`). Do NOT introduce Glide, Picasso, or Fresco.
- **Vector & SVG:** Register and utilize `coil-svg` (`SvgDecoder`) for SVG artwork and artist signatures.
- **Palette Extraction:** Use `androidx.palette:palette-ktx` to extract dominant swatches for mesh backgrounds and dynamic accents.

### 6. Storage & Concurrency
- **Application Preferences:** Use **AndroidX DataStore Preferences** (`androidx.datastore:datastore-preferences`) for user settings and playback flags.
- **Sensitive Credentials:** Use **Jetpack Security Crypto** (`androidx.security:security-crypto:EncryptedSharedPreferences`) for access tokens, session cookies, and login secrets. Never store secrets in plain SharedPreferences.
- **Concurrency:** Rely on standard **Kotlin Coroutines** and `StateFlow` / `SharedFlow`. Avoid RxJava or manual threads.
- **Scheduled Background Work:** Use **AndroidX WorkManager** (`androidx.work:work-runtime-ktx`) for recurring or constraint-based background syncs (e.g., `PlaylistSync`).

### 7. Audio Analysis & Machine Learning
- **Automix & Beat Tracking:** Use the bundled stripped ONNX Runtime (`onnxruntime-android-1.28.0-automix.aar`) and the native analyzers under `app/src/main/cpp/` (`vinaavi_analysis`, `mel_spectrogram`, `loopmix`). Do NOT link the full upstream ONNX runtime AAR to keep APK sizes minimal.
