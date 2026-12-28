import React, { useState, useEffect, useRef } from 'react';
import {
  Play, Pause, SkipForward, SkipBack, Volume2, VolumeX,
  Radio, Sliders, Mic, Sparkles, Disc, ShieldCheck, Download,
  Layers, Music2, Cpu, Activity, RefreshCw, Smartphone, Tv,
  Headphones, Waves, CheckCircle2, ChevronRight, Share2, Info,
  Volume1, FileText
} from 'lucide-react';

const TRACKS = [
  {
    id: 1,
    title: "Kanmani Anbodu Kadhalan",
    artist: "Ilaiyaraaja, S. Janaki",
    album: "Gunaa (1991)",
    source: "Monochrome ISRC (FLAC)",
    format: "FLAC 24-bit / 96.0 kHz",
    bitrate: "2,840 kbps",
    badge: "Hi-Res Lossless",
    duration: 326,
    cover: "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=600&auto=format&fit=crop&q=80",
    color: "#38bdf8",
    lyrics: [
      { time: 0, text: "Kanmani Anbodu Kaadhalan Naan Ezhudhum Kadidhamae" },
      { time: 14, text: "Ponmani Un Veettil Sowkyama Naan Ingu Sowkyamae" },
      { time: 26, text: "Unna Nenachu Paakkum Pothu Kavithai Varudhu" },
      { time: 38, text: "Kaviyil Un Peyarai Paarkkum Pothu Kaadhal Perugudhu" },
      { time: 52, text: "Undhan Paarvai Enthan Vaazhvin Deepamaagudhae..." }
    ]
  },
  {
    id: 2,
    title: "Midnight Prism Horizon",
    artist: "Automix AI Engine",
    album: "Spatial Lab Showcase",
    source: "Dolby Atmos Core",
    format: "E-AC-3 JOC 7.1.4 Bed",
    bitrate: "768 kbps Spatial",
    badge: "Dolby Atmos",
    duration: 245,
    cover: "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=600&auto=format&fit=crop&q=80",
    color: "#a855f7",
    lyrics: [
      { time: 0, text: "[Spatial Intro: Sub-bass resonance and binaural positioning]" },
      { time: 16, text: "Resonating across the holographic spectrum" },
      { time: 32, text: "Crystal clarity inside the 32-bit floating point matrix" },
      { time: 48, text: "Pure bit-perfect delivery straight to the USB converter" }
    ]
  },
  {
    id: 3,
    title: "Suryan FM 93.5 Live",
    artist: "Tamil Nadu Superhit Broadcast",
    album: "Live Radio Stream",
    source: "Radio Browser API",
    format: "AAC-LC 48.0 kHz Stereo",
    bitrate: "192 kbps Live",
    badge: "Live Radio",
    duration: 9999,
    cover: "https://images.unsplash.com/photo-1598488035139-bdbb2231ce04?w=600&auto=format&fit=crop&q=80",
    color: "#f59e0b",
    lyrics: [
      { time: 0, text: "🔴 Broadcasting Live: Chennai & Tamil Nadu FM Network" },
      { time: 15, text: "Non-stop crystal clear FM stream with zero buffer delay" }
    ]
  },
  {
    id: 4,
    title: "Crystal Rain (Acoustic DSD)",
    artist: "Acoustic Reference Labs",
    album: "Direct DSD Decimation Vol. 2",
    source: "Direct Local DSD",
    format: "DSD256 (11.2 MHz 1-bit)",
    bitrate: "11,289 kbps Native",
    badge: "DSD Bit-Perfect",
    duration: 382,
    cover: "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600&auto=format&fit=crop&q=80",
    color: "#10b981",
    lyrics: [
      { time: 0, text: "[Instrumental reference track with extreme transient response]" },
      { time: 30, text: "Zero aliasing noise filter through kinaavi_audio C++ DSP" }
    ]
  }
];

const THEMES = [
  { id: 'cyan', name: 'Liquid Glass (Cyan)', bg: 'from-sky-950/80 via-slate-900 to-indigo-950/80', accent: '#38bdf8' },
  { id: 'neon', name: 'Neon Violet', bg: 'from-purple-950/80 via-slate-900 to-fuchsia-950/80', accent: '#c084fc' },
  { id: 'emerald', name: 'Emerald Studio', bg: 'from-emerald-950/80 via-slate-900 to-teal-950/80', accent: '#34d399' },
  { id: 'monochrome', name: 'OLED Monochrome', bg: 'from-zinc-950 via-black to-zinc-950', accent: '#f4f4f5' },
];

