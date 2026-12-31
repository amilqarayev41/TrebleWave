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
    <a href="#screenshots">Screenshots</a>
    &nbsp;•&nbsp;
    <a href="#features">Features</a>
    &nbsp;•&nbsp;
    <a href="#project-architecture">Architecture</a>
    &nbsp;•&nbsp;
    <a href="#credits--open-source-licenses">Credits</a>
    &nbsp;•&nbsp;
    <a href="#building-from-source">Build from Source</a>
  </p>
</div>

<br />

<div id="screenshots" align="center">
  <a href="assets/screenshots/01-now-playing.png"><img src="assets/screenshots/01-now-playing.png" width="23.5%" alt="TrebleWave Now Playing" /></a>&nbsp;
  <a href="assets/screenshots/02-synced-lyrics.png"><img src="assets/screenshots/02-synced-lyrics.png" width="23.5%" alt="TrebleWave Synced Lyrics" /></a>&nbsp;
  <a href="assets/screenshots/03-home.png"><img src="assets/screenshots/03-home.png" width="23.5%" alt="TrebleWave Home" /></a>&nbsp;
  <a href="assets/screenshots/04-charts.png"><img src="assets/screenshots/04-charts.png" width="23.5%" alt="TrebleWave Global Charts & Playlists" /></a>
</div>

---

## Download & Updates

