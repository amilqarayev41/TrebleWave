package com.amil.treblewave.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.amil.treblewave.domain.model.ArtistItem

@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey
    val artistId: String,
    val name: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val isSubscribed: Boolean = true,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): ArtistItem = ArtistItem(
        artistId = artistId,
        name = name,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl
    )
}

fun ArtistItem.toEntity(
    isSubscribed: Boolean = true,
    updatedAtEpochMs: Long = System.currentTimeMillis()
): ArtistEntity = ArtistEntity(
    artistId = artistId,
    name = name,
    subtitle = subtitle,
    thumbnailUrl = thumbnailUrl,
    isSubscribed = isSubscribed,
    updatedAtEpochMs = updatedAtEpochMs
)
