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
    @Query("SELECT * FROM transport_preset ORDER BY rowid")
    suspend fun all(): List<TransportPreset>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(presets: List<TransportPreset>)

    @Upsert
    suspend fun upsert(preset: TransportPreset)

    @Query("DELETE FROM transport_preset WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM preset_factor ORDER BY presetId, validFrom")
    suspend fun factors(): List<PresetFactor>

    @Upsert
    suspend fun upsertFactor(f: PresetFactor)

    @Query("DELETE FROM preset_factor WHERE presetId = :presetId AND validFrom = :validFrom")
    suspend fun deleteFactor(presetId: String, validFrom: String)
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
    entities = [DayRecord::class, LocationPoint::class, TripSegment::class, TransportPreset::class, AppSettings::class, PresetFactor::class],
    version = 5,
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

        /**
         * Replaces the on/off flag by a nullable choice (null = default of the mode). Rebuilds the table, keeps all data;
         * the flag of version 2 is dropped (it only ever held the old "off by default" value).
         */
        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `trip_segment_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dayDate` TEXT NOT NULL, `startMillis` INTEGER NOT NULL, `endMillis` INTEGER NOT NULL, `distanceKm` REAL NOT NULL, `presetId` TEXT NOT NULL, `passengers` INTEGER NOT NULL, `manual` INTEGER NOT NULL, `modalShiftOverride` INTEGER, FOREIGN KEY(`dayDate`) REFERENCES `day_record`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`presetId`) REFERENCES `transport_preset`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
                db.execSQL("INSERT INTO `trip_segment_new` (id, dayDate, startMillis, endMillis, distanceKm, presetId, passengers, manual) SELECT id, dayDate, startMillis, endMillis, distanceKm, presetId, passengers, manual FROM `trip_segment`")
                db.execSQL("DROP TABLE `trip_segment`")
                db.execSQL("ALTER TABLE `trip_segment_new` RENAME TO `trip_segment`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_segment_dayDate` ON `trip_segment` (`dayDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_segment_presetId` ON `trip_segment` (`presetId`)")
            }
        }

        /** Presets can be hidden and flagged "counts in modal shift by default" (on for walking and bike). */
        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transport_preset ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transport_preset ADD COLUMN shiftByDefault INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE transport_preset SET shiftByDefault = 1 WHERE id IN ('walk', 'bike')")
            }
        }

        /** History of the CO₂ factor of each mode (a change applies from a date, the past keeps its factor). */
        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `preset_factor` (`presetId` TEXT NOT NULL, `validFrom` TEXT NOT NULL, `emissionGPerKm` REAL NOT NULL, `changedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`presetId`, `validFrom`), FOREIGN KEY(`presetId`) REFERENCES `transport_preset`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "movepulse.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build().also { instance = it }
        }
    }
}
