<p align="center">
  <img src="docs/branding/kinaavi-logo.svg" width="168" alt="Kinaavi — Resonance Wave logo" />
</p>

<h1 align="center">Kinaavi</h1>

<p align="center">
  <strong>Pure sound. Crystal clarity.</strong><br/>
  <span>Audiophile music player · Language-first Live Radio &amp; TV · Podcasts · Replay · Liquid Glass</span>
</p>

<p align="center">
  <a href="https://github.com/usersk2007/Kinaavi-App/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/usersk2007/Kinaavi-App?style=for-the-badge&labelColor=0d1117&color=22d3ee" /></a>
  <a href="https://github.com/usersk2007/Kinaavi-App/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/usersk2007/Kinaavi-App/total?style=for-the-badge&labelColor=0d1117&color=8b5cf6" /></a>
  <a href="https://github.com/usersk2007/Kinaavi-App/blob/main/LICENSE"><img alt="License GPL-3.0" src="https://img.shields.io/github/license/usersk2007/Kinaavi-App?style=for-the-badge&labelColor=0d1117" /></a>
  <img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3ddc84?style=for-the-badge&labelColor=0d1117&logo=android&logoColor=white" />
</p>

<p align="center">
  <a href="https://github.com/usersk2007/Kinaavi-App/releases/latest"><strong>⬇ Download the latest signed APK</strong></a>
</p>

---

## ✨ What's new in `0.10.21` — The Liquid Glass Update

- **A brand-new Liquid Glass identity** that actually applies everywhere — deep OLED glass surfaces, rounded geometry and the Outfit typeface. The theme no longer "reverts".
- **New original Resonance Wave icon** and matching monochrome status-bar glyph.
- **Apple Music–style Featured Artists** — large, full-resolution artist artwork on the Home feed.
- **Radio & TV organized by LANGUAGE** — Tamil, Hindi, English, Telugu, Malayalam, Kannada, Bengali, Punjabi and 20+ more. Country/region boxes are gone; every channel stays searchable.
- **Language-first Radio engine** with top-rated stations, logos and fast fallback, plus **Cricfy / World Live TV** always available.
- **Samsung-style full-cover Now Playing notification** — blurred artwork fills the shade with the complete, uncropped cover; compact and expanded layouts.
- **Replay 2026** unlocks exactly **January 1 at 00:00**, with accurate Jan 1 – Dec 31 stats and the auto-playing story.
- **Refined download button** with a unique tray/done glyph and circular glass control.
- Faster, lower-memory build pipeline and dozens of Home, artwork and stability fixes.

---

## 🎧 Sound, first

- **Bit-perfect USB DAC output** with a native C++ audio core and direct USB volume handling.
- **Hi-Res FLAC / lossless** with built-in **Monochrome ISRC resolution**, automatic mirror failover, JioSaavn 320 kbps, custom addon sources and multi-client YouTube extraction.
- **Dolby Atmos (E-AC-3 JOC)** rendering and a studio mid/side spatializer.
- Gapless playback, crossfade, parametric EQ, and a ringtone/alarm trimmer.

## 📻 Live world, sorted your way

- **Radio:** thousands of stations via Radio Browser, classified by language, with Tamil Nadu / All-India FM and district stations.
- **Live TV:** free IPTV and Cricfy channels grouped by language, with quality selection, EPG hooks and stream failover.
- **Podcasts:** search, subscribe, episodes and resume — including Spotify shows through public RSS mirrors and your connected Spotify library.

## 🪩 Interface & personalization

- Liquid Glass theming with dynamic cover-art accent color, 10 typography presets, backdrop themes, edge-to-edge artwork and an animated waveform seekbar.
- **Kinaavi Prism Voice AI** — Tamil / Tanglish / English and 16+ languages, wake-word and voice commands.
- **Seasonal Replay:** accurate monthly and yearly listening insights presented as an auto-advancing story.
- Built-in **downloads manager** with lyrics + tags, and a unified media notification.

---

## 📲 Install

1. Open the **[latest Release](https://github.com/usersk2007/Kinaavi-App/releases/latest)** on your Android phone.
2. Download the asset that matches your device — `app-arm64-v8a-…apk` for modern phones, or the universal APK.
3. Allow installs from the trusted source when prompted, then open **Kinaavi**.

Signed release builds · `minSdk 26` (Android 8.0) · `targetSdk 36`.

## 🛠 Build from source

```bash
git clone https://github.com/usersk2007/Kinaavi-App.git
cd Kinaavi-App
# Add your own local.properties with sdk.dir and (optional) SPOTIFY_CLIENT_ID
./gradlew :app:assembleProdRelease
```

- JDK 17 · Android SDK (compile/target 36) · NDK + CMake for the native audio module.
- For low-memory machines, cap Gradle/Kotlin heaps in `gradle.properties` and build a single ABI.

---

## 📜 License

**Kinaavi** is free software released under the **[GNU GPL v3.0](LICENSE)**.
