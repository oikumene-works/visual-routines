package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Uses the production catalogs, preferences and document across changes to Android's resources. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fi-rFI")
class BilingualExamplesTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val source get() = app.bundledRoutineContent
    private val file get() = JsonRoutineStore.appPrivateFile(app.filesDir)
    private val progress get() = app.savedRuns()

    private fun freshState() = VisualRoutinesViewModel.Factory(app).create(VisualRoutinesViewModel::class.java).state.awaitProgress()

    private fun switchTo(language: String, state: VisualRoutinesState) {
        RuntimeEnvironment.setQualifiers(if (language == "fi") "fi-rFI" else "en-rGB")
        state.refreshBundledContent()
        assertEquals(language, source.current().languageTag)
        assertEquals(resourceExamples(), state.exampleRoutines)
        assertEquals(state.routines, app.routineRepository.loadCatalog().routines)
    }

    @Test fun allActionsAreTranslatedWithTheSameKeysAndImageRoles() {
        val finnish = source.current()
        assertEquals("fi", finnish.languageTag)
        assertEquals(resourceExamples(), finnish.routines)
        assertEquals(listOf("Liinavaatteiden vaihto", "Harjoitukseen valmistautuminen",
            "Huoneen siivous", "Kikhernesalaatti"), finnish.routines.map { it.name })
        val english = requireNotNull(source.inLanguage("en"))
        assertRevisedEnglishExamples(english.drop(1))
        assertEquals("Change bed linen", english.first().name)
        assertEquals(english.map { it.id }, finnish.routines.map { it.id })
        for ((original, translated) in english.zip(finnish.routines)) {
            assertEquals(original.steps.map { it.id }, translated.steps.map { it.id })
            for ((en, fi) in original.steps.zip(translated.steps)) {
                assertNotEquals(en.instruction, fi.instruction)
                assertTrue(fi.instruction.isNotBlank())
                assertEquals(en.supportingInstruction, fi.supportingInstruction)
                assertEquals(en.image?.copy(descriptionOverride = null), fi.image?.copy(descriptionOverride = null))
                if (en.image?.descriptionOverride == null) assertNull(fi.image?.descriptionOverride)
                else assertFalse(fi.image?.descriptionOverride.isNullOrBlank())
            }
        }
        assertNull(source.inLanguage("sv"))
        assertNull(source.inLanguage("FI"))
    }

    @Test fun bothDirectionsKeepRunsAndRefreshNewChoicesWithoutWritingProgress() {
        val state = freshState()
        for ((from, to) in listOf("fi" to "en", "en" to "fi")) {
            for (original in requireNotNull(source.inLanguage(from))) {
                switchTo(from, state)
                state.startRoutine(original.id)
                state.awaitProgress()
                state.done()
                state.awaitProgress()
                state.skip()
                state.awaitProgress()
                state.confirmPause()
                val session = requireNotNull(state.activeSession)
                assertEquals(from, session.bundledContentLanguage)
                val before = progress
                switchTo(to, state)
                assertEquals(original, state.routine(original.id))
                assertEquals(session, state.activeSession)
                assertEquals(original, freshState().routine(original.id))
                assertEquals(before, progress)
                state.continueRoutine()
                repeat(original.steps.size - 2) { state.done(); state.awaitProgress() }
                assertEquals(AppScreen.Complete(original.id), state.screen)
                assertEquals(original, state.routine(original.id))
                state.runAgain(original.id)
                state.awaitProgress()
                assertEquals(to, state.activeSession?.bundledContentLanguage)
                assertEquals(state.exampleRoutines.single { it.id == original.id }, state.routine(original.id))
                state.confirmPause()
                state.requestReset(state.unfinishedRuns.single())
                state.confirmReset(state.dialog as AppDialog.Reset)
                state.awaitProgress()
            }
        }
        assertFalse(file.exists())
    }

    @Test fun sharedCopyUsesTheCurrentSuffixAndKeepsTheOriginalReadingLanguage() {
        val state = freshState()
        state.updateShowExampleRoutines(false)
        val example = state.exampleRoutines.first()
        assertTrue(state.homeRoutines.isEmpty())
        state.openRoutineCopy(example.id)
        val first = state.screen as AppScreen.CreateRoutine
        assertEquals("Liinavaatteiden vaihto (kopio)", first.draft.title)
        assertTrue(state.createRoutine("Aamutoimet", first.draft.steps))
        switchTo("en", state)
        state.openRoutineCopy(first.routineId)
        val second = state.screen as AppScreen.CreateRoutine
        assertEquals("Aamutoimet (copy)", second.draft.title)
        assertEquals(RoutineReadingLanguage.Finnish, second.draft.readingLanguage)
        switchTo("fi", state)
        assertSame(second, state.screen)
        assertTrue(state.createRoutine(second.draft.title, second.draft.steps))
        val copy = freshState().routine(second.routineId)
        assertEquals("Aamutoimet (copy)", copy.name)
        assertEquals(RoutineReadingLanguage.Finnish, copy.readingLanguage)
        assertEquals(example.steps.map { it.instruction }, copy.steps.map { it.instruction })
    }

    @Test fun aCopyKeepsTheChosenLanguageAcrossAnEditorSwitchAndSubsequentSaves() {
        val state = freshState()
        switchTo("en", state)
        val original = state.exampleRoutines.first()
        state.startRoutine(original.id)
        state.awaitProgress()
        state.done()
        state.awaitProgress()
        state.confirmPause()
        val paused = progress
        state.openCopyChooser()
        switchTo("fi", state)
        assertEquals(AppScreen.ChooseRoutine, state.screen)
        val example = state.exampleRoutines.first()
        state.openRoutineCopy(example.id)
        val editor = state.screen as AppScreen.CreateRoutine
        val draft = editor.draft
        assertEquals("Liinavaatteiden vaihto (kopio)", draft.title)
        assertEquals(RoutineReadingLanguage.Finnish, draft.readingLanguage)
        switchTo("en", state)
        assertEquals(editor, state.screen)
        assertFalse(file.exists())
        assertTrue(state.createRoutine(draft.title, draft.steps))
        assertEquals(original, state.routine(original.id))
        assertEquals(paused, progress)
        val bytes = file.readBytes()
        val saved = state.routines.single { it.id in state.userRoutineIds }
        assertEquals(draft.title, saved.name)
        assertEquals(draft.readingLanguage, saved.readingLanguage)
        assertEquals(example.steps, saved.steps.mapIndexed { i, step -> step.copy(id = example.steps[i].id) })
        switchTo("fi", state)
        assertEquals(saved, state.homeRoutines.first())
        assertEquals(saved, freshState().routine(saved.id))
        assertEquals(original, state.routine(original.id))
        assertEquals(paused, progress)
        assertArrayEquals(bytes, file.readBytes())
    }

    @Test fun untaggedProgressStillUsesEnglishWithTheFinnishCatalog() {
        val exercise = PublishedExampleCatalog.all.first()
        val session = ActiveSession(exercise.id, exercise.steps[2].id,
            mapOf(exercise.steps[0].id to StepStatus.DONE, exercise.steps[1].id to StepStatus.SKIPPED))
        app.seedLegacy(session)
        assertFalse(app.getSharedPreferences("active_routine", Context.MODE_PRIVATE).contains("bundled_content_language"))
        val restored = freshState()
        assertEquals(session.copy(bundledContentLanguage = "en"), restored.activeSession)
        assertEquals(exercise, restored.routine(exercise.id))
        assertNotEquals(exercise.name, restored.exampleRoutines.single { it.id == exercise.id }.name)
        assertEquals(restored.activeSession, progress.getValue(exercise.id).session)
    }
}
