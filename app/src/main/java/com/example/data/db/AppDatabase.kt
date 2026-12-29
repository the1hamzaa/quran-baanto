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
    version = 15,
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
        /** v11 -> v12: cloud id for Streak Circle members (circles are now online). */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE streak_circle_members ADD COLUMN remoteDocId TEXT")
            }
        }

        /**
         * Slot ownership no longer depends on names. Local rooms live on one phone, so every slot is
         * this phone's. Online slots start as not-mine until the next server sync fills it in.
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE participants ADD COLUMN ownedByMe INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE participants SET ownedByMe = 1 WHERE distributionId IN " +
                        "(SELECT id FROM distributions WHERE roomMode = 'LOCAL')"
                )
            }
        }

        /**
         * v13 -> v14: daily page goal for circles; owner key so the admin groups slots by person;
         * the month of the last free streak freeze.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE streak_circles ADD COLUMN dailyPages INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE participants ADD COLUMN ownerKey TEXT")
                db.execSQL("ALTER TABLE streaks ADD COLUMN lastFreeFreezeMonth TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v14 -> v15 (4.2): plans follow the work — catch-up choice, repeat days, memorising, reminders. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "endPage INTEGER NOT NULL DEFAULT 604",
                    "catchUpMode TEXT NOT NULL DEFAULT 'SPREAD'",
                    "repeatDaysMask INTEGER NOT NULL DEFAULT 0",
                    "daysOffMask INTEGER NOT NULL DEFAULT 0",
                    "nightReminder INTEGER NOT NULL DEFAULT 0",
                    "reminderMinutes INTEGER NOT NULL DEFAULT 360",
                    "memorisedAyahs INTEGER NOT NULL DEFAULT 0",
                    "shakyAyahsCsv TEXT NOT NULL DEFAULT ''",
                    "lastCheckInDate TEXT NOT NULL DEFAULT ''",
                    "lastCheckInLearned INTEGER NOT NULL DEFAULT 0",
                    "doneDatesCsv TEXT NOT NULL DEFAULT ''",
                    "skippedUnits INTEGER NOT NULL DEFAULT 0"
                ).forEach { db.execSQL("ALTER TABLE reading_plans ADD COLUMN $it") }
                // Old memorise plans counted days; carry that over as ayahs memorised.
                db.execSQL("UPDATE reading_plans SET memorisedAyahs = completedDaysCount * dailyTargetAyahs WHERE planType = 'MEMORIZE'")
                // Old weekly plans: their one day becomes the repeat day.
                db.execSQL("UPDATE reading_plans SET repeatDaysMask = (1 << (weeklyDayOfWeek - 1)) WHERE planType = 'WEEKLY'")
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)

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