1. Download the latest APK from the [**Releases**](https://github.com/amilqarayev41/TrebleWave/releases/latest) page and install it on your Android device (Android 8.0 / API 26 or higher).
2. **Automatic In-App Updates**: Once installed, TrebleWave automatically checks GitHub Releases on startup and notifies you whenever a newer public version is available — complete with a changelog and one-tap in-app download & install.

---

## Features

### Streaming, Podcasts & Audio Engine
- **Ad-Free Audio Streaming & Background Playback**: Resolves high-bitrate adaptive audio streams (`Opus` / `AAC`) on demand via Media3 `ResolvingDataSource`, with separate quality preferences for **Wi-Fi**, **Mobile Data**, and **Offline Downloads**.
- **Graphic & Parametric Equalizer**: Built-in Media3 biquad DSP engine supporting both a **10-band Graphic EQ** (ISO octave bands with curated presets) and a full manual **Parametric EQ** (`Peaking`, `Low Shelf`, `High Shelf`, `Low Pass`, `High Pass` with live draggable frequency-response curve, adjustable Q, manual preamp `-24 dB` to `+24 dB`, optional **Auto-Preamp** headroom guard, and a smooth soft-clipping limiter).
- **Crossfade, A–B Loop & Playback Controls**: Configurable **Crossfade** (`Off` to `15s`), **A–B Loop** section repeat, **Mono Audio**, gapless playback, volume normalization, skip silence, Bluetooth auto-resume, live audio output device switcher, **Smart Sleep Timer** (presets, *End of current track*, custom minutes/seconds, and smooth fade-out), configurable **Play Next** queue order (FIFO / LIFO), and optional **Stop playback on app close**.
- **Podcasts Support**: Browse podcasts on Home and Search, open full show episode lists, and enjoy automatic **-10s Replay** and **+30s Forward** controls on Now Playing.
- **Automatic Content-Gate Confirmation**: Seamlessly resolves age-restricted and sensitive-content tracks without interrupting playback.
- **System Music Player & Intents**: Registered as a native Android system music player (`APP_MUSIC`, `ACTION_MUSIC_PLAYER`, `MEDIA_PLAY_FROM_SEARCH`, and local audio `ACTION_VIEW`) — supports voice/system playback queries, local audio files, and `music.youtube.com` / `youtube.com` / `youtu.be` links.

### Now Playing, Lyrics & Sharing
- **Unified 1:1 Morphing Player Surface**:
  - Single `ExpandablePlayerContainer` driven by `AnchoredDraggableState` that morphs 1:1 with your finger between the floating pill mini-player and full-screen Now Playing, complete with a **single shared morphing album cover**, GPU-scaled infinite-loop marquee titles & artists, horizontal swipe **artwork peek** / **track-name peek**, and synchronized floating bottom navigation transitions.
  - **Animated Cover Art & 4:3 Full-Screen Covers** (toggleable in Settings): Automatically resolves and plays smooth muted looping motion cover art across editions on Now Playing and Album pages, with an optional **4:3 cover art** mode for tall static covers when full-screen art is enabled.
  - Tap the **song title** to open its album, or tap any individual **artist name** (on both Now Playing and multi-artist Album headers) to jump straight to that artist.
  - **Song Info Sheet**: View album, release date, stream count, likes, artists, composition/lyrics credits, and production/engineering credits from any track menu.
- **Locked 60/120fps Syllable-Synced & Background Vocal Lyrics**:
  - Prioritizes **syllable-synced → line-synced → static** across 12 configurable & reorderable providers (**LyricsPlus**, **BetterLyrics**, **BiniLyrics**, **lrc.red**, **LRCLIB**, **SimpMusic**, **NetEase**, **Musixmatch**, **YouTube Music**, **KuGou**, **Genius**, **LyricFind**).
  - Supports **independent secondary/background vocals** driven strictly by their own timestamps with smooth height-collapsing transitions, **per-track Lyrics Offset** (`-5.0s` to `+5.0s`), tap-to-seek, persistent auto-hiding playback controls, and toggleable Now Playing **Lyrics Preview**.
- **9:16 Story Share Cards (Lyrics, Songs, Albums, Artists & Stats)**:
  - Select up to **5 lyric lines**, share any **Song**, **Album**, or **Artist**, or share your **Listening Stats** (*Summary*, *Top Songs*, *Top Albums*, *Top Artists*, *Top Genres*) as high-resolution `1080 × 1920` frosted-glass Story cards directly to **Instagram Stories**, system share, or Gallery.
- **Persistent Drag-to-Reorder Queue**: Swipe left or right to remove tracks, long-press for track actions, drag smoothly to reorder, and automatically restore your full playback queue and position across restarts.

### Artist Pages, Discovery & Listening Stats
- **Artist Logos & Looping Artist Video**: Displays official transparent artist wordmarks (resolving automatically via **Official Media → Fanart.tv / TheAudioDB → Wikimedia Commons**) and official looping motion hero videos on Artist pages, paired with smoothly blended adaptive page backdrops.
- **Rich Artist & Collection Pages**: Dedicated Artist pages with snap-scrolling Top Songs, full expandable Discography (**Albums**, **Singles & EPs**, **Featured on**), **Fans also like**, and bottom About/stats card — plus adaptive artwork-tinted Album and Playlist pages with **Playlist Suggestions**, **Private / Unlisted / Public** playlist creation, and multi-playlist adding.
- **Hidden Listening Stats**: Tap the TrebleWave icon or title on the Home screen to explore all-time listening duration, Top 5 Songs, Top 5 Albums, Top 5 Artists (with real artist portraits), and Top 5 Genres.
- **Deep Search & Customizable Home**: Filtered Search (**Songs**, **Videos**, **Albums**, **Artists**, **Community playlists**, **Featured playlists**, **Podcasts**) with horizontal song swipes and Liquid Glass suggestions, plus a pull-to-refresh Home feed with mood filters, toggleable/reorderable sections, snap-scrolling **Recents**, **New releases**, **Top picks**, **Favourite artists**, **Podcasts**, and **Mixes**.

### Sync, Spotify Transfer & Local Files
- **Multi-Account Google Sign-In, Custom Avatars & Two-Way Sync**: Built-in WebView Google Sign-In with automatic `SAPISIDHASH` authentication, multi-account switcher, custom profile picture override (Gallery, Camera, or Google Photo per account), YouTube Music listening history sync, and full library sync (**Liked Songs**, **Playlists**, **Saved Albums**, **Subscribed Artists**, and **Pinning up to 5 playlists**).
- **Spotify Playlist Transfer**: Import public Spotify playlists by link (no login required) or connect your Spotify account to transfer individual playlists, **Liked Songs**, or **Transfer all** playlists in one tap.
- **Reliable Offline Downloads**: Chunked byte-range audio downloader with automatic resume/retry, automatic downloads for newly added tracks in downloaded playlists, **Download over Wi-Fi only**, persistent artwork caching, and offline 1080p artwork & synced lyrics.
- **Local Audio Files & Playlists**: Scan device audio with customizable multi-folder directory selection, optional **Hide tracks under 30 seconds**, and standalone local playlists.
- **Smart Library Organization**: Reorderable & toggleable Library filters, remembered List/Grid view across Playlists/Albums/Artists (including Downloads & Local Files), remembered per-tab sort order & direction, and remembered Playlist track sort order.

### Liquid Glass Design, Widgets & Personalization
- **System / Dark (AMOLED) / Light Themes + Inter Typography + Phosphor Icons**: Crisp Pure Black (`#000000`) AMOLED Dark mode, high-contrast Light mode, the **Inter** typeface, and uniform-weight **Phosphor Icons** across the entire app, notifications, and widgets.
- **Liquid Glass & Progressive Blur** (optional, toggleable in Settings): Powered by [**AndroidLiquidGlass**](https://github.com/Kyant0/AndroidLiquidGlass) (`:backdrop` module) for real-time optical refraction, specular rim highlights, interactive draggable navigation bar pill, Liquid Glass switches, and progressive top-bar blur.
- **3 Native Home Screen Widgets**: Rounded **4×1** pill (with concentric circular artwork), **2×2** square cover card, and **4×2** wide card featuring optically balanced Phosphor media controls.
- **High-Refresh-Rate Fluidity, Searchable Settings, 15 Languages & Backups**: Automatic `90/120/144Hz` refresh rate support, built-in **Settings Search**, full localization across **15 languages** (English, Turkish, Azerbaijani, German, Spanish, French, Japanese, Chinese, Hindi, Portuguese, Bengali, Indonesian, Russian, Vietnamese, Korean), unified **Cache Size Limit** (`256 MB` – `10 GB` & `Unlimited`), and JSON settings/playlist backup export & restore.

---

## Project Architecture

- **[`app/`](app/README.md)**: Main Android application (`com.amil.treblewave`) following MVVM + Clean Repository architecture with a lightweight manual DI container (`AppContainer`).
  - `data/auth/` — Multi-account Google cookie management and `SAPISIDHASH` header generation (`AuthManager`).
  - `data/spotify/` — Spotify playlist transfer & WebPlayer integration (`SpotifyAuthManager`, `SpotifyClient`, `SpotifyTransferManager`, `TrackMatcher`).
  - `data/remote/` — InnerTube API client (`InnerTubeClient`), JSON/TTML/LyricsPlus parser (`InnerTubeParser`), `StreamResolver`, 12-provider `LyricsFetcher`, `AnimatedCoverFetcher`, and multi-source `ArtistMediaFetcher`.
  - `data/local/` — Room database (`YtmDatabase`), DAOs (`TrackDao`, `PlaylistDao`, `ArtistDao`, `ListeningStatsDao`), `HomeFeedCache`, `OfflineLyricsStore`, and `LocalAudioScanner`.
  - `data/preferences/` — `AppPreferences` persisting playback, DSP/EQ, appearance, Home/Library section order, lyrics sources, per-track lyrics offsets, per-tab Library views/sorts, session queue, custom profile avatars, and JSON backup import/export.
  - `data/repository/` — `MusicRepository`, `DownloadRepository`, and `ListeningStatsRepository`.
  - `data/update/` — Automatic GitHub Releases updater (`AppUpdateManager`).
  - `media/` — `PlaybackService`, `TenBandEqualizerAudioProcessor` (Graphic + Parametric biquad DSP, auto-preamp, soft limiter, mono downmix), `OfflineDownloadService`, `ArtworkLoader`, `DownloadUtil`, and `PlayerConnection`.
  - `widget/` — Native Android Home Screen Widgets (`4×1`, `2×2`, `4×2`).
  - `ui/` — Jetpack Compose Material 3 & Liquid Glass UI (`HomeScreen`, `SearchScreen`, `LibraryScreen`, `HistoryScreen`, `ProfileSettingsScreen`, `ListeningStatsScreen`, `SpotifyTransferScreen`, `EqualizerScreen`, `AuthScreen`), `ExpandablePlayerContainer`, `AnimatedCoverVideo`, 60/120fps `SyllableLyricsView`, 9:16 Share Cards (`LyricsShareCard`, `SongShareCard`, `AlbumShareCard`, `ArtistShareCard`, `ListeningStatsShareCard`), `AlbumDetailPage`, `ArtistDetailPage`, Phosphor `MaterialSymbolsRounded` icons, and 15-language `AppStrings`.
- **[`backdrop/`](backdrop/)**: Local Compose backdrop & optical Liquid Glass rendering module adapted from [**Kyant0/AndroidLiquidGlass**](https://github.com/Kyant0/AndroidLiquidGlass).
- **[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)**: GitHub Actions CI workflow building the APK with JDK 17 and Gradle 8.9.

---

## Credits & Open-Source Licenses

TrebleWave builds upon and gratefully acknowledges the following open-source projects:

- [**AndroidLiquidGlass**](https://github.com/Kyant0/AndroidLiquidGlass) by [**Kyant0**](https://github.com/Kyant0) — Optical Liquid Glass backdrop, lens refraction, highlights, and interactive liquid controls (located in [`backdrop/`](backdrop/)). Licensed under the [**Apache License 2.0**](backdrop/LICENSE).
- [**Phosphor Icons**](https://phosphoricons.com) ([`phosphor-icons/core`](https://github.com/phosphor-icons/core)) — Clean, uniform iconography used across the app, notifications, and widgets. Licensed under the **MIT License**.
- [**Inter**](https://rsms.me/inter/) by **Rasmus Andersson** — Primary UI and lyrics typeface. Licensed under the **SIL Open Font License 1.1**.
- [**AndroidX Media3**](https://github.com/androidx/media), [**Jetpack Compose**](https://developer.android.com/compose), [**Room**](https://developer.android.com/training/data-storage/room), [**OkHttp**](https://square.github.io/okhttp/), and [**Kotlin**](https://kotlinlang.org/) — Licensed under the **Apache License 2.0**.

---

## Building from Source

```bash
./gradlew assembleDebug
```

The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
