package com.seanmahaffey.bapops.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL

@Database(
    entities = [
        Expense::class,
        Donation::class,
        VaseActivity::class,
        MileageEntry::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
    abstract fun donationDao(): DonationDao
    abstract fun vaseActivityDao(): VaseActivityDao
    abstract fun mileageDao(): MileageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Trip log for the Google Sheet: stable trip IDs, addresses, edit
         * tracking and delete tombstones. Keeps every existing row, and
         * re-queues all trips so they upload to the new Sheet.
         */
        val MIGRATION_3_4 = Migration(3, 4) { connection ->
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN tripId TEXT NOT NULL DEFAULT ''")
            connection.execSQL("UPDATE mileage_entries SET tripId = lower(hex(randomblob(16))) WHERE tripId = ''")
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN startAddress TEXT")
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN endAddress TEXT")
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            connection.execSQL("UPDATE mileage_entries SET updatedAt = createdAt")
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
            connection.execSQL("UPDATE mileage_entries SET isSynced = 0")
            connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mileage_entries_tripId` ON `mileage_entries` (`tripId`)")
        }

        /**
         * Readable trip IDs (MMDDYYHHMM + last 3 of start odometer, from each
         * trip's original save time in local time) and an edited flag.
         * Re-queues every trip for the Sheet's new two-tab layout.
         */
        val MIGRATION_4_5 = Migration(4, 5) { connection ->
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN tripNumber TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE mileage_entries ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
            connection.execSQL(
                "UPDATE mileage_entries SET tripNumber = " +
                    "strftime('%m%d', createdAt / 1000, 'unixepoch', 'localtime') || " +
                    "substr(strftime('%Y', createdAt / 1000, 'unixepoch', 'localtime'), 3, 2) || " +
                    "strftime('%H%M', createdAt / 1000, 'unixepoch', 'localtime') || " +
                    "printf('%03d', CAST(startMileage AS INTEGER) % 1000)"
            )
            connection.execSQL("UPDATE mileage_entries SET isSynced = 0")
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder<AppDatabase>(
                    context.applicationContext,
                    "bapops.db"
                )
                    .setDriver(AndroidSQLiteDriver())
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                    // Only pre-release test schemas (v1/v2) may be wiped. From
                    // v3 on, a missing migration should fail loudly instead of
                    // silently erasing unsynced records from every module.
                    .fallbackToDestructiveMigrationFrom(true, 1, 2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
