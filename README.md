<div align="center">
  <img src="assets/logo.svg" width="116" height="116" alt="TrebleWave Logo" />
  <h1>TrebleWave</h1>
  <p>A fast, lightweight, native Android YouTube Music client built with <b>Kotlin</b>, <b>Jetpack Compose (Material 3)</b>, <b>AndroidX Media3</b>, and <b>Room</b>.</p>

  <p>
    <a href="https://github.com/amilqarayev41/TrebleWave/releases/latest">
      <img src="https://img.shields.io/github/v/release/amilqarayev41/TrebleWave?style=for-the-badge&logo=github&label=Release&color=1f6feb" alt="Latest Release" />
    </a>
    <a href="https://github.com/amilqarayev41/TrebleWave/releases/latest">
      <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.0" />
    <img src="https://img.shields.io/badge/Material%203-Expressive-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3" />
  </p>

  <p>
    <a href="https://github.com/amilqarayev41/TrebleWave/releases/latest"><b>Download Latest APK</b></a>
    &nbsp;•&nbsp;
    <a href="#features">Features</a>
    &nbsp;•&nbsp;
    <a href="#project-architecture">Architecture</a>
    &nbsp;•&nbsp;
    <a href="#building-from-source">Build from Source</a>
  </p>
</div>

---

## Download & Updates

