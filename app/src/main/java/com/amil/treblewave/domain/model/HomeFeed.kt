package com.amil.treblewave.domain.model

data class HomeMoodChip(
    val title: String,
    val browseId: String = "FEmusic_home",
    val params: String
) {
    companion object {
        val DEFAULT_MOOD_CHIPS = listOf(
            HomeMoodChip(
                title = "Workout",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBADSgQIBxABSgQICBABSgQIAxABSgQIDRABSgQIDhABSgQIChABSgQIBRABSgQIBhAB"
            ),
            HomeMoodChip(
                title = "Relax",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBABSgQIBxADSgQICBABSgQIAxABSgQIDRABSgQIDhABSgQIChABSgQIBRABSgQIBhAB"
            ),
            HomeMoodChip(
                title = "Focus",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBABSgQIBxABSgQICBABSgQIAxABSgQIDRABSgQIDhABSgQIChABSgQIBRABSgQIBhAD"
            ),
            HomeMoodChip(
                title = "Energize",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRADSgQIBBABSgQIBxABSgQICBABSgQIAxABSgQIDRABSgQIDhABSgQIChABSgQIBRABSgQIBhAB"
            ),
            HomeMoodChip(
                title = "Commute",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBABSgQIBxABSgQICBABSgQIAxADSgQIDRABSgQIDhABSgQIChABSgQIBRABSgQIBhAB"
            ),
            HomeMoodChip(
                title = "Feel good",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBABSgQIBxABSgQICBADSgQIAxABSgQIDRABSgQIDhABSgQIChABSgQIBRABSgQIBhAB"
            ),
            HomeMoodChip(
                title = "Party",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBABSgQIBxABSgQICBABSgQIAxABSgQIDRABSgQIDhADSgQIChABSgQIBRABSgQIBhAB"
            ),
            HomeMoodChip(
                title = "Sleep",
                browseId = "FEmusic_home",
                params = "ggM8SgQICRABSgQIBBABSgQIBxABSgQICBABSgQIAxABSgQIDRABSgQIDhABSgQIChABSgQIBRADSgQIBhAB"
            )
        )
    }
}

data class HomeFeed(
    val recents: List<Track> = emptyList(),
    val newReleases: List<Playlist> = emptyList(),
    val topPicks: List<Track> = emptyList(),
    val favouriteArtists: List<ArtistItem> = emptyList(),
    val recommendedAlbums: List<Playlist> = emptyList(),
    val trendingsForYou: List<Track> = emptyList(),
    val fromYourLibrary: List<Playlist> = emptyList(),
    val fromTheCommunity: List<Playlist> = emptyList(),
    val forgottenFavorites: List<Track> = emptyList(),
    val featuredPlaylists: List<Playlist> = emptyList(),
    val mixesForYou: List<Playlist> = emptyList(),
    val podcasts: List<Playlist> = emptyList(),
    val moodChips: List<HomeMoodChip> = HomeMoodChip.DEFAULT_MOOD_CHIPS
) {
    val isEmpty: Boolean
        get() = recents.isEmpty() &&
            newReleases.isEmpty() &&
            topPicks.isEmpty() &&
            favouriteArtists.isEmpty() &&
            recommendedAlbums.isEmpty() &&
            trendingsForYou.isEmpty() &&
            fromYourLibrary.isEmpty() &&
            fromTheCommunity.isEmpty() &&
            forgottenFavorites.isEmpty() &&
            featuredPlaylists.isEmpty() &&
            mixesForYou.isEmpty() &&
            podcasts.isEmpty()
}
