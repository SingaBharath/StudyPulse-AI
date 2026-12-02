package com.bharath.studypulseai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.bharath.studypulseai.data.local.dao.BreathingSessionDao
import com.bharath.studypulseai.data.local.dao.StressAssessmentDao
import com.bharath.studypulseai.data.local.dao.StressCheckInDao
import com.bharath.studypulseai.data.local.dao.StudyNoteDao
import com.bharath.studypulseai.data.local.entity.BreathingSession
import com.bharath.studypulseai.data.local.entity.StressAssessment
import com.bharath.studypulseai.data.local.entity.StressCheckIn
import com.bharath.studypulseai.data.local.entity.StudyNoteEntity

@Database(
    entities = [
        StudyNoteEntity::class,
        StressCheckIn::class,
        BreathingSession::class,
        StressAssessment::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class StudyPulseDatabase : RoomDatabase() {

    abstract fun studyNoteDao(): StudyNoteDao
    abstract fun stressCheckInDao(): StressCheckInDao
    abstract fun breathingSessionDao(): BreathingSessionDao
    abstract fun stressAssessmentDao(): StressAssessmentDao

    companion object {
        const val DB_NAME = "studypulse_v3.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_notes ADD COLUMN subjectColor INTEGER NOT NULL DEFAULT 0xFF2563EB")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN reviewCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN nextReviewAt INTEGER")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_notes ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN difficulty TEXT NOT NULL DEFAULT 'MEDIUM'")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN lastReviewedAt INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stress_check_ins (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        stressLevel INTEGER NOT NULL,
                        sleepHours REAL NOT NULL,
                        examSubject TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_notes ADD COLUMN dueDate INTEGER")
                db.execSQL("ALTER TABLE study_notes ADD COLUMN completedAt INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS breathing_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        technique TEXT NOT NULL,
                        durationSec INTEGER NOT NULL,
                        moodAfter INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stress_assessments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        totalScore INTEGER NOT NULL,
                        stressLevel INTEGER NOT NULL,
                        answersJson TEXT NOT NULL,
                        examSubject TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile private var INSTANCE: StudyPulseDatabase? = null

        fun getInstance(context: Context): StudyPulseDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudyPulseDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
