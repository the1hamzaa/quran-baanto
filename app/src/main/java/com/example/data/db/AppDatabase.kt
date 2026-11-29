package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DistributionEntity::class,
        ParticipantEntity::class,
        StreakEntity::class,
        ReadingPlanEntity::class,
        DailyLogEntity::class,
        StreakCircleEntity::class,
        StreakCircleMemberEntity::class
    ],
    version = 11,
    // Schemas are written to app/schemas/ on every build. Commit them: future migrations are
    // checked against them.
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun distributionDao(): DistributionDao
    abstract fun streakDao(): StreakDao

    companion object {
        /** v10 -> v11: server-verified co-admin flag + stable cloud id for participant slots. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE distributions ADD COLUMN isCoAdmin INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE participants ADD COLUMN remoteDocId TEXT")
            }
        }

        /**
         * Every schema change from now on MUST bump `version` and add a Migration here.
         * There is deliberately no destructive fallback for v10+: wiping users' rooms, streaks and
         * bookmarks on an app update is far worse than a crash caught in testing.
         */
        val ALL_MIGRATIONS = arrayOf(MIGRATION_10_11)

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "quran_baanto_database"
                )
                .addMigrations(*ALL_MIGRATIONS)
                // Only pre-release development builds (v1-v9) may be wiped on upgrade.
                .fallbackToDestructiveMigrationFrom(true, 1, 2, 3, 4, 5, 6, 7, 8, 9)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
