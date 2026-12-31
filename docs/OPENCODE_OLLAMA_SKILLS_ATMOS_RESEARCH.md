# OpenCode + Ollama + Skills + Dolby Atmos Research (27 Dec 2026)

All-strictly-free integrations performed on this PC are listed first; research verdicts with sources follow. Nothing below costs money unless explicitly marked **[PAID]**.

## 1. Done on this PC

### Ollama → OpenCode (`D:\kinaavi-app\opencode.json` + global `~/.config/opencode/opencode.json`)
Provider order and names encode the rule: FREE first (numbered), PAID last.

| # | Model | Status on this PC (7.2 GB RAM, no discrete GPU) |
|---|---|---|
| 01 | Qwen2.5-Coder 7B `[FREE - downloaded]` | Borderline: 8k ctx max, close other apps |
| 02 | Qwen2.5-Coder 3B `[FREE - downloaded]` | ✅ Fits - primary cheap coder |
| 03 | Llama 3.2 3B `[FREE - downloaded]` | ✅ Fits |
| 04 | Phi4-Mini 3.8B `[FREE - downloaded]` | ✅ Fits |
| 05 | Qwen2.5 1.5B `[FREE - downloaded]` | ✅ Background/small tasks (`small_model`) |
| 06 | Qwen3 8B `[FREE - DOWNLOAD FIRST: ollama pull qwen3:8b]` | ⚠️ Borderline (5.2 GB weights alone) |
| 07 | Qwen3 4B `[FREE - downloaded]` | ✅ **Best general local agent** (downloaded during setup) |
| 08 | Gemma3 4B `[FREE - DOWNLOAD FIRST - chat/vision ONLY, no tool calling]` | Fits RAM, cannot drive agent tools |
| 09 | Llama 3.1 8B `[FREE - DOWNLOAD FIRST]` | ⚠️ Borderline |
| 10 | Qwen2.5-Coder 14B `[FREE - TOO BIG for 7.2GB RAM]` | ❌ 9 GB > RAM - will swap/thrash |

Note (verified behaviour): OpenCode's built-in Ollama discovery only surfaces **downloaded** models; manually configured non-pulled entries error with Ollama 404 "model not found" - hence the DOWNLOAD FIRST labels. OpenCode never auto-pulls.

Provider additions:
- FreeLLMAPI `[FREE - local router]`: `auto` (default model, unchanged) + Claude slots `claude-sonnet-4-5` / `claude-opus-4-5` / `claude-haiku-4-5` labelled `[FREE via local router - auto-routed]`. **These are cosmetic aliases**: the real model is whatever free upstream the router maps to (§2).
- OmniRoute `[FREE - local router]`: 5 auto routes, relabelled.
- Anthropic `[PAID - NEEDS ANTHROPIC API KEY - not configured]`: real Claude models listed last, labelled paid - selecting them without a key errors, by design of the label.

Ollama tuning (User env vars, apply after restarting Ollama from tray): `OLLAMA_MAX_LOADED_MODELS=1`, `OLLAMA_NUM_PARALLEL=1`, `OLLAMA_KEEP_ALIVE=5m`, `OLLAMA_CONTEXT_LENGTH=8192`, `OLLAMA_KV_CACHE_TYPE=q8_0`, `OLLAMA_FLASH_ATTENTION=1`.

### Skills imported globally (`~/.config/opencode/skills/`, 69 SKILL.md + ffmpeg-skill)
- **kajisho5/ffmpeg-skill** (MIT) - video/audio editing skill + MCP; Whisper-small speech engine installed (`npx ffmpeg-skill setup speech`, ~250 MB). Smoke-tested: trimmed test video 4s→2.0s, 6/6 checks passed.
- **anthropics/skills** selective copies: `pdf`, `docx`, `xlsx`, `pptx`, `webapp-testing`, `mcp-builder`, `skill-creator`.
- **obra/superpowers** (MIT) - all 15 (systematic-debugging, TDD, verification-before-completion, writing-plans, brainstorming, code-review, worktrees...).
- **android/skills** (Google, Apache-2.0) - full tree under `skills/android/` (Media3, Compose perf, testing, navigation, profiler, security...). Whole repos also cloned to `~/.config/opencode/skill-sources/` and registered in global config `skills: [...]` - update with `git pull` there.
- Why not "clone everything": OpenCode advertises every skill name+description to the model each step; 800 skills would kill context on small local models, and famous lists (VoltAgent, hesreallyhim) are indexes containing zero skills. Curated ~70 beats quantity.

