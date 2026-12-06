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

@Entity(tableName = "pending_locations")
data class PendingLocationEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val orgId: String,
    val userId: String,
    val employeeId: String,
    val dateKey: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val speedMps: Double,
    val source: String,
    val batteryPercent: Int,
    val recordedAtMillis: Long
)

@Dao
interface PendingLocationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PendingLocationEntity): Long

    @Query("SELECT * FROM pending_locations ORDER BY recordedAtMillis ASC")
    suspend fun getAllPending(): List<PendingLocationEntity>

    @Query("SELECT COUNT(*) FROM pending_locations")
    fun observePendingCount(): Flow<Int>

    @Query("DELETE FROM pending_locations WHERE localId = :localId")
    suspend fun deleteById(localId: Long)

    @Query("DELETE FROM pending_locations")
    suspend fun clearAll()
}

@Database(
    entities = [PendingLocationEntity::class],
    version = 1,
    exportSchema = false
)
abstract class OfflineLocationDatabase : RoomDatabase() {
    abstract fun pendingLocationDao(): PendingLocationDao

    companion object {
        @Volatile
        private var INSTANCE: OfflineLocationDatabase? = null

        fun getInstance(context: Context): OfflineLocationDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfflineLocationDatabase::class.java,
                    "fieldpulse_offline_queue.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
