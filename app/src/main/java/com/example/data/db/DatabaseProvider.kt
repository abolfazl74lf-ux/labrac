package com.example.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseProvider {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE papers ADD COLUMN doi TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE papers ADD COLUMN fileSize TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try { db.execSQL("ALTER TABLE papers ADD COLUMN abstractText TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE papers ADD COLUMN keywords TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE papers ADD COLUMN volume TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE papers ADD COLUMN issue TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE papers ADD COLUMN pagesRange TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE papers ADD COLUMN publisher TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
        }
    }

    val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE lab_notes ADD COLUMN imageUris TEXT NOT NULL DEFAULT '[]'")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE chemical_materials ADD COLUMN quantity TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE chemical_materials ADD COLUMN unit TEXT NOT NULL DEFAULT 'g'")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_24_25 = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE lab_timers ADD COLUMN displayUnit TEXT NOT NULL DEFAULT 'SECONDS'")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_25_26 = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE lab_timers ADD COLUMN isRinging INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_26_27 = object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tlc_reaction_profiles` (
                        `id` TEXT NOT NULL,
                        `reactionName` TEXT NOT NULL,
                        `solventSystem` TEXT NOT NULL,
                        `stationaryPhase` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tlc_plate_entries` (
                        `id` TEXT NOT NULL,
                        `profileId` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `timeLabel` TEXT NOT NULL,
                        `imagePath` TEXT NOT NULL,
                        `baselineY` REAL NOT NULL,
                        `solventFrontY` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `estimatedProgressPercent` INTEGER,
                        `progressStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tlc_plate_entries_profileId` ON `tlc_plate_entries` (`profileId`)")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tlc_spots` (
                        `id` TEXT NOT NULL,
                        `plateId` TEXT NOT NULL,
                        `x` REAL NOT NULL,
                        `y` REAL NOT NULL,
                        `radius` REAL NOT NULL,
                        `name` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `lane` TEXT NOT NULL,
                        `rfValue` REAL NOT NULL,
                        `relativeIntensity` REAL NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tlc_spots_plateId` ON `tlc_spots` (`plateId`)")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_27_28 = object : Migration(27, 28) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE `tlc_reaction_profiles` ADD COLUMN `reactionStartMillis` INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
            try {
                db.execSQL("UPDATE `tlc_reaction_profiles` SET `reactionStartMillis` = `createdAt` WHERE `reactionStartMillis` <= 0")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_28_29 = object : Migration(28, 29) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `research_projects` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `targetHours` REAL NOT NULL,
                        `deadlineMillis` INTEGER,
                        `colorHex` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_tasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `estimatedMinutes` INTEGER,
                        `isPinnedForQuickAccess` INTEGER NOT NULL,
                        FOREIGN KEY(`projectId`) REFERENCES `research_projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_tasks_projectId` ON `saved_tasks` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_tasks_isPinnedForQuickAccess` ON `saved_tasks` (`isPinnedForQuickAccess`)")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `time_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `taskId` INTEGER,
                        `startTimeMillis` INTEGER NOT NULL,
                        `endTimeMillis` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `isWastedTime` INTEGER NOT NULL,
                        `pauseReason` TEXT,
                        FOREIGN KEY(`projectId`) REFERENCES `research_projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`taskId`) REFERENCES `saved_tasks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_sessions_projectId` ON `time_sessions` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_sessions_taskId` ON `time_sessions` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_sessions_startTimeMillis` ON `time_sessions` (`startTimeMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_sessions_isWastedTime` ON `time_sessions` (`isWastedTime`)")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_29_30 = object : Migration(29, 30) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `prelab_sheets` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `linkedTaskId` TEXT,
                        `canvasJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prelab_sheets_updatedAt` ON `prelab_sheets` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prelab_sheets_linkedTaskId` ON `prelab_sheets` (`linkedTaskId`)")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_30_31 = object : Migration(30, 31) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE `research_projects` ADD COLUMN `isCompleted` INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE `time_sessions` ADD COLUMN `note` TEXT")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_31_32 = object : Migration(31, 32) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE `time_sessions` ADD COLUMN `timerMode` TEXT NOT NULL DEFAULT 'Stopwatch'")
            } catch (_: Exception) {}
        }
    }

    fun getDatabase(context: Context): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            val instance = Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "lab_calc_database"
            )
            .addMigrations(
                MIGRATION_19_20,
                MIGRATION_20_21,
                MIGRATION_21_22,
                MIGRATION_23_24,
                MIGRATION_24_25,
                MIGRATION_25_26,
                MIGRATION_26_27,
                MIGRATION_27_28,
                MIGRATION_28_29,
                MIGRATION_29_30,
                MIGRATION_30_31,
                MIGRATION_31_32
            )
            .fallbackToDestructiveMigration()
            .build()
            INSTANCE = instance
            instance
        }
    }
}
