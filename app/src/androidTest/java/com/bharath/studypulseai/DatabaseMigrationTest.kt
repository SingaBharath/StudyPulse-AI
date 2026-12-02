package com.bharath.studypulseai

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bharath.studypulseai.data.local.StudyPulseDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StudyPulseDatabase::class.java,
    )

    @Test
    fun migrate4To6_addsDueDateCompletedAtBreathingAndStressAssessments() {
        val dbName = "migration_test_4_6.db"

        helper.createDatabase(dbName, 4).apply {
            execSQL(
                """
                INSERT INTO study_notes (
                    id, subject, topicNotes, aiFlashcardSummary, isCompleted, isPinned,
                    subjectColor, reviewCount, difficulty, nextReviewAt, lastReviewedAt, createdAt, updatedAt
                ) VALUES (
                    1, 'English Grammar', 'Subjunctive mood rules', 'Summary', 0, 1,
                    12345, 0, 'MEDIUM', NULL, NULL, 1000, 1000
                )
                """.trimIndent()
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            6,
            true,
            StudyPulseDatabase.MIGRATION_4_5,
            StudyPulseDatabase.MIGRATION_5_6,
        )

        migratedDb.query("SELECT subject, dueDate, completedAt FROM study_notes WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("English Grammar", cursor.getString(0))
            assertTrue(cursor.isNull(1))
            assertTrue(cursor.isNull(2))
        }

        migratedDb.execSQL(
            """
            INSERT INTO breathing_sessions (timestamp, technique, durationSec, moodAfter)
            VALUES (2000, '4-7-8', 120, 5)
            """.trimIndent()
        )
        migratedDb.execSQL(
            """
            INSERT INTO stress_assessments (timestamp, totalScore, stressLevel, answersJson, examSubject)
            VALUES (3000, 18, 3, '{"1":2}', 'World History')
            """.trimIndent()
        )

        migratedDb.query("SELECT totalScore, stressLevel, examSubject FROM stress_assessments").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(18, cursor.getInt(0))
            assertEquals(3, cursor.getInt(1))
            assertEquals("World History", cursor.getString(2))
        }
        migratedDb.close()
    }
}
