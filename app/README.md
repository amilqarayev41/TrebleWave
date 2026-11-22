# `:app` Module (`TrebleWave` — `com.amil.treblewave`)

Core Android application module implementing the **TrebleWave** YouTube Music client (`com.amil.treblewave`).

## Package Structure

- `di/AppContainer.kt` — Manual dependency injection container holding singletons (`OkHttpClient`, `YtmDatabase`, `AuthManager`, `InnerTubeClient`, `StreamResolver`, `ArtworkLoader`, `MusicRepository`, `DownloadUtil`, `DownloadRepository`, `PlayerConnection`).
- `domain/model/` & `domain/util/` — Domain models (`Track`, `Playlist`, `ArtistItem`, `ArtistPage`, `AlbumPage`, `HomeFeed`, `SearchFilter`, `SearchResults`, `StreamInfo`, `DownloadState`) and `ThumbnailUtils` (upscaling YouTube Music thumbnail URLs to 1080x1080 resolution).
- `data/auth/` — Session cookie storage, `CookieManager` integration, and `SAPISIDHASH` request header generation (`AuthManager`, `AuthState`).
- `data/remote/` — InnerTube API client (`InnerTubeClient` supporting `search` with `Songs`/`Albums`/`Artists` filters, `browse` for Home/Explore/Charts/Library, `accountMenu`, `setTrackLikeRemote`, `player`), JSON parser (`InnerTubeParser` parsing mixed browse feeds, artists, albums, songs, dedicated album pages, and artist pages with 1080x1080 artwork), and multi-profile audio stream resolver (`StreamResolver`).
- `data/local/` — Room database (`YtmDatabase`), entities (`TrackEntity`, `PlaylistEntity`, `PlaylistTrackCrossRef`), and DAOs (`TrackDao`, `PlaylistDao`).
- `data/repository/` — `MusicRepository` (`fetchHomeFeed`, `recordRecentTrack`, `searchAll`, `fetchAlbumPage`, `fetchArtistPage`, `syncLibrary`) and `DownloadRepository` (coordinating Media3 `DownloadManager`, `SimpleCache`, `OfflineDownloadService`, local 1080x1080 cover image saving via `ArtworkLoader`, and Room `downloadState`).
- `media/` — Media3 `PlaybackService` (`MediaSessionService` wired with `ArtworkLoader` as `BitmapLoader`), `OfflineDownloadService` (`DownloadService`), `ArtworkLoader` (32MB `LruCache` + offline disk cover storage `filesDir/ytm_artwork_cache/<videoId>.jpg`), `DownloadUtil`, and UI `PlayerConnection`.
- `ui/` — Jetpack Compose screens (`HomeScreen`, `SearchScreen`, `LibraryScreen`, `DownloadsScreen`, `AuthScreen`) and components (`AlbumDetailPage`, `ArtistDetailPage`, `ArtworkImage`, `NowPlayingSheet`, `MiniPlayerBar`, `TrackListItem`, `YtmNavHost`).
