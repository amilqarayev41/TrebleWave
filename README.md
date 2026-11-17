# YTM Client (Native Android YouTube Music MVP)

A lightweight, utilitarian native Android YouTube Music client built with Kotlin, Jetpack Compose (Material 3), AndroidX Media3 (`ExoPlayer` + `MediaSessionService`), and Room.

## Architecture & Modules

- **[`app/`](app/README.md)**: Single-module Android application (`com.ytm.client`) using MVVM + Repository pattern and a lightweight manual DI container (`AppContainer`).
- **[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)**: GitHub Actions CI workflow that builds `app-debug.apk` on every push to `main`/`master` (or manual dispatch) using JDK 17 + Gradle 8.9.

## Milestones

- **Milestone 1 (Completed)**:
  - Gradle project setup (`libs.versions.toml`, Room KSP, Media3 1.5.0, Compose Material 3).
  - `PlaybackService` (`MediaSessionService`) with system media notification & lockscreen controls.
  - On-demand ad-free audio stream extraction (`InnerTubeClient` + `StreamResolver` + `ResolvingDataSource.Factory` + `CacheDataSource.Factory`).
  - Functional `SearchScreen` + persistent `MiniPlayerBar` + Room track metadata caching.
- **Milestone 2 (Completed)**:
  - Embedded WebView Google Account sign-in (`AuthScreen`) with automatic `SAPISID` / `__Secure-3PAPISID` cookie capture and `SAPISIDHASH` request signing (`AuthManager`).
  - Authenticated account profile resolution (`/youtubei/v1/account/account_menu`) and remote like/unlike sync (`/youtubei/v1/like/like` & `removelike`).
  - Full `LibraryScreen` & `LibraryViewModel` syncing Liked Songs (`FEmusic_liked_videos`), Saved Playlists (`FEmusic_liked_playlists`), and Saved Albums (`FEmusic_liked_albums`) into Room, plus inline Playlist/Album track detail views with offline Room fallback.
- **Milestone 3 (Completed)**:
  - `DownloadRepository` + Media3 `OfflineDownloadService` (`DownloadService`) + `SimpleCache` (`NoOpCacheEvictor`) keyed by `videoId` for persistent offline audio caching.
  - Real-time download progress tracking (`TrackDownloadProgress`), one-tap per-track download/cancel/remove controls (`TrackListItem`), and batch **Download All** support for Liked Songs, Playlists, and Albums.
  - Full `DownloadsScreen` & `DownloadsViewModel` displaying cached storage usage, offline playback (**Play All**), and download management without requiring an internet connection.
