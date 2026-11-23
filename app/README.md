# `:app` Module (`TrebleWave` — `com.amil.treblewave`)

Core Android application module implementing the **TrebleWave** YouTube Music client (`com.amil.treblewave`).

## Package Structure

- `di/AppContainer.kt` — Manual dependency injection container holding singletons (`OkHttpClient`, `YtmDatabase`, `AuthManager`, `InnerTubeClient`, `StreamResolver`, `ArtworkLoader`, `MusicRepository`, `DownloadUtil`, `DownloadRepository`, `PlayerConnection`).
- `domain/model/` & `domain/util/` — Domain models (`Track`, `Playlist`, `ArtistItem`, `ArtistPage`, `AlbumPage`, `HomeFeed`, `SearchFilter`, `SearchResults`, `StreamInfo`, `DownloadState` with `isExplicit` support) and `ThumbnailUtils` (upscaling YouTube Music thumbnail URLs to 1080x1080 resolution).
- `data/auth/` — Session cookie storage, multi-domain `CookieManager` merging, `DELEGATED_SESSION_ID` (`X-Goog-PageId`) / `SESSION_INDEX` (`X-Goog-AuthUser`), and `SAPISIDHASH` / `SAPISID1PHASH` / `SAPISID3PHASH` request header generation (`AuthManager`, `AuthState`).
- `data/remote/` — InnerTube API client (`InnerTubeClient` supporting `search`, `browse`, `browseContinuation`, `syncAuthenticatedSessionConfig`, `accountMenu`, `setTrackLikeRemote`, `player`), JSON parser (`InnerTubeParser` parsing mixed browse feeds, explicit badges, subscriber counts, artists, albums, songs, dedicated album pages, and artist pages), and multi-profile audio stream resolver with background pre-fetching (`StreamResolver`).
- `data/local/` — Room database (`YtmDatabase` v2 with non-destructive `MIGRATION_1_2`), entities (`TrackEntity`, `PlaylistEntity`, `PlaylistTrackCrossRef`), and DAOs (`TrackDao`, `PlaylistDao`).
- `data/repository/` — `MusicRepository` (`fetchHomeFeed`, `recordRecentTrack`, `searchAll`, `fetchAlbumPage`, `fetchArtistPage`, `syncLibrary`) and `DownloadRepository` (coordinating Media3 `DownloadManager`, `SimpleCache`, `OfflineDownloadService`, local 1080x1080 cover image saving via `ArtworkLoader`, and Room `downloadState`).
- `media/` — Media3 `PlaybackService` (`MediaSessionService` wired with low-latency `DefaultLoadControl` and `ArtworkLoader` as `BitmapLoader`), `OfflineDownloadService` (`DownloadService`), `ArtworkLoader` (expanded memory `LruCache` + persistent disk image cache `cacheDir/treblewave_image_disk_cache` + offline cover storage `filesDir/ytm_artwork_cache`), `DownloadUtil`, and UI `PlayerConnection`.
- `ui/` — Jetpack Compose screens (`HomeScreen`, `SearchScreen`, `LibraryScreen`, `DownloadsScreen`, `AuthScreen`) and components (`AlbumDetailPage`, `ArtistDetailPage`, `ArtworkImage`, `ExplicitBadge`, `NowPlayingSheet`, `MiniPlayerBar`, `TrackListItem`, `YtmNavHost`).