export default function App() {
  const [currentTrackIndex, setCurrentTrackIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(true);
  const [currentTime, setCurrentTime] = useState(34);
  const [volume, setVolume] = useState(85);
  const [activeTab, setActiveTab] = useState('player'); // 'player', 'dsp', 'voice', 'radio', 'tech'
  const [currentTheme, setCurrentTheme] = useState(THEMES[0]);

  // DSP and Engine Toggles
  const [bitPerfectDac, setBitPerfectDac] = useState(true);
  const [dolbyAtmos, setDolbyAtmos] = useState(true);
  const [automixEnabled, setAutomixEnabled] = useState(true);
  const [eqPreset, setEqPreset] = useState('Harman Target (AutoEq)');
  const [loudnessStage, setLoudnessStage] = useState(true);

  // Voice AI States
  const [voicePersonality, setVoicePersonality] = useState('Prism Crystal');
  const [voiceLang, setVoiceLang] = useState('Tamil & English');
  const [voiceTranscript, setVoiceTranscript] = useState('“Hey Kinaavi, switch to 24-bit Hi-Res and tune into Suryan FM”');
  const [isVoiceListening, setIsVoiceListening] = useState(false);

  const track = TRACKS[currentTrackIndex];

  // Simulated playback timer
  useEffect(() => {
    let interval = null;
    if (isPlaying && track.duration < 1000) {
      interval = setInterval(() => {
        setCurrentTime((prev) => {
          if (prev >= track.duration) {
            return 0;
          }
          return prev + 1;
        });
      }, 1000);
    }
    return () => clearInterval(interval);
  }, [isPlaying, track]);

  const formatTime = (secs) => {
    if (secs > 1000) return 'LIVE';
    const m = Math.floor(secs / 60);
    const s = Math.floor(secs % 60);
    return `${m}:${s < 10 ? '0' : ''}${s}`;
  };

  const handleTriggerVoice = (cmd) => {
    setIsVoiceListening(true);
    setVoiceTranscript(cmd);
    setTimeout(() => {
      setIsVoiceListening(false);
      if (cmd.includes('Suryan FM')) {
        setCurrentTrackIndex(2);
        setIsPlaying(true);
      } else if (cmd.includes('Bit-Perfect')) {
        setBitPerfectDac(true);
      } else if (cmd.includes('Neon')) {
        setCurrentTheme(THEMES[1]);
      }
    }, 1200);
  };

  return (
    <div className={`min-h-screen bg-gradient-to-br ${currentTheme.bg} text-slate-100 flex flex-col font-sans transition-colors duration-700`}>
      {/* Top Glass Navigation Bar */}
      <header className="sticky top-0 z-50 px-4 lg:px-8 py-3.5 glass-panel border-b border-white/10 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-2xl bg-gradient-to-tr from-cyan-500 to-indigo-500 flex items-center justify-center p-0.5 shadow-lg shadow-cyan-500/20">
            <div className="w-full h-full bg-[#0b1120] rounded-[14px] flex items-center justify-center">
              <Disc className="w-5 h-5 text-cyan-400 animate-spin" style={{ animationDuration: isPlaying ? '3s' : '0s' }} />
            </div>
          </div>
          <div>
            <div className="flex items-center gap-2">
              <h1 className="text-lg font-bold tracking-tight text-white flex items-center gap-1.5">
                Kinaavi <span className="text-xs font-semibold px-2 py-0.5 rounded-full bg-cyan-500/20 text-cyan-300 border border-cyan-500/30">v0.10.16</span>
              </h1>
            </div>
            <p className="text-[11px] text-slate-400 font-medium">Pure Sound &bull; Crystal Clarity &bull; C++ DSP Core</p>
          </div>
        </div>

        {/* Navigation Tabs */}
        <nav className="flex items-center gap-1 sm:gap-2 p-1 bg-white/5 rounded-2xl border border-white/10 backdrop-blur-md">
          {[
            { id: 'player', label: 'Now Playing', icon: Music2 },
            { id: 'dsp', label: 'Audio DSP', icon: Sliders },
            { id: 'voice', label: 'Prism Voice AI', icon: Mic },
            { id: 'radio', label: 'Live Radio', icon: Radio },
            { id: 'tech', label: 'Tech Stack & Rules', icon: Cpu },
          ].map((tab) => {
            const Icon = tab.icon;
            const isActive = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className={`flex items-center gap-2 px-3.5 py-1.5 rounded-xl text-xs font-medium transition-all ${
                  isActive
                    ? 'bg-cyan-500 text-white shadow-md shadow-cyan-500/25'
                    : 'text-slate-400 hover:text-white hover:bg-white/5'
                }`}
              >
                <Icon className="w-4 h-4" />
                <span className="hidden md:inline">{tab.label}</span>
              </button>
            );
          })}
        </nav>

        {/* Theme Picker Pill */}
        <div className="hidden lg:flex items-center gap-1.5 p-1 bg-white/5 rounded-full border border-white/10">
          {THEMES.map((t) => (
            <button
              key={t.id}
              onClick={() => setCurrentTheme(t)}
              title={t.name}
              className={`w-6 h-6 rounded-full transition-transform ${
                currentTheme.id === t.id ? 'ring-2 ring-white scale-110' : 'opacity-70 hover:opacity-100'
              }`}
              style={{ backgroundColor: t.accent }}
            />
          ))}
        </div>
      </header>

      {/* Main Container */}
      <main className="flex-1 max-w-7xl w-full mx-auto p-4 sm:p-6 lg:p-8 flex flex-col gap-6">
        
        {/* Dynamic Status / Hardware Ribbon */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <div className="glass-panel p-3.5 rounded-2xl flex items-center gap-3">
            <div className={`p-2.5 rounded-xl ${bitPerfectDac ? 'bg-emerald-500/20 text-emerald-400' : 'bg-slate-700/30 text-slate-400'}`}>
              <Headphones className="w-5 h-5" />
            </div>
            <div>
              <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold">USB Transport</div>
              <div className="text-xs font-bold text-white flex items-center gap-1">
                {bitPerfectDac ? 'Bit-Perfect Direct' : 'Android AudioTrack'}
                {bitPerfectDac && <span className="w-2 h-2 rounded-full bg-emerald-400 animate-pulse"></span>}
              </div>
            </div>
          </div>

          <div className="glass-panel p-3.5 rounded-2xl flex items-center gap-3">
            <div className={`p-2.5 rounded-xl ${dolbyAtmos ? 'bg-purple-500/20 text-purple-400' : 'bg-slate-700/30 text-slate-400'}`}>
              <Waves className="w-5 h-5" />
            </div>
            <div>
              <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold">Spatial Render</div>
              <div className="text-xs font-bold text-white">
                {dolbyAtmos ? 'E-AC-3 JOC Dolby' : 'Stereo 2.0 Fallback'}
              </div>
            </div>
          </div>

          <div className="glass-panel p-3.5 rounded-2xl flex items-center gap-3">
            <div className="p-2.5 rounded-xl bg-cyan-500/20 text-cyan-400">
              <Activity className="w-5 h-5" />
            </div>
            <div>
              <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold">Format & Depth</div>
              <div className="text-xs font-bold text-white truncate max-w-[150px]">{track.format}</div>
            </div>
          </div>

          <div className="glass-panel p-3.5 rounded-2xl flex items-center gap-3">
            <div className="p-2.5 rounded-xl bg-amber-500/20 text-amber-400">
              <Sparkles className="w-5 h-5" />
            </div>
            <div>
              <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold">Source Pipeline</div>
              <div className="text-xs font-bold text-white truncate">{track.source}</div>
            </div>
          </div>
        </div>

        {/* Tab 1: Now Playing & Audio Player */}
        {activeTab === 'player' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
            {/* Left Column: Player Card */}
            <div className="lg:col-span-7 glass-panel rounded-3xl p-6 sm:p-8 flex flex-col gap-6 relative overflow-hidden">
              <div className="absolute top-0 right-0 w-96 h-96 bg-cyan-500/10 rounded-full blur-3xl -z-10 pointer-events-none" />
              
              <div className="flex flex-col sm:flex-row items-center gap-6">
                <div className="relative group shrink-0">
                  <img
                    src={track.cover}
                    alt={track.title}
                    className="w-48 h-48 sm:w-56 sm:h-56 rounded-2xl object-cover shadow-2xl border border-white/10"
                  />
                  <div className="absolute top-3 left-3 bg-black/60 backdrop-blur-md px-2.5 py-1 rounded-full text-[11px] font-semibold text-cyan-300 border border-white/10">
                    {track.badge}
                  </div>
                </div>

                <div className="flex-1 text-center sm:text-left flex flex-col justify-center">
                  <span className="text-xs font-medium text-cyan-400 tracking-wider uppercase mb-1">
                    {track.source}
                  </span>
                  <h2 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight leading-tight">
                    {track.title}
                  </h2>
                  <p className="text-slate-300 text-base font-medium mt-1">{track.artist}</p>
                  <p className="text-slate-400 text-xs mt-0.5">{track.album}</p>

                  <div className="mt-4 flex flex-wrap gap-2 justify-center sm:justify-start">
                    <span className="px-2.5 py-1 rounded-lg bg-white/5 border border-white/10 text-[11px] font-mono text-slate-300">
                      Bitrate: {track.bitrate}
                    </span>
                    <span className="px-2.5 py-1 rounded-lg bg-white/5 border border-white/10 text-[11px] font-mono text-emerald-400 flex items-center gap-1">
                      <ShieldCheck className="w-3.5 h-3.5" /> Bit-Perfect
                    </span>
                  </div>
                </div>
              </div>

              {/* Animated Waveform Visualizer */}
              <div className="py-2">
                <div className="flex items-end justify-between gap-1.5 h-14 px-2 bg-black/20 rounded-2xl border border-white/5">
                  {Array.from({ length: 36 }).map((_, i) => {
                    const heightPercent = isPlaying
                      ? 20 + Math.sin((currentTime * 4) + i * 0.4) * 35 + Math.cos(i * 0.8) * 30
                      : 25;
                    return (
                      <div
                        key={i}
                        className="flex-1 bg-gradient-to-t from-cyan-500 to-indigo-400 rounded-full transition-all duration-150"
                        style={{
                          height: `${Math.max(12, Math.min(100, heightPercent))}%`,
                          opacity: isPlaying ? 0.85 : 0.4
                        }}
                      />
                    );
                  })}
                </div>
              </div>

              {/* Progress Bar */}
              <div className="flex flex-col gap-1.5">
                <input
                  type="range"
                  min="0"
                  max={track.duration > 1000 ? 100 : track.duration}
                  value={track.duration > 1000 ? 50 : currentTime}
                  onChange={(e) => setCurrentTime(Number(e.target.value))}
                  disabled={track.duration > 1000}
                  className="w-full accent-cyan-400 h-2 bg-slate-800 rounded-lg cursor-pointer"
                />
                <div className="flex justify-between text-xs font-mono text-slate-400">
                  <span>{formatTime(currentTime)}</span>
                  <span>{formatTime(track.duration)}</span>
                </div>
              </div>

              {/* Transport Controls */}
              <div className="flex items-center justify-between pt-2">
                <div className="flex items-center gap-2">
                  <button
                    onClick={() => setVolume(volume === 0 ? 80 : 0)}
                    className="p-2.5 rounded-full hover:bg-white/10 text-slate-300"
                  >
                    {volume === 0 ? <VolumeX className="w-5 h-5 text-red-400" /> : <Volume2 className="w-5 h-5" />}
                  </button>
                  <input
                    type="range"
                    min="0"
                    max="100"
                    value={volume}
                    onChange={(e) => setVolume(Number(e.target.value))}
                    className="w-20 sm:w-24 accent-cyan-400 h-1.5 bg-slate-800 rounded-lg cursor-pointer hidden sm:block"
                  />
                </div>

                <div className="flex items-center gap-4">
                  <button
                    onClick={() => setCurrentTrackIndex((prev) => (prev > 0 ? prev - 1 : TRACKS.length - 1))}
                    className="p-3 rounded-full hover:bg-white/10 text-slate-300 transition-colors"
                  >
                    <SkipBack className="w-6 h-6" />
                  </button>

                  <button
                    onClick={() => setIsPlaying(!isPlaying)}
                    className="p-4 rounded-2xl bg-gradient-to-tr from-cyan-500 to-indigo-600 text-white shadow-xl shadow-cyan-500/30 hover:scale-105 active:scale-95 transition-all"
                  >
                    {isPlaying ? <Pause className="w-7 h-7 fill-white" /> : <Play className="w-7 h-7 fill-white ml-0.5" />}
                  </button>

                  <button
                    onClick={() => setCurrentTrackIndex((prev) => (prev < TRACKS.length - 1 ? prev + 1 : 0))}
                    className="p-3 rounded-full hover:bg-white/10 text-slate-300 transition-colors"
                  >
                    <SkipForward className="w-6 h-6" />
                  </button>
                </div>

                <button
                  onClick={() => setBitPerfectDac(!bitPerfectDac)}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold border flex items-center gap-1.5 transition-colors ${
                    bitPerfectDac
                      ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/30'
                      : 'bg-white/5 text-slate-400 border-white/10'
                  }`}
                  title="Direct USB DAC Mode bypasses Android Mixer"
                >
                  <Headphones className="w-3.5 h-3.5" />
                  <span className="hidden sm:inline">DAC</span>
                </button>
              </div>
            </div>

            {/* Right Column: Synced Lyrics & Queue */}
            <div className="lg:col-span-5 flex flex-col gap-6">
              {/* Lyrics Panel */}
              <div className="glass-panel rounded-3xl p-6 flex flex-col h-[280px] overflow-hidden">
                <div className="flex items-center justify-between pb-3 border-b border-white/10">
                  <h3 className="text-sm font-bold text-white flex items-center gap-2">
                    <FileText className="w-4 h-4 text-cyan-400" />
                    Synchronized Lyrics (LrcLib Engine)
                  </h3>
                  <span className="text-[11px] text-cyan-300 font-mono">Word-Synced</span>
                </div>
                <div className="flex-1 overflow-y-auto pt-4 space-y-4 pr-1">
                  {track.lyrics.map((l, idx) => (
                    <p
                      key={idx}
                      className={`text-sm transition-all duration-300 font-medium ${
                        idx === 1
                          ? 'text-cyan-300 text-base font-bold scale-[1.02] pl-2 border-l-2 border-cyan-400'
                          : 'text-slate-400 hover:text-slate-200'
                      }`}
                    >
                      {l.text}
                    </p>
                  ))}
                </div>
              </div>

              {/* Station & Track Switcher */}
              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-3">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <Disc className="w-4 h-4 text-indigo-400" />
                  Audio Catalog & Presets
                </h3>
                <div className="space-y-2">
                  {TRACKS.map((t, idx) => (
                    <button
                      key={t.id}
                      onClick={() => {
                        setCurrentTrackIndex(idx);
                        setIsPlaying(true);
                        setCurrentTime(0);
                      }}
                      className={`w-full text-left p-3 rounded-2xl flex items-center justify-between transition-all ${
                        currentTrackIndex === idx
                          ? 'bg-cyan-500/20 border border-cyan-500/40'
                          : 'bg-white/5 border border-white/5 hover:bg-white/10'
                      }`}
                    >
                      <div className="flex items-center gap-3 truncate">
                        <img src={t.cover} className="w-10 h-10 rounded-xl object-cover" alt="" />
                        <div className="truncate">
                          <div className={`text-xs font-semibold truncate ${currentTrackIndex === idx ? 'text-cyan-300' : 'text-white'}`}>
                            {t.title}
                          </div>
                          <div className="text-[11px] text-slate-400 truncate">{t.artist}</div>
                        </div>
                      </div>
                      <span className="text-[10px] font-medium px-2 py-0.5 rounded-full bg-white/10 text-slate-300 shrink-0">
                        {t.badge}
                      </span>
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Tab 2: Audio DSP & PEQ Engine */}
        {activeTab === 'dsp' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
            <div className="lg:col-span-8 glass-panel rounded-3xl p-6 sm:p-8 flex flex-col gap-6">
              <div>
                <h2 className="text-xl font-bold text-white flex items-center gap-2">
                  <Sliders className="w-5 h-5 text-cyan-400" />
                  Parametric Equalizer & DSP Pipeline (`kinaavi_audio`)
                </h2>
                <p className="text-xs text-slate-400 mt-1">
                  Native C++ double-precision bi-quad filters running under JNI with zero latency.
                </p>
              </div>

              {/* Preset Selector */}
              <div className="flex flex-wrap gap-2">
                {[
                  'Harman Target (AutoEq)',
                  'Clarity & Vocal Lift',
                  'Deep Bass Euphoria',
                  'Audiophile Flat 0dB',
                  'Dolby Spatializer Bed'
                ].map((preset) => (
                  <button
                    key={preset}
                    onClick={() => setEqPreset(preset)}
                    className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold transition-all ${
                      eqPreset === preset
                        ? 'bg-cyan-500 text-white shadow-lg shadow-cyan-500/30'
                        : 'bg-white/5 text-slate-300 border border-white/10 hover:bg-white/10'
                    }`}
                  >
                    {preset}
                  </button>
                ))}
              </div>

              {/* EQ Frequency Sliders Graphic */}
              <div className="bg-black/30 rounded-2xl p-6 border border-white/5 flex flex-col gap-4">
                <div className="flex justify-between items-center text-xs text-slate-400 pb-2 border-b border-white/10">
                  <span>Sub-Bass</span>
                  <span>Midrange</span>
                  <span>Presence</span>
                  <span>Brilliance</span>
                </div>
                <div className="grid grid-cols-8 gap-2 sm:gap-4 h-48 items-end justify-items-center">
                  {[
                    { freq: '32Hz', gain: '+4.5dB', height: '75%' },
                    { freq: '64Hz', gain: '+3.0dB', height: '65%' },
                    { freq: '125Hz', gain: '+1.5dB', height: '55%' },
                    { freq: '500Hz', gain: '0.0dB', height: '50%' },
                    { freq: '1kHz', gain: '+1.0dB', height: '52%' },
                    { freq: '4kHz', gain: '+2.8dB', height: '62%' },
                    { freq: '8kHz', gain: '+3.5dB', height: '68%' },
                    { freq: '16kHz', gain: '+2.0dB', height: '58%' },
                  ].map((band, idx) => (
                    <div key={idx} className="flex flex-col items-center gap-2 h-full justify-end w-full">
                      <span className="text-[10px] font-mono text-cyan-300">{band.gain}</span>
                      <div className="w-3 sm:w-5 bg-slate-800 rounded-full h-full relative overflow-hidden flex flex-col justify-end">
                        <div
                          className="w-full bg-gradient-to-t from-cyan-500 to-indigo-400 rounded-full"
                          style={{ height: band.height }}
                        />
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">{band.freq}</span>
                    </div>
                  ))}
                </div>
              </div>

              {/* DSP Feature Toggles */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div className="p-4 rounded-2xl bg-white/5 border border-white/10 flex items-center justify-between">
                  <div>
                    <div className="text-sm font-bold text-white">EBU R128 Loudness Stage</div>
                    <div className="text-xs text-slate-400">Normalizes tracks to -14 LUFS without clipping</div>
                  </div>
                  <button
                    onClick={() => setLoudnessStage(!loudnessStage)}
                    className={`w-12 h-6 rounded-full transition-colors relative ${loudnessStage ? 'bg-cyan-500' : 'bg-slate-700'}`}
                  >
                    <div className={`w-4 h-4 rounded-full bg-white transition-transform ${loudnessStage ? 'translate-x-7' : 'translate-x-1'}`} />
                  </button>
                </div>

                <div className="p-4 rounded-2xl bg-white/5 border border-white/10 flex items-center justify-between">
                  <div>
                    <div className="text-sm font-bold text-white">Automix & Beat Tracking</div>
                    <div className="text-xs text-slate-400">ONNX Beat This! harmonic tempo transitions</div>
                  </div>
                  <button
                    onClick={() => setAutomixEnabled(!automixEnabled)}
                    className={`w-12 h-6 rounded-full transition-colors relative ${automixEnabled ? 'bg-cyan-500' : 'bg-slate-700'}`}
                  >
                    <div className={`w-4 h-4 rounded-full bg-white transition-transform ${automixEnabled ? 'translate-x-7' : 'translate-x-1'}`} />
                  </button>
                </div>
              </div>
            </div>

            {/* Right Column: Audio Hardware & DAC Spec */}
            <div className="lg:col-span-4 flex flex-col gap-6">
              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-4">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <ShieldCheck className="w-4 h-4 text-emerald-400" />
                  USB Bit-Perfect HAL Driver
                </h3>
                <p className="text-xs text-slate-300 leading-relaxed">
                  Direct hardware access over USB OTG bypassing the Android AudioFlinger 48kHz re-sampler.
                </p>

                <div className="space-y-2.5 pt-2 border-t border-white/10 text-xs">
                  <div className="flex justify-between text-slate-300">
                    <span className="text-slate-400">Driver Mode:</span>
                    <span className="font-mono text-emerald-300 font-semibold">:audio:decent-usb-audio-driver</span>
                  </div>
                  <div className="flex justify-between text-slate-300">
                    <span className="text-slate-400">Max Resolution:</span>
                    <span className="font-mono text-white">32-bit / 384 kHz PCM</span>
                  </div>
                  <div className="flex justify-between text-slate-300">
                    <span className="text-slate-400">DSD Pass-Through:</span>
                    <span className="font-mono text-cyan-300">DoP & Native DSD256</span>
                  </div>
                  <div className="flex justify-between text-slate-300">
                    <span className="text-slate-400">Codec Decimation:</span>
                    <span className="font-mono text-white">DsdDecimator.cpp (64x)</span>
                  </div>
                </div>

                <button
                  onClick={() => setBitPerfectDac(!bitPerfectDac)}
                  className="w-full py-2.5 rounded-xl bg-emerald-500/20 text-emerald-300 border border-emerald-500/30 font-semibold text-xs hover:bg-emerald-500/30 transition-all flex items-center justify-center gap-1.5"
                >
                  <Headphones className="w-4 h-4" />
                  {bitPerfectDac ? 'Lock DAC Exclusive Mode (Active)' : 'Enable Bit-Perfect Transport'}
                </button>
              </div>

              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-3">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <Waves className="w-4 h-4 text-purple-400" />
                  Dolby Atmos & Spatializer
                </h3>
                <p className="text-xs text-slate-300 leading-relaxed">
                  Vendored librempeg JNI with genuine E-AC-3 JOC and AC-4 decoding, rendering multi-channel object audio through Android's Spatializer API.
                </p>
                <div className="flex items-center justify-between pt-2 text-xs">
                  <span className="text-slate-400">Spatial Bed Status:</span>
                  <span className="text-purple-300 font-semibold font-mono">Binaural Render Active</span>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Tab 3: Prism Voice AI */}
        {activeTab === 'voice' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
            <div className="lg:col-span-7 glass-panel rounded-3xl p-6 sm:p-8 flex flex-col gap-6">
              <div>
                <div className="flex items-center gap-2">
                  <div className="p-2 rounded-xl bg-cyan-500/20 text-cyan-400">
                    <Sparkles className="w-5 h-5" />
                  </div>
                  <h2 className="text-xl font-bold text-white">Kinaavi Prism Voice AI</h2>
                </div>
                <p className="text-xs text-slate-400 mt-1.5">
                  Multilingual on-device assistant with 8 custom personalities and natural regional language commands.
                </p>
              </div>

              {/* Voice Visualizer Orb */}
              <div className="h-44 rounded-2xl bg-gradient-to-b from-cyan-950/40 to-slate-900/60 border border-white/10 flex flex-col items-center justify-center relative overflow-hidden">
                <div className={`w-24 h-24 rounded-full bg-gradient-to-tr from-cyan-500 via-indigo-500 to-fuchsia-500 flex items-center justify-center transition-transform duration-500 ${isVoiceListening ? 'scale-125 glow-cyan animate-pulse' : 'scale-100'}`}>
                  <Mic className="w-10 h-10 text-white" />
                </div>
                <div className="mt-3 text-xs font-semibold text-cyan-300">
                  {isVoiceListening ? 'Listening & processing intent...' : 'Tap any sample command below to simulate'}
                </div>
              </div>

              {/* Command Transcript */}
              <div className="p-4 rounded-2xl bg-white/5 border border-white/10">
                <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold mb-1">Live Transcript</div>
                <div className="text-sm text-cyan-200 font-mono italic">{voiceTranscript}</div>
              </div>

              {/* Voice Command Chips */}
              <div className="flex flex-col gap-2">
                <div className="text-xs font-semibold text-slate-300">Popular Regional & UI Voice Triggers:</div>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {[
                    "Hey Kinaavi, play Suryan FM Live",
                    "Kinaavi, enable Bit-Perfect DAC mode",
                    "Hey Kinaavi, switch theme to Neon Violet",
                    "Enakku Ilaiyaraaja hits FLAC podu",
                    "Set Equalizer to Harman Target curve",
                    "Hey Kinaavi, boost loudness by 3 dB"
                  ].map((cmd, idx) => (
                    <button
                      key={idx}
                      onClick={() => handleTriggerVoice(cmd)}
                      className="text-left p-3 rounded-xl bg-white/5 hover:bg-white/10 border border-white/5 text-xs text-slate-200 flex items-center justify-between transition-colors group"
                    >
                      <span className="truncate">{cmd}</span>
                      <ChevronRight className="w-3.5 h-3.5 text-slate-400 group-hover:text-cyan-400 shrink-0" />
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {/* Right Column: Voice AI Personalities */}
            <div className="lg:col-span-5 flex flex-col gap-6">
              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-4">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <Mic className="w-4 h-4 text-cyan-400" />
                  Voice AI Personality
                </h3>
                <div className="grid grid-cols-2 gap-2">
                  {['Prism Crystal', 'Nyx Midnight', 'Aria Classic', 'Zen Acoustic'].map((p) => (
                    <button
                      key={p}
                      onClick={() => setVoicePersonality(p)}
                      className={`p-3 rounded-xl text-xs font-semibold text-center border transition-all ${
                        voicePersonality === p
                          ? 'bg-cyan-500/20 text-cyan-300 border-cyan-500/40 shadow-md'
                          : 'bg-white/5 text-slate-400 border-white/5 hover:bg-white/10'
                      }`}
                    >
                      {p}
                    </button>
                  ))}
                </div>

                <div className="pt-2 border-t border-white/10">
                  <div className="text-xs font-semibold text-slate-300 mb-2">Supported Dialects:</div>
                  <div className="flex flex-wrap gap-1.5">
                    {['Tamil', 'Tanglish', 'Hindi', 'Telugu', 'Malayalam', 'Kannada', 'English (UK/US)'].map((l) => (
                      <span key={l} className="px-2.5 py-1 rounded-lg bg-white/5 text-[11px] text-slate-300 border border-white/10">
                        {l}
                      </span>
                    ))}
                  </div>
                </div>
              </div>

              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-3">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <ShieldCheck className="w-4 h-4 text-emerald-400" />
                  Battery-Safe Hotword Engine
                </h3>
                <p className="text-xs text-slate-300 leading-relaxed">
                  Operates using lightweight local audio wake buffers with zero persistent battery drain when the screen is idle.
                </p>
              </div>
            </div>
          </div>
        )}

        {/* Tab 4: Live FM Radio & Podcasts */}
        {activeTab === 'radio' && (
          <div className="glass-panel rounded-3xl p-6 sm:p-8 flex flex-col gap-6">
            <div>
              <h2 className="text-xl font-bold text-white flex items-center gap-2">
                <Radio className="w-5 h-5 text-amber-400" />
                Live FM Radio & Station Directory
              </h2>
              <p className="text-xs text-slate-400 mt-1">
                Powered by Radio Browser integration: Tamil Nadu FM, All-India FM, and International lossless stations.
              </p>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
              {[
                { name: "Suryan FM 93.5", location: "Chennai, TN", freq: "93.5 MHz", genre: "Kollywood & Pop", logo: "📻" },
                { name: "Radio Mirchi 98.3", location: "Chennai, TN", freq: "98.3 MHz", genre: "Superhits Live", logo: "⚡" },
                { name: "Hello FM 106.4", location: "Coimbatore, TN", freq: "106.4 MHz", genre: "Melodies & News", logo: "🎙️" },
                { name: "AIR Vividh Bharati", location: "National", freq: "All-India", genre: "Classic Retro", logo: "🇮🇳" },
                { name: "Radio City Tamil", location: "Bangalore", freq: "Digital Web", genre: "Acoustic Hits", logo: "🎵" },
                { name: "Linn Jazz Lossless", location: "Glasgow, UK", freq: "FLAC Stream", genre: "Audiophile Jazz", logo: "🎷" },
              ].map((station, i) => (
                <div
                  key={i}
                  className="p-4 rounded-2xl bg-white/5 border border-white/10 hover:border-cyan-500/40 hover:bg-white/10 transition-all flex items-center justify-between group"
                >
                  <div className="flex items-center gap-3">
                    <div className="w-12 h-12 rounded-xl bg-white/10 flex items-center justify-center text-2xl">
                      {station.logo}
                    </div>
                    <div>
                      <div className="text-sm font-bold text-white group-hover:text-cyan-300 transition-colors">
                        {station.name}
                      </div>
                      <div className="text-[11px] text-slate-400">{station.location} &bull; {station.freq}</div>
                      <span className="text-[10px] text-cyan-400 font-medium">{station.genre}</span>
                    </div>
                  </div>
                  <button
                    onClick={() => {
                      setCurrentTrackIndex(2);
                      setIsPlaying(true);
                      setActiveTab('player');
                    }}
                    className="p-2.5 rounded-xl bg-cyan-500/20 text-cyan-300 hover:bg-cyan-500 hover:text-white transition-all"
                  >
                    <Play className="w-4 h-4 fill-current" />
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* Tab 5: Tech Stack & AI Rules */}
        {activeTab === 'tech' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
            <div className="lg:col-span-7 glass-panel rounded-3xl p-6 sm:p-8 flex flex-col gap-6">
              <div>
                <div className="flex items-center gap-2">
                  <div className="p-2 rounded-xl bg-cyan-500/20 text-cyan-400">
                    <Cpu className="w-5 h-5" />
                  </div>
                  <h2 className="text-xl font-bold text-white">Kinaavi Architecture & Rules</h2>
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  Engineered according to the persistent guidelines defined in <code className="text-cyan-300">AI_RULES.md</code>.
                </p>
              </div>

              <div className="space-y-4">
                <div className="p-4 rounded-2xl bg-white/5 border border-white/10">
                  <h3 className="text-sm font-bold text-cyan-300 mb-1">1. Multi-Module Hierarchy</h3>
                  <p className="text-xs text-slate-300 leading-relaxed">
                    <code className="text-white font-mono">:shared</code> provides pure data models, lyrics engines, and playback timeline math.
                    <code className="text-white font-mono"> :sharedUi</code> shares Compose components.
                    <code className="text-white font-mono"> :app</code> compiles the Android phone app, and
                    <code className="text-white font-mono"> :tv</code> compiles the Android TV Leanback interface.
                  </p>
                </div>

                <div className="p-4 rounded-2xl bg-white/5 border border-white/10">
                  <h3 className="text-sm font-bold text-cyan-300 mb-1">2. Native C++ DSP Core</h3>
                  <p className="text-xs text-slate-300 leading-relaxed">
                    Custom CMake 3.22 targets (<code className="text-white font-mono">kinaavi_audio</code>, <code className="text-white font-mono">kinaavi_dsd</code>, <code className="text-white font-mono">kinaavi_exclusive</code>) bridge via JNI directly into Media3's audio pipeline.
                  </p>
                </div>

                <div className="p-4 rounded-2xl bg-white/5 border border-white/10">
                  <h3 className="text-sm font-bold text-cyan-300 mb-1">3. Strict Library Directives</h3>
                  <ul className="text-xs text-slate-300 space-y-1.5 list-disc list-inside">
                    <li><strong className="text-white">Networking:</strong> Ktor Client 3.5.2 + <code className="text-cyan-300 font-mono">kotlinx.serialization</code> only (no Retrofit, Gson, or Jackson).</li>
                    <li><strong className="text-white">Media:</strong> AndroidX Media3 / ExoPlayer 1.11.0 with vendored FFmpeg decoders.</li>
                    <li><strong className="text-white">Images:</strong> Coil 3 (<code className="text-cyan-300 font-mono">coil-compose</code>, <code className="text-cyan-300 font-mono">coil-svg</code>) and AndroidX Palette.</li>
                    <li><strong className="text-white">Storage:</strong> DataStore Preferences for settings; EncryptedSharedPreferences for tokens.</li>
                  </ul>
                </div>
              </div>
            </div>

            {/* Right Column: Platform Targets */}
            <div className="lg:col-span-5 flex flex-col gap-6">
              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-4">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <Smartphone className="w-4 h-4 text-cyan-400" />
                  Target Platforms & APK Releases
                </h3>
                <div className="space-y-3">
                  <div className="p-3.5 rounded-2xl bg-white/5 border border-white/10 flex items-center justify-between">
                    <div>
                      <div className="text-xs font-bold text-white">Android Phone & Tablet</div>
                      <div className="text-[11px] text-slate-400">Target SDK 36 (Min SDK 26)</div>
                    </div>
                    <span className="text-[10px] font-mono px-2 py-1 rounded-md bg-cyan-500/20 text-cyan-300">
                      app-prod-release.apk
                    </span>
                  </div>

                  <div className="p-3.5 rounded-2xl bg-white/5 border border-white/10 flex items-center justify-between">
                    <div>
                      <div className="text-xs font-bold text-white">Android TV (Leanback)</div>
                      <div className="text-[11px] text-slate-400">Compose for TV & D-pad Nav</div>
                    </div>
                    <span className="text-[10px] font-mono px-2 py-1 rounded-md bg-purple-500/20 text-purple-300">
                      KinaaviTV-0.5.5-release.apk
                    </span>
                  </div>
                </div>
              </div>

              <div className="glass-panel rounded-3xl p-6 flex flex-col gap-3">
                <h3 className="text-sm font-bold text-white flex items-center gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                  Clean Play-Protect Guarantee
                </h3>
                <p className="text-xs text-slate-300 leading-relaxed">
                  Release builds are fully R8 optimized and stripped of unnecessary install permissions to ensure seamless sideloading.
                </p>
              </div>
            </div>
          </div>
        )}

      </main>

      {/* Persistent Bottom Floating Pill Player (when in non-player tabs) */}
      {activeTab !== 'player' && (
        <div className="sticky bottom-4 z-40 max-w-4xl w-[92%] mx-auto glass-panel rounded-full p-2.5 px-4 shadow-2xl border border-white/15 flex items-center justify-between">
          <div className="flex items-center gap-3 truncate" onClick={() => setActiveTab('player')}>
            <img src={track.cover} className="w-10 h-10 rounded-full object-cover shrink-0" alt="" />
            <div className="truncate cursor-pointer">
              <div className="text-xs font-bold text-white truncate">{track.title}</div>
              <div className="text-[10px] text-slate-400 truncate">{track.artist} &bull; {track.format}</div>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <button
              onClick={() => setIsPlaying(!isPlaying)}
              className="p-2.5 rounded-full bg-cyan-500 text-white shadow-md hover:scale-105"
            >
              {isPlaying ? <Pause className="w-4 h-4 fill-white" /> : <Play className="w-4 h-4 fill-white ml-0.5" />}
            </button>
            <button
              onClick={() => setActiveTab('player')}
              className="text-xs font-semibold px-3 py-1.5 rounded-full bg-white/10 hover:bg-white/20 text-slate-200"
            >
              Expand
            </button>
          </div>
        </div>
      )}

      {/* Footer */}
      <footer className="mt-auto py-6 text-center text-xs text-slate-500 border-t border-white/5">
        <p>Kinaavi &bull; Independent Audiophile Streaming & Player &bull; GPL-3.0 License</p>
      </footer>
    </div>
  );
}