### MCP servers added globally (`mcp.servers`)
- `ffmpeg-skill` (local, `npx -y ffmpeg-skill mcp`) - edit/make_short/look/tool.
- `context7` (remote, free) - current library docs lookup.
- `github` (remote official) - auth via `{env:GITHUB_PAT}`, set from your existing `gh` login (User env var; value never printed/committed).
- `playwright` (local, **disabled** - enable per-project for web testing; heavy on 7.2 GB RAM).
- `browse` (pre-existing, untouched).

### Media/PDF tools installed
- `capcut-cli` 0.39.4 (npm global, MIT) - builds/edits real CapCut & JianYing drafts (`draft_content.json`): subtitles, timing, speed, volume, templates, long→shorts. Note: newer CapCut encrypts drafts - use a pre-encryption desktop build for template loading.
- Python: `pypdf`, `pikepdf`, `pymupdf` (merge/split/OCR-prep/redact; proper redaction removes content-stream text, not a black box), `iopaint` + LaMa (image erase on CPU), `auto-editor` (silence/dead-space removal).
- Already present: FFmpeg 9.1 (gyan), Node 22, uv, Python 3.12.

**Example prompts now possible in OpenCode:** "edit like reference.mp4: cuts on beat, word captions, zoom on speaker, give me an editable CapCut draft" · "erase the logo/person from this photo/frames" (LaMa on CPU; generative video add-object is **not** feasible here - Wan/LTX need 8 GB+ discrete GPU, see §3) · "merge these PDFs and redact phone numbers" · "make this talk a 9:16 captioned short at -14 LUFS".

## 2. Claude Code + Ollama - the exact truth
- Ollama does **not** host Claude models. `ollama launch claude --model qwen…` runs Anthropic's Claude Code **CLI frontend** against your local open model via Ollama's Anthropic-compatible endpoint (`ANTHROPIC_BASE_URL=http://localhost:11434`). Docs: https://docs.ollama.com/integrations/claude-code
- Ollama Cloud (`:cloud` models) is **[PAID]** per-token/subscription (Pro $16.67/mo, Max $100/mo) - and still has **no Claude**. https://ollama.com/pricing
- Real Claude inside OpenCode, legitimate routes (all **[PAID]** somehow): (1) Anthropic API key via `/connect`; (2) OpenCode's **Claude Agent** provider - needs Claude Code ≥2.1.248 installed + paid Claude subscription/API key (https://opencode.ai/docs/claude-agent/). **No free real Claude Sonnet exists legitimately**; extracting subscription OAuth tokens into third-party tools violates Anthropic Consumer Terms (8 Oct 2025) - do not use.
- Closest free legit Sonnet-class: OpenRouter `:free` models (free account key, rate-limited, provider-logging caveat) and your local FreeLLMAPI/OmniRoute routers already configured.

## 3. Media editing - what this PC can/cannot do (sourced)
Can (CPU, free): trim/merge/caption/loudnorm/silence-removal/vertical face-crop (ffmpeg-skill, auto-editor); CapCut draft generation (capcut-cli, pyCapCut pinned `0.0.4`); HTML motion-graphics renders ≤1080p (heygen-com/hyperframes, local CLI free - ignore HeyGen cloud); image erase (IOPaint+LaMa CPU); vocal separation slow (demucs, test 30s clips); all PDF work locally.
Cannot practically: generative video editing/add-object (Wan2.1 smallest needs 8.19 GB **VRAM**, ~4 min/5s on RTX 4090; LTX CUDA/H100-tuned; AMD ROCm unsupported on Windows) and quality ProPainter video erase at 720p (19 GB GPU at 720p/50f, NTU non-commercial licence). For static logos: ffmpeg `delogo` or sticker overlay beats AI and is instant. Full tool-by-tool sourced table was in the research session: ffmpeg-skill (18.9k★ MIT), kinocut (alternative, not addition), capcut-cli (1.4k★ MIT), Concat editor (29.9k★ AGPL, human-in-loop), MoneyPrinterTurbo/NarratoAI (LLM-endpoint caveat), Stirling-PDF (prefer local pypdf on 7.2 GB - no Docker).

