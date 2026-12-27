package com.amil.treblewave.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.amil.treblewave.data.local.dao.ArtistDao
import com.amil.treblewave.data.local.dao.ListeningStatsDao
import com.amil.treblewave.data.local.dao.PlaylistDao
import com.amil.treblewave.data.local.dao.TrackDao
import com.amil.treblewave.data.local.entity.ArtistEntity
import com.amil.treblewave.data.local.entity.ListeningStatsEntity
import com.amil.treblewave.data.local.entity.PlaylistEntity
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.local.entity.TrackEntity

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        ArtistEntity::class,
        ListeningStatsEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class YtmDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun artistDao(): ArtistDao
    abstract fun listeningStatsDao(): ListeningStatsDao

    companion object {
        private const val DB_NAME = "ytm_client.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN isExplicit INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE playlists ADD COLUMN isExplicit INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN musicVideoType TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN artistId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN albumId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN downloadedAtEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE tracks
                    SET downloadedAtEpochMs = updatedAtEpochMs
                    WHERE downloadState IN ('DOWNLOADED', 'DOWNLOADING') AND downloadedAtEpochMs = 0
                    """
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artists` (
                        `artistId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `subtitle` TEXT,
                        `thumbnailUrl` TEXT,
                        `isSubscribed` INTEGER NOT NULL DEFAULT 1,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`artistId`)
                    )
                    """
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_stats` (
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT,
                        `albumId` TEXT,
                        `artistId` TEXT,
                        `thumbnailUrl` TEXT,
                        `genre` TEXT,
                        `genreResolved` INTEGER NOT NULL DEFAULT 0,
                        `listenedMs` INTEGER NOT NULL DEFAULT 0,
                        `playCount` INTEGER NOT NULL DEFAULT 0,
                        `lastPlayedAtEpochMs` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`videoId`)
                    )
                    """
                )
            }
        }

        fun build(context: Context): YtmDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                YtmDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
