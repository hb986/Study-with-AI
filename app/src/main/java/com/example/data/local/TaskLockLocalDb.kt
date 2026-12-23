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

@Entity(tableName = "active_focus")
data class ActiveFocusEntity(
    @PrimaryKey val id: Int = 1,
    val taskId: String,
    val taskTitle: String,
    val expectedMinutes: Int,
    val startedAtMillis: Long,
    val elapsedOffsetSeconds: Long,
    val strictLockActive: Boolean,
    val blockedPackagesCsv: String,
    val allowedPackagesCsv: String
)

@Entity(tableName = "evidence_photos")
data class EvidencePhotoEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val filePath: String,
    val assignedPage: Int,
    val sortOrder: Int,
    val sha256Hash: String,
    val rotationDegrees: Int,
    val enhancedContrast: Boolean,
    val status: String, // PENDING, ACCEPTED, RETAKE, DUPLICATE, REJECTED, REVIEW
    val aiNote: String,
    val capturedAtMillis: Long
)

@Dao
interface ActiveFocusDao {
    @Query("SELECT * FROM active_focus WHERE id = 1 LIMIT 1")
    fun observeActive(): Flow<ActiveFocusEntity?>

    @Query("SELECT * FROM active_focus WHERE id = 1 LIMIT 1")
    suspend fun getActive(): ActiveFocusEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveActive(entity: ActiveFocusEntity)

    @Query("DELETE FROM active_focus")
    suspend fun clearActive()
}

@Dao
interface EvidencePhotoDao {
    @Query("SELECT * FROM evidence_photos WHERE taskId = :taskId ORDER BY sortOrder ASC, capturedAtMillis ASC")
    fun observeForTask(taskId: String): Flow<List<EvidencePhotoEntity>>

    @Query("SELECT * FROM evidence_photos WHERE taskId = :taskId ORDER BY sortOrder ASC, capturedAtMillis ASC")
    suspend fun getForTask(taskId: String): List<EvidencePhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(photo: EvidencePhotoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(photos: List<EvidencePhotoEntity>)

    @Query("DELETE FROM evidence_photos WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM evidence_photos WHERE taskId = :taskId")
    suspend fun deleteForTask(taskId: String)
}

@Database(
    entities = [ActiveFocusEntity::class, EvidencePhotoEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TaskLockLocalDb : RoomDatabase() {
    abstract fun activeFocusDao(): ActiveFocusDao
    abstract fun evidencePhotoDao(): EvidencePhotoDao

    companion object {
        @Volatile
        private var INSTANCE: TaskLockLocalDb? = null

        fun getInstance(context: Context): TaskLockLocalDb =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TaskLockLocalDb::class.java,
                    "tasklock_local.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
