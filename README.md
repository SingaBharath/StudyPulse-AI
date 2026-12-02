# CalmWeek

**CalmWeek** is an offline-first Android exam-week wellness and study companion built in Kotlin and Jetpack Compose (Material 3). Refactored from *StudyPulse AI*, CalmWeek pairs structured syllabus revision and input-driven AI flashcards with an 8-question Stress Assessment, burnout-aware study pacing, a guided Breathing Studio (`4-7-8`, `Box 4-4-4-4`, `Calm 5-5`), 7-day wellness insights, and instant campus wellness support.

---

## Download APK

- Go to the **[GitHub Releases](https://github.com/SingaBharath/StudyPulse-AI/releases)** page and download **`CalmWeek-v4.1.0-debug.apk`** (~19 MB).
- Do not download `output-metadata.json` or `redirect.txt`—those are small build metadata files (~1 KB), not the installer.

---

## Key Features

### 1. Study — Notes, AI Flashcards & Due Today Checkpoints
- **Input-Driven AI Flashcard Pipeline**: Runs behind `StudyPlanGenerator` on `Dispatchers.IO`—supports Gemini API (key read from `local.properties` via `BuildConfig.GEMINI_API_KEY`) with an offline TF-based keyword/sentence extractor (`PacingEngine`) fallback that uses **only** the user's subject and notes.
- **Due Today & Overdue Checklists**: Timezone-local `dueDate` queries with interactive checkboxes, `"X of Y done"` progress bar, Snackbar Undo via `SharedFlow`, `"All done for today"` celebration state, and Material 3 `DatePickerDialog` on create/edit.
- **Pinning & Filtering**: Pin priority topics to the top across all sort orders with animated `LazyColumn` placement, filter (`All`, `Pending`, `Mastered`, `Pinned`, `Due Today`), and debounced search.

### 2. CalmWeek — 8-Question Stress Q&A & Burnout-Aware Pacing
- **Wizard Assessment**: 8 student-friendly questions (including reverse-scored rest/self-care) scored `0–32` and normalized to levels `1–5` (`Calm` → `Very high`), saved to Room (`StressAssessment` + compatible `StressCheckIn`).
- **Actionable Result Screen**: Animated circular score gauge, `"This is a self-check, not a diagnosis."` disclaimer, `"What's driving your stress"` top-3 chips, level-specific guidance, and non-alarming **LPU Student Counseling & Wellness Cell** + **Tele-MANAS (`14416`, `ACTION_DIAL`)** support card when level is `5` or 5+ questions are answered `"Very often"`.
- **Burnout-Aware Pacing**: Generates tailored study blocks (`25-min sprints` for High risk, `40-min active recall` for Moderate, `50-min deep focus` for Low) using only topics matching the chosen subject.

### 3. Breathing Studio (`BreathingScreen`)
- Techniques: **`4-7-8`** (default), **`Box 4-4-4-4`**, and **`Calm 5-5`** with selectable **1 / 2 / 5 min** sessions.
- Layered Canvas concentric orb (`Animatable` + `graphicsLayer` + `drawBehind`), phase-animated vertical gradients, circular phase progress arc, exhale ripples, pre-session `3-2-1` `"Get comfortable"` countdown, auto-dimming controls, haptic feedback, optional sound toggle, `FLAG_KEEP_SCREEN_ON`, background `ON_STOP` auto-pause, TalkBack `LiveRegionMode.Polite`, and reduce-motion fade fallback.
- Completion card with 5 mood ratings saved to Room (`BreathingSession`) and reactive `"This week: X sessions, Y min"` streak summary.

### 4. Insights — 7-Day Stress Trend, Weekly Goal & Daily Reminder
- Custom Compose `Canvas` 7-day stress score line chart with point labels, Best Day & Toughest Day highlights, and `"Your stress dropped X% vs. last check-in"` delta banner.
- **Weekly Stress Goal**: Pick a target level and receive a gentle nudge when the last 2 consecutive assessments exceed it.
- **Daily Check-In Reminder**: Optional toggle backed by `WorkManager` (`DailyCheckInWorker`) with Android 13+ `POST_NOTIFICATIONS` permission handling.

---

## Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────────┐
│                             UI (Jetpack Compose)                        │
│  CalmWeekApp (NavigationBar: Study / CalmWeek / Breathe / Insights)     │
│   ├── HomeScreen (StudyUiState, Due Today/Overdue, Pin animations)      │
│   ├── CalmWeekScreen (Stress Q&A Wizard, Result, Burnout-Aware Plan)    │
│   ├── BreathingScreen (Canvas Orb, Gradients, Mood Rating)              │
│   └── InsightsScreen (7-Day Chart, Weekly Goal, WorkManager Reminder)   │
└───────────────┬──────────────────────────┬──────────────────┬───────────┘
                │ StateFlow / SharedFlow   │                  │
                ▼                          ▼                  ▼
       StudyViewModel               CalmViewModel      BreathingViewModel
                │                          │                  │
                ▼                          └────────┬─────────┘
         StudyRepository                            ▼
     (Notes, Due Today, AI)                  CalmRepository
                │                      (Assessments, Check-Ins, Breathing)
                └──────────────────┬────────────────┘
                                   ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                    Room Database (v6, Offline-First)                    │
│  StudyPulseDatabase (Migrations 1→2→3→4→5→6)                            │
│   ├── StudyNoteDao        ──▶ study_notes                               │
│   ├── StressCheckInDao    ──▶ stress_check_ins                          │
│   ├── StressAssessmentDao ──▶ stress_assessments                        │
│   └── BreathingSessionDao ──▶ breathing_sessions                        │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## CSE226 Unit Mapping

| CSE226 Unit | Concepts | Implementation in CalmWeek |
|---|---|---|
| **Unit I — Jetpack Compose UI & Navigation** | Material 3 theme, `NavigationBar`, `LazyColumn` (`animateItem`), `ModalBottomSheet`, `DatePickerDialog`, `AnimatedVisibility`, `AlertDialog`, `Canvas`, `graphicsLayer`, `drawBehind` | `CalmWeekTheme`, `CalmWeekApp`, `HomeScreen`, `CalmWeekScreen`, `BreathingScreen`, `InsightsScreen`, `StressTrendChart` |
| **Unit II — Lifecycle, Coroutines & State Management** | `ViewModel`, `viewModelScope`, single immutable UI state `StateFlow`, `SharedFlow` events, `collectAsStateWithLifecycle`, `DisposableEffect`, `Dispatchers.IO`, `WorkManager` | `StudyViewModel`, `CalmViewModel`, `BreathingViewModel`, `PacingEngine`, `DailyCheckInWorker` |
| **Unit III — Architecture & Repository Pattern** | Clean MVVM (`UI → ViewModel → Repository → Room`), `StudyPlanGenerator` interface (`GeminiStudyPlanGenerator` + `PacingEngine` fallback), `StressScoringEngine`, manual DI | `StudyRepository`, `CalmRepository`, `CalmStudyHelper`, `AiJsonParser`, `MainActivity` |
| **Unit IV — Room Persistence & Migrations** | `@Entity`, `@Dao` with `Flow` queries, `@Database` singleton, explicit `Migration(1→2→3→4→5→6)` with `MigrationTestHelper` verification | `StudyNoteEntity`, `StressCheckIn`, `StressAssessment`, `BreathingSession`, `StudyPulseDatabase`, `DatabaseMigrationTest` |

---

## Build & Run Steps

### Prerequisites
- Android Studio Ladybug / Meerkat or newer
- JDK 17 or Android Studio JBR
- Android SDK 35+ (`compileSdk = 37`, `minSdk = 24`)

### Build from CLI (Windows PowerShell)
```powershell
git clone https://github.com/SingaBharath/StudyPulse-AI.git CalmWeek
cd CalmWeek
.\gradlew.bat assembleDebug
```
*(Cloning with `CalmWeek` at the end names the local folder `CalmWeek` directly.)*

### Run Unit Tests
```powershell
.\gradlew.bat testDebugUnitTest
```

### Optional Gemini API Configuration
Add to `local.properties` (excluded from Git):
```properties
GEMINI_API_KEY=your_api_key_here
```
And declare `<uses-permission android:name="android.permission.INTERNET" />` in `AndroidManifest.xml` if testing live remote calls; otherwise CalmWeek runs 100% offline via `PacingEngine`.
