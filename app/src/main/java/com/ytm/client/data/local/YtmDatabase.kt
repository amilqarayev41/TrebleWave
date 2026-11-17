package com.ytm.client.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ytm.client.data.local.dao.PlaylistDao
import com.ytm.client.data.local.dao.TrackDao
import com.ytm.client.data.local.entity.PlaylistEntity
import com.ytm.client.data.local.entity.PlaylistTrackCrossRef
import com.ytm.client.data.local.entity.TrackEntity

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class
    ],
    version = 1,
    exportSchema = false
)
abstract class YtmDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        private const val DB_NAME = "ytm_client.db"

        fun build(context: Context): YtmDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                YtmDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
