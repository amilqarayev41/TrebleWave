<div align="center">
  <img src="assets/logo.svg" width="110" height="110" alt="TrebleWave Logo" />
  <h1>TrebleWave</h1>
  <p>A lightweight, native Android YouTube Music client built with <b>Kotlin</b>, <b>Jetpack Compose (Material 3)</b>, <b>AndroidX Media3</b>, and <b>Room</b>.</p>
</div>

---

## Features (v0.1.0-mvp)

- **Ad-Free Audio Streaming & Background Playback**:
  - Resolves high-bitrate adaptive audio-only streams (`Opus` / `AAC`) on demand via Media3 `ResolvingDataSource`.
  - Full background & lockscreen playback powered by a foreground `MediaSessionService` with system media notification controls and `1080x1080` high-resolution artwork.
- **Dedicated Artist & Album Pages**:
  - Multi-entity search parser supporting **Artists**, **Albums**, and **Songs** with filter chips (`All`, `Artists`, `Albums`, `Songs`).
  - Dedicated **Artist Page** displaying the artist's high-resolution banner, subscriber count, bio, **Top Songs**, and **Discography** (**Albums**, **Singles & EPs**).
  - Dedicated **Album Page** displaying the `1080x1080` cover art, artist link, release metadata, **Play Album** / **Download All**, and ordered numbered tracklist.
- **Google Account & YouTube Music Library Sync**:
  - Built-in WebView Google Sign-In with automatic `SAPISIDHASH` request authentication.
  - Syncs **Liked Songs**, **Saved Playlists**, and **Saved Albums**, plus inline playlist/album track browsing and remote like/unlike sync.
- **Offline Downloads & Local Cover Art**:
  - One-tap per-track and batch **Download All** offline caching powered by Media3 `DownloadManager` and `SimpleCache` (`NoOpCacheEvictor`) + Room metadata persistence, saving `1080x1080` cover art locally alongside every downloaded track.
  - Dedicated **Downloads** tab that plays cached tracks 100% offline with zero network requests.
- **Lightweight Utilitarian UI**:
  - Fast, minimal Material 3 interface with bottom navigation (`Search`, `Library`, `Downloads`, `Account`), expandable `NowPlayingSheet`, and a persistent `MiniPlayerBar`.

---

## Project Architecture

- **[`app/`](app/README.md)**: Single-module Android application (`com.amil.treblewave`) following MVVM + Clean Repository architecture with a lightweight manual DI container (`AppContainer`).
  - `data/auth/` — Session cookie storage and `SAPISIDHASH` header generation (`AuthManager`).
  - `data/remote/` — InnerTube client (`InnerTubeClient`), JSON parser (`InnerTubeParser`), and multi-profile audio stream resolver (`StreamResolver`).
  - `data/local/` — Room database (`YtmDatabase`), entities, and DAOs (`TrackDao`, `PlaylistDao`).
  - `data/repository/` — `MusicRepository` and `DownloadRepository`.
  - `media/` — `PlaybackService`, `OfflineDownloadService`, `DownloadUtil`, and `PlayerConnection`.
  - `ui/` — Jetpack Compose screens (`SearchScreen`, `LibraryScreen`, `DownloadsScreen`, `AuthScreen`) and components (`MiniPlayerBar`, `TrackListItem`).
- **[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)**: GitHub Actions CI workflow that builds `app-debug.apk` with JDK 17 and Gradle 8.9.

---

## Building from Source

```bash
./gradlew assembleDebug
```

The debug APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