1. Download the latest APK from the [**Releases**](https://github.com/amilqarayev41/TrebleWave/releases/latest) page and install it on your Android device (Android 8.0 / API 26 or higher).
2. **Automatic In-App Updates**: Once installed, TrebleWave automatically checks GitHub Releases on startup and notifies you whenever a newer public version is available — complete with a changelog and one-tap in-app download & install.

---

## Features

### Streaming, Podcasts & Audio Engine
- **Ad-Free Audio Streaming & Background Playback**: Resolves high-bitrate adaptive audio streams (`Opus` / `AAC`) on demand via Media3 `ResolvingDataSource`, with separate quality preferences for **Wi-Fi**, **Mobile Data**, and **Offline Downloads**.
- **Podcasts Support**: Browse podcasts on Home and Search, open full podcast show episode lists, and enjoy automatic **-10s Replay** and **+30s Forward** controls on Now Playing.
- **Automatic Content-Gate Confirmation**: Seamlessly resolves age-restricted and sensitive-content tracks without interrupting playback.
- **Distortion-Free 10-Band Equalizer & Spatial Audio**: Built-in 10-band ISO equalizer with curated presets and automatic dynamic anti-clipping headroom protection, plus a toggleable **Spatial Audio** engine combining Android 13+ native spatialization support with a real-time binaural/HRTF 3D soundstage DSP processor (`SpatialAudioProcessor`).
- **Audio Controls & Routing**: Gapless playback, volume normalization, skip silence, Bluetooth auto-resume, live audio output device switcher, sleep timer, and optional **Stop playback on app close** toggle.

### Spotify Transfer, YouTube Music Sync & Local Files
- **Spotify Playlist Transfer**: Import public playlists instantly by pasting a Spotify link (no login required), or connect your Spotify account in-app to browse and transfer individual playlists, **Liked Songs**, or **Transfer all** playlists in one tap directly into your TrebleWave & YouTube Music library with live matching progress.
- **Google Sign-In & Two-Way Sync**: Built-in WebView Google Sign-In with automatic `SAPISIDHASH` authentication.
- **Listening History Sync**: Tracks played in TrebleWave sync directly to your YouTube Music listening history.
- **Full Library Management**: Syncs **Liked Songs**, **Playlists**, **Saved Albums**, and **Subscribed Artists** — including remote like/unlike sync, playlist creation, track adding/removing, and **Pinning up to 5 playlists** in both Playlists and Downloads.
- **Full Playlist Editor**: Edit playlist **name**, **description**, and set a custom **cover image** directly from your gallery.
- **Offline Downloads & Lyrics**: Download individual tracks, full albums, or playlists (with **Download over Wi-Fi only** enabled by default), saving **1080p HD cover art** and **synced/plain lyrics** offline.
- **Local Audio Files**: Scan and play music stored locally on your device with customizable **multi-folder directory selection** (internal storage & SD cards) and an optional **Hide tracks under 30 seconds** toggle (off by default).

### Now Playing, Search & Discovery
  - **Unified 1:1 Morphing Player Surface**:
  - Single `ExpandablePlayerContainer` driven by `AnchoredDraggableState` that morphs 1:1 with your finger between the slim floating pill mini-player (`0.75×` nav bar height, borderless Play/Pause, horizontal swipe **track-name peek** for prev/next songs) and full-screen Now Playing, complete with a **single shared morphing album cover**, two-stage control crossfades, coordinated floating bottom navigation bar slide, strict axis-locked gestures, and borderless sculptural transport controls.
  - **Animated Cover Art** (toggleable in Settings): Automatically resolves and plays smooth muted looping motion cover art over the HD cover on Now Playing when available, seamlessly falling back to crisp static 1080p artwork.
  - Blurred HD cover backdrop or ambient gradient with edge-to-edge or rounded-square cover options keeping metadata and controls identically aligned in both modes.
  - **Horizontal swipe artwork peek** on Now Playing and **track-name peek** on the mini-player to preview and switch between previous/next songs in the queue.
  - Tap the **song title** to open its album, or tap any individual **artist name** (even on multi-artist collaborations) to jump straight to that artist.
  - **Locked 60/120fps Native Syllable-Synced & Background Vocal Lyrics**: `Auto` automatically checks all 12 supported providers (**LyricsPlus**, **BetterLyrics**, **BiniLyrics**, **lrc.red**, **LRCLIB**, **SimpMusic**, **NetEase**, **Musixmatch**, **YouTube Music**, **KuGou**, **Genius**, **LyricFind**) for authentic syllable-synced lyrics first and falls back cleanly to line-synced lyrics (never synthesizing fake syllable timings). Supports **simultaneous background vocals / ad-libs** and overlapping lines rendered together at 60/120fps via isolated vsync draw-phase sweeps with soft feathered gradients and zero per-frame recompositions.
  - Drag-to-reorder **Up Next** queue with remembered Shuffle, smart Repeat, Autoplay radio, and **Related** tracks.
- **Deep Search & Discovery**:
  - Dedicated filters for **Songs**, **Videos**, **Albums**, **Artists**, **Community playlists**, **Featured playlists**, and **Podcasts**, with deep pagination and alternate album editions (Deluxe, Refill, etc.) surfaced directly in results.
  - Dedicated **Artist Pages** with Top Songs, expandable full Discography (**Albums**, **Singles & EPs**), and **Fans also like**.
  - Personalized **Home** feed with mood filters, snap-scrollable **Recents**, **New releases**, **Top picks**, **Favourite artists**, **Podcasts**, and **Mixes**.

### Home Screen Widgets, Liquid Glass & High-Refresh-Rate Design
- **Liquid Glass UI/UX** (toggleable in Settings): Real-time AGSL optical glass surfaces (`RuntimeShader` + GPU `GraphicsLayer` live backdrop capture) with convex meniscus edge refraction, prismatic RGB dispersion, vibrant color bleed, directional specular bevel lighting, and an interactive magnifying lens droplet on the floating bottom navigation bar (supporting both tap and 1:1 horizontal drag scrubbing).
- **Native 60/120Hz High-Refresh-Rate Fluidity**: Automatically selects the display's highest supported refresh rate mode (`90/120/144Hz`), eliminates collapsed-player playback tick recompositions during scrolling, and uses an expanded LRU bitmap cache for smooth scrolling even with dense libraries.
- **3 Native Home Screen Widgets**:
  - **4×1** full-pill controller with rounded-square HD artwork and Material Symbols Rounded controls.
  - **2×2** full-cover square card with subtle bottom scrim and play/pause control.
  - **4×2** wide full-cover card with metadata and full transport controls.
- **Material Design 3 & Personalization**:
  - **Material You** wallpaper dynamic colors plus **8 curated themes** (including **Pure Black OLED**) across System, Dark, and Light modes.
  - Official **Material Symbols Rounded** icons, transparent edge-to-edge status bar, and **9 languages** supported.
  - Unified **Cache Size Limit** slider (`256 MB` to `10 GB` & `Unlimited`) and JSON settings/playlist backup export & restore.
  - Android system integration for opening `music.youtube.com` / `youtube.com` / `youtu.be` links and local audio files directly in TrebleWave.

---

## Project Architecture

- **[`app/`](app/README.md)**: Single-module Android application (`com.amil.treblewave`) following MVVM + Clean Repository architecture with a lightweight manual DI container (`AppContainer`).
  - `data/spotify/` — Spotify playlist transfer & WebPlayer session integration (`SpotifyAuthManager`, `SpotifyClient`, `SpotifyTransferManager` with **Transfer all**, and `TrackMatcher`).
  - `data/auth/` — Session cookie management and `SAPISIDHASH` header generation (`AuthManager`).
  - `data/remote/` — InnerTube API client (`InnerTubeClient`), JSON/TTML/LyricsPlus syllable & background-vocal lyrics parser (`InnerTubeParser`), multi-profile audio `StreamResolver`, 12-provider `LyricsFetcher` (**LyricsPlus**, **BetterLyrics**, **BiniLyrics**, **lrc.red**, LRCLIB, SimpMusic, NetEase YRC, Musixmatch RichSync, YouTube Music, KuGou, Genius, LyricFind), and cached `AnimatedCoverFetcher`.
  - `data/local/` — Room database (`YtmDatabase`), DAOs (`TrackDao`, `PlaylistDao`, `ArtistDao`), `HomeFeedCache`, `OfflineLyricsStore` (with syllable & background vocal timings persistence), and configurable `LocalAudioScanner`.
  - `data/preferences/` — `AppPreferences` persisting user settings (including `liquidGlassEnabled`, `animatedCoverArtEnabled`, and `spatialAudioEnabled`), local folder filters, pinned playlists, remembered shuffle, and JSON backup import/export.
  - `data/repository/` — `MusicRepository` and `DownloadRepository`.
  - `data/update/` — Automatic GitHub Releases updater (`AppUpdateManager`).
  - `media/` — `PlaybackService`, `TenBandEqualizerAudioProcessor`, `SpatialAudioProcessor`, `OfflineDownloadService`, `ArtworkLoader`, `DownloadUtil`, and `PlayerConnection`.
  - `widget/` — Native Android Home Screen Widgets (`4×1`, `2×2`, `4×2`).
  - `ui/` — Jetpack Compose Material 3 & optical AGSL `LiquidGlass` UI (`HomeScreen`, `SearchScreen`, `LibraryScreen`, `HistoryScreen`, `ProfileSettingsScreen`, `SpotifyTransferScreen`, `EqualizerScreen`, `AuthScreen`), unified morphing player (`ExpandablePlayerContainer`) with `AnimatedCoverVideo`, 60/120fps draw-phase `SyllableLyricsView` with simultaneous background vocals, Now Playing sub-panels (`NowPlayingSheet`), shared components (`AlbumDetailPage`, `ArtistDetailPage`, `TrackListItem`, `UpdateAvailableDialog`), `MaterialSymbolsRounded` icons, and 9-language localization (`AppStrings`).
- **[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)**: GitHub Actions CI workflow building the APK with JDK 17 and Gradle 8.9.

---

## Building from Source

```bash
./gradlew assembleDebug
```

The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
