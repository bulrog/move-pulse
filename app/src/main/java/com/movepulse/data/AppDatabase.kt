package com.movepulse.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase

@Dao
interface PresetDao {
    @Query("SELECT * FROM transport_preset ORDER BY name")
    suspend fun all(): List<TransportPreset>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(presets: List<TransportPreset>)
}

@Dao
interface SegmentDao {
    @Query("SELECT * FROM trip_segment WHERE dayDate = :date ORDER BY startMillis")
    suspend fun forDay(date: String): List<TripSegment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(segment: TripSegment): Long
}

@Database(
    entities = [DayRecord::class, LocationPoint::class, TripSegment::class, TransportPreset::class, AppSettings::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun segmentDao(): SegmentDao
}
