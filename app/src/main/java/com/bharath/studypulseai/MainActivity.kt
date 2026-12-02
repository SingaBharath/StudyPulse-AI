package com.bharath.studypulseai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bharath.studypulseai.data.local.CalmPreferences
import com.bharath.studypulseai.data.local.StudyPulseDatabase
import com.bharath.studypulseai.data.repository.CalmRepository
import com.bharath.studypulseai.data.repository.StudyRepository
import com.bharath.studypulseai.presentation.ui.navigation.CalmWeekApp
import com.bharath.studypulseai.presentation.viewmodel.BreathingViewModel
import com.bharath.studypulseai.presentation.viewmodel.CalmViewModel
import com.bharath.studypulseai.presentation.viewmodel.StudyViewModel
import com.bharath.studypulseai.ui.theme.CalmWeekTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = StudyPulseDatabase.getInstance(this)
        val preferences = CalmPreferences(this)
        val studyRepository = StudyRepository(db.studyNoteDao())
        val calmRepository = CalmRepository(
            stressCheckInDao = db.stressCheckInDao(),
            studyNoteDao = db.studyNoteDao(),
            breathingSessionDao = db.breathingSessionDao(),
            stressAssessmentDao = db.stressAssessmentDao(),
            preferences = preferences,
        )

        setContent {
            CalmWeekTheme {
                val studyViewModel: StudyViewModel = viewModel(
                    factory = StudyViewModel.Factory(studyRepository)
                )
                val calmViewModel: CalmViewModel = viewModel(
                    factory = CalmViewModel.Factory(calmRepository)
                )
                val breathingViewModel: BreathingViewModel = viewModel(
                    factory = BreathingViewModel.Factory(calmRepository)
                )
                CalmWeekApp(
                    studyViewModel = studyViewModel,
                    calmViewModel = calmViewModel,
                    breathingViewModel = breathingViewModel,
                )
            }
        }
    }
}
