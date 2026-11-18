# `:app` Module (`Sono Music`)

Core Android application module implementing the **Sono Music** YouTube Music client.

## Package Structure

- `di/AppContainer.kt` — Manual dependency injection container holding singletons (`OkHttpClient`, `YtmDatabase`, `AuthManager`, `InnerTubeClient`, `StreamResolver`, `MusicRepository`, `DownloadUtil`, `DownloadRepository`, `PlayerConnection`).
- `domain/model/` — Domain models (`Track`, `Playlist`, `StreamInfo`, `DownloadState`).
- `data/auth/` — Session cookie storage, `CookieManager` integration, and `SAPISIDHASH` request header generation (`AuthManager`, `AuthState`).
- `data/remote/` — InnerTube API client (`InnerTubeClient` supporting `search`, `browse`, `accountMenu`, `setTrackLikeRemote`, `player`), JSON parser (`InnerTubeParser` for search, library shelves, playlists/albums, and adaptive audio formats), and multi-profile audio stream resolver (`StreamResolver`).
- `data/local/` — Room database (`YtmDatabase`), entities (`TrackEntity`, `PlaylistEntity`, `PlaylistTrackCrossRef`), and DAOs (`TrackDao`, `PlaylistDao`).
- `data/repository/` — `MusicRepository` (search, library sync, playlist/album track fetching, remote/local like state) and `DownloadRepository` (coordinating Media3 `DownloadManager`, `SimpleCache`, `OfflineDownloadService`, live download progress, and Room `downloadState`).
- `media/` — Media3 `PlaybackService` (`MediaSessionService`), `OfflineDownloadService` (`DownloadService`), `DownloadUtil` (`SimpleCache` + `ResolvingDataSource.Factory` + `CacheDataSource.Factory`), and UI `PlayerConnection`.
- `ui/` — Utilitarian Jetpack Compose screens (`SearchScreen` + `SearchViewModel`, `LibraryScreen` + `LibraryViewModel`, `DownloadsScreen` + `DownloadsViewModel`, `AuthScreen`), `MiniPlayerBar`, `TrackListItem`, and `YtmNavHost`.
