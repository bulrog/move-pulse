package com.movepulse.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface PresetDao {
    @Query("SELECT * FROM transport_preset ORDER BY name")
    suspend fun all(): List<TransportPreset>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(presets: List<TransportPreset>)
}

@Dao
interface PointDao {
    @Query("SELECT * FROM location_point WHERE timestampMillis >= :from AND timestampMillis < :to ORDER BY timestampMillis")
    suspend fun between(from: Long, to: Long): List<LocationPoint>

    @Insert
    suspend fun insertAll(points: List<LocationPoint>)

    @Query("DELETE FROM location_point WHERE timestampMillis >= :from AND timestampMillis < :to")
    suspend fun deleteBetween(from: Long, to: Long)

    /** Local dates (`yyyy-MM-dd`) that have at least one recorded point. */
    @Query("SELECT DISTINCT date(timestampMillis / 1000, 'unixepoch', 'localtime') FROM location_point")
    suspend fun days(): List<String>
}

@Dao
interface DayDao {
    @Query("SELECT * FROM day_record WHERE date = :date")
    suspend fun get(date: String): DayRecord?

    @Query("SELECT * FROM day_record")
    suspend fun all(): List<DayRecord>

    // @Upsert updates in place: REPLACE would delete the row and cascade-delete its segments.
    @Upsert
    suspend fun upsert(day: DayRecord)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun get(): AppSettings?

    @Upsert
    suspend fun save(settings: AppSettings)
}

@Dao
abstract class SegmentDao {
    @Query("SELECT * FROM trip_segment WHERE dayDate = :date ORDER BY startMillis")
    abstract suspend fun forDay(date: String): List<TripSegment>

    @Query("SELECT * FROM trip_segment ORDER BY startMillis")
    abstract suspend fun all(): List<TripSegment>

    @Query("DELETE FROM trip_segment WHERE dayDate = :date")
    abstract suspend fun deleteDay(date: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(segments: List<TripSegment>)

    /** Replaces all the segments of a day atomically. */
    @Transaction
    open suspend fun replaceDay(date: String, segments: List<TripSegment>) {
        deleteDay(date)
        insertAll(segments)
    }
}

@Database(
    entities = [DayRecord::class, LocationPoint::class, TripSegment::class, TransportPreset::class, AppSettings::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun segmentDao(): SegmentDao
    abstract fun pointDao(): PointDao
    abstract fun dayDao(): DayDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        /** Adds the per-trip modal-shift flag (off for existing trips); keeps all data. */
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trip_segment ADD COLUMN countsAsModalShift INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "movepulse.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