## 4. Dolby Atmos lossless streaming for Kinaavi - verdict
**At $0 there is no legitimate API to any commercial Atmos catalogue for a small open-source Android app.** Sourced findings:

- Atmos catalogues exist only subscription + first-party/certified apps: TIDAL (device-certification-gated; no desktop/Pixel Atmos), Apple Music, Amazon Music Unlimited. Spotify/Qobuz/Deezer/Napster have **no Atmos** (Spotify/Qobuz = hi-res stereo only). Sources: tidal support pages, apple.com/music + HT212182, dolby.com/experience pages, spotify/qobuz support pages.
- APIs: TIDAL = partner/certification only, no self-serve playback SDK. Apple MusicKit **($99/yr enrolment [PAID])** lets third parties play to subscribers' accounts, but playback goes through Apple's SDK - you never get raw E-AC-3 JOC for Kinaavi's own engine/USB path, and Android Atmos delivery is uncontrolled. Amazon = no public playback SDK found (partner-only). Spotify Web API never exposes streams.
- YouTube Music: InnerTube schema *can* carry `spatialAudioType`/ec-3 signals, but InnerTune/OuterTune/Harmony contain zero Atmos selection code, NewPipeExtractor discards spatial signalling, and no fetched evidence shows `ANDROID_MUSIC` responses serving Atmos for YTM songs (TV-client 5.1 exists - SmartTube - DRM permitting). Treat as an **experiment**: add `audioTrack`/`spatialAudioType` parsing to InnerTubeX and log real responses before promising anything.
- Playback stack reality: Media3 FFmpeg extension decodes `eac3`/`mlp`/`truehd` (upstream FFmpeg has **no AC-4 decoder** - verify Kinaavi's vendored AC-4 claim in the native tree). Android route = decode to multichannel PCM → platform `Spatializer` (API 32+, headphone/speaker virtualization), or compressed passthrough (`ENCODING_E_AC3_JOC`/`DOLBY_MAT`) to HDMI **eARC** sinks that advertise it. USB DACs are PCM endpoints - bit-perfect USB helps stereo PCM, not Atmos objects (multichannel PCM only if the DAC exposes it).
- Free legal test content: Immersive Audio Album free channel-test download (+ paid Atmos albums), per-item CC-licensed Internet Archive audio (check `licenseurl` each item; most "Dolby Atmos" archive items are unlicensed rips - unusable).

**Ranked zero-cost roadmap for Kinaavi:**
1. **Own-file Atmos playback (buildable now):** detect E-AC-3 JOC/TrueHD in local/SMB/WebDAV/NAS files (already Kinaavi sources), decode via vendored FFmpeg → multichannel PCM for Spatializer, or Media3 passthrough to eARC. Same files via Jellyfin/Navidrome DirectPlay (no transcode - transcode destroys Atmos objects).
2. **YouTube experiment (maybe):** InnerTubeX spatial parsing + empirical logging; ship only if non-DRM ec-3 JOC actually appears.
3. **Partner/paid paths:** Apple MusicKit Android ($99/yr, SDK-bypass caveat) or TIDAL/Amazon partner agreements - not $0.
4. Piracy/ripped catalogues: legally unusable in an open-source/Play app - excluded.

## 5. Restart checklist
Quit Ollama (tray) → reopen (applies new env). Restart OpenCode desktop (new providers/skills/MCPs). `GITHUB_PAT` User env var applies to newly started apps.
