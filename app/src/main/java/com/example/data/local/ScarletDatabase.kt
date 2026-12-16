package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val docId: String,
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val posterUrl: String,
    val backdropUrl: String?,
    val rating: Double,
    val releaseYear: String,
    val updatedAtMs: Long
)

@Entity(tableName = "continue_watching")
data class ContinueWatchingEntity(
    @PrimaryKey val docId: String,
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val posterUrl: String,
    val backdropUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeTitle: String?,
    val streamPath: String?,
    val updatedAtMs: Long
)

@Dao
interface ScarletDao {
    @Query("SELECT * FROM watchlist ORDER BY updatedAtMs DESC")
    fun observeWatchlist(): Flow<List<WatchlistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlist(entity: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE docId = :docId")
    suspend fun deleteWatchlist(docId: String)

    @Query("SELECT * FROM continue_watching ORDER BY updatedAtMs DESC")
    fun observeContinueWatching(): Flow<List<ContinueWatchingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContinueWatching(entity: ContinueWatchingEntity)

    @Query("DELETE FROM continue_watching WHERE docId = :docId")
    suspend fun deleteContinueWatching(docId: String)
}

@Database(
    entities = [WatchlistEntity::class, ContinueWatchingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ScarletDatabase : RoomDatabase() {
    abstract fun scarletDao(): ScarletDao

    companion object {
        @Volatile
        private var INSTANCE: ScarletDatabase? = null

        fun getInstance(context: Context): ScarletDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScarletDatabase::class.java,
                    "scarlet_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
