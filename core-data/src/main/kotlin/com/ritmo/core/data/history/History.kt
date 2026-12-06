package com.ritmo.core.data.history

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** A destination the user navigated to. Stored on the device only, never on the server. */
@Entity(tableName = "recent_destination")
data class RecentDestination(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val visitedAtEpochMillis: Long,
    val distanceMeters: Int,
)

@Dao
interface RecentDestinationDao {
    @Query("SELECT * FROM recent_destination ORDER BY visitedAtEpochMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<RecentDestination>>

    @Insert
    suspend fun insert(destination: RecentDestination): Long

    @Query("DELETE FROM recent_destination")
    suspend fun clear()
}

@Database(entities = [RecentDestination::class], version = 1, exportSchema = true)
abstract class RitmoDatabase : RoomDatabase() {
    abstract fun recentDestinations(): RecentDestinationDao
}

@Singleton
class HistoryRepository
    @Inject
    constructor(private val dao: RecentDestinationDao) {
        fun recent(limit: Int = 50): Flow<List<RecentDestination>> = dao.observeRecent(limit)

        suspend fun add(destination: RecentDestination) {
            dao.insert(destination)
        }

        suspend fun clear() = dao.clear()
    }
