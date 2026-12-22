package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uses real progress and routine stores with synthetic language-specific example catalogs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BundledRunLanguageTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val preferences get() = app.getSharedPreferences("active_routine", Context.MODE_PRIVATE)
    private val source = TestBundledLanguages()
    private val example get() = source.english.first()

    @Test fun eitherStartingLanguageSurvivesPauseReloadAndFurtherProgress() {
        for (startingLanguage in listOf("en", "fi")) {
            ProgressStore.appPrivateFile(app.filesDir).delete()
            preferences.edit().clear().commit()
            source.selectedLanguage = startingLanguage
            val original = source.current().routines.first()
            val state = source.freshState(app)
            state.startRoutine(example.id)
            state.done()
            state.skip()
            source.selectedLanguage = if (startingLanguage == "en") "fi" else "en"
            state.confirmPause()
            assertEquals(original, state.routine(example.id))
            val saved = requireNotNull(state.activeSession)
            assertEquals(startingLanguage, saved.bundledContentLanguage)
            assertEquals(startingLanguage, app.savedRuns().getValue(example.id).session.bundledContentLanguage)
            val before = app.savedRuns()

            val restored = source.freshState(app)
            assertEquals(before, app.savedRuns())
            assertEquals(source.current().routines, restored.exampleRoutines)
            assertEquals(original, restored.routine(example.id))
            assertEquals(saved, restored.activeSession)
            restored.continueRoutine()
            assertEquals(AppScreen.Runner, restored.screen)
            restored.previous()
            restored.done()
            val updated = saved.copy(statuses = saved.statuses + (original.steps[1].id to StepStatus.DONE))
            assertEquals(updated, source.freshState(app).activeSession)
            assertEquals(original, source.freshState(app).routine(example.id))
        }
    }

    @Test fun completionKeepsTheOldNameButRepeatStartsInTheCurrentLanguage() {
        val state = source.freshState(app)
        state.startRoutine(example.id)
        source.selectedLanguage = "fi"
        repeat(example.steps.size) { state.done() }

        assertEquals(AppScreen.Complete(example.id), state.screen)
        assertEquals(example, state.routine(example.id))
        assertNull(state.activeSession)
        assertTrue(preferences.all.isEmpty())
        state.runAgain(example.id)
        assertEquals(source.finnish.first(), state.routine(example.id))
        assertEquals(ActiveSession(example.id, example.steps.first().id, bundledContentLanguage = "fi"), state.activeSession)
        assertEquals(state.activeSession, source.freshState(app).activeSession)
    }

    @Test fun aSecondRunAndItsDiscardPreserveTheFirstLanguage() {
        val state = source.freshState(app)
        state.startRoutine(example.id)
        state.done()
        val saved = state.activeSession
        source.selectedLanguage = "fi"
        val replacement = source.finnish.last()
        state.confirmPause()
        state.startRoutine(replacement.id)
        assertNull(state.dialog)
        assertEquals(saved, state.progress.runs[example.id]?.session)
        assertEquals(example, state.routine(example.id))
        assertEquals("fi", state.activeSession?.bundledContentLanguage)
        assertEquals(replacement, state.routine(replacement.id))
        state.confirmPause()
        state.requestReset(state.progress.runs.getValue(replacement.id))
        state.confirmReset(state.dialog as AppDialog.Reset)
        assertEquals(saved, app.savedRuns().values.single().session)
        assertTrue(preferences.all.isEmpty())
        source.selectedLanguage = "en"
        state.startRoutine(replacement.id)
        assertEquals("en", state.activeSession?.bundledContentLanguage)
        assertEquals(source.english.last(), state.routine(replacement.id))
    }

    @Test fun legacyIdSnapshotImportsInEnglishAndPreservesBothMarks() {
        assertTrue(preferences.edit().putString("routine_id", example.id)
            .putString("current_step_id", example.steps[2].id)
            .putStringSet("done_step_ids", setOf(example.steps[0].id))
            .putStringSet("skipped_step_ids", setOf(example.steps[1].id)).commit())
        source.selectedLanguage = "fi"
        val state = source.freshState(app)
        assertEquals(example, state.routine(example.id))
        assertEquals(ActiveSession(example.id, example.steps[2].id, mapOf(
            example.steps[0].id to StepStatus.DONE, example.steps[1].id to StepStatus.SKIPPED,
        ), "en"), state.activeSession)
        state.continueRoutine()
        assertTrue(preferences.all.isEmpty())
        state.skip()
        assertEquals(example, source.freshState(app).routine(example.id))
        assertEquals(example.steps[3].id, source.freshState(app).activeSession?.currentStepId)
    }

    @Test fun legacyIndexSnapshotStillMigratesAndResumesInEnglish() {
        assertTrue(preferences.edit().putString("routine_id", example.id).putInt("current_step", 2)
            .putStringSet("done_steps", setOf("0")).putStringSet("skipped_steps", setOf("1")).commit())
        source.selectedLanguage = "fi"
        val state = source.freshState(app)
        assertEquals(example, state.routine(example.id))
        assertEquals(ActiveSession(example.id, example.steps[2].id, mapOf(
            example.steps[0].id to StepStatus.DONE, example.steps[1].id to StepStatus.SKIPPED,
        ), "en"), state.activeSession)
        assertFalse(preferences.contains("current_step"))
        val migrated = preferences.all.toMap()
        assertEquals(state.activeSession, source.freshState(app).activeSession)
        assertEquals(migrated, preferences.all)
    }

    @Test fun unavailableLanguagePreservesTheSnapshotInsteadOfSwitchingItsContent() {
        for (language in listOf("", "zz", "FI")) {
            assertTrue(preferences.edit().clear().putString("routine_id", example.id)
                .putString("current_step_id", example.steps[1].id)
                .putString("bundled_content_language", language).commit())
            val before = preferences.all.toMap()
            val state = source.freshState(app)
            assertEquals(AppScreen.Home, state.screen)
            assertNull(state.activeSession)
            assertEquals(before, preferences.all)
        }
    }

    @Test fun copyUsesTheDisplayedCatalogAndPersonalProgressHasNoBundledLanguage() {
        source.freshState(app).apply { startRoutine(example.id); done(); confirmPause() }
        source.selectedLanguage = "fi"
        val state = source.freshState(app)
        assertEquals(example, state.routine(example.id))
        val displayed = state.exampleRoutines.first()
        assertEquals(source.finnish.first(), displayed)
        state.openRoutineCopy(displayed.id)
        val draft = (state.screen as AppScreen.CreateRoutine).draft
        assertTrue(state.createRoutine(draft.title, draft.steps))
        val copy = state.routines.single { it.id in state.userRoutineIds }
        assertEquals(displayed.steps.map { it.instruction }, copy.steps.map { it.instruction })
        state.startRoutine(copy.id)
        state.done()
        val progress = state.activeSession
        assertNull(progress?.bundledContentLanguage)
        assertFalse(preferences.contains("bundled_content_language"))
        source.selectedLanguage = "en"
        val restored = source.freshState(app)
        assertEquals(copy, restored.routine(copy.id))
        assertEquals(progress, restored.progress.runs.getValue(copy.id).session)
    }

    @Test @Config(qualifiers = "sv-rSE")
    fun productionFallbackRecordsEnglishRatherThanTheUnsupportedDeviceLanguage() {
        val state = VisualRoutinesViewModel.Factory(app).create(VisualRoutinesViewModel::class.java).state.awaitProgress()
        state.startRoutine(example.id)
        state.awaitProgress()
        assertEquals(example, state.routine(example.id))
        assertEquals("en", state.activeSession?.bundledContentLanguage)
        assertEquals("en", app.savedRuns().getValue(example.id).session.bundledContentLanguage)
    }
}
