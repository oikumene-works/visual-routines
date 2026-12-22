package io.github.ewoc2026.visualroutines

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Keep the 0.3.0 fixture frozen and allow only the reviewed change to the salad instruction. */
internal fun assertRevisedEnglishExamples(examples: List<Routine>) {
    val expected = PublishedExampleCatalog.all.map { routine ->
        routine.copy(steps = routine.steps.map { step ->
            if (step.id == "chickpea-salad-bowl-step-6") step.copy(instruction = "Add the prepared salad to the bowl.")
            else step
        })
    }
    assertEquals(expected, examples)
}

/** Checks the resource boundary against released content and real saved copies/progress. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BundledRoutineResourcesTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val file get() = JsonRoutineStore.appPrivateFile(app.filesDir)

    private fun freshState() = testState(
        app,
        JsonRoutineRepository(JsonRoutineStore(file), resourceExamples()),
    )

    private fun checkEnglishCatalog() {
        val examples = resourceExamples()
        val linen = examples.first()
        assertEquals("change-bed-linen", linen.id)
        assertEquals(prefilledCreateRoutineDraft.title, linen.name)
        assertEquals((1..9).map { "change-bed-linen-step-$it" }, linen.steps.map { it.id })
        assertEquals(prefilledCreateRoutineDraft.steps, linen.steps.map {
            RoutineStepContent(it.instruction, it.supportingInstruction, image = it.image)
        })
        linen.steps.mapNotNull { it.image }.forEach { assertNotNull(BundledImageLibrary.resolve(it)) }
        assertRevisedEnglishExamples(examples.drop(1))
        assertEquals(examples, app.routineRepository.loadCatalog().routines)
        assertFalse(file.exists())
    }

    @Test fun illustratedExamplePrecedesTheRevisedEnglishExamples() = checkEnglishCatalog()

    @Test @Config(qualifiers = "sv-rSE")
    fun untranslatedDeviceLanguageStillLoadsTheCompleteEnglishCatalog() = checkEnglishCatalog()

    @Test
    fun bundledCookingRoutineIsAvailableForRealUseTesting() {
        val routine = resourceExamples().first { it.id == "chickpea-salad-bowl" }

        assertEquals("Chickpea salad bowl", routine.name)
        assertEquals(10, routine.steps.size)
        assertEquals("Open the chickpea container.", routine.steps[2].instruction)
    }

    @Test fun rewordingAnExamplePreservesThePausedStepAndAnOlderPersonalCopy() {
        val original = PublishedExampleCatalog.all.single { it.id == "chickpea-salad-bowl" }
        val copyId = java.util.UUID.randomUUID().toString()
        app.seedLegacyRoutine(copyId, "My salad", original.steps.map { RoutineStepContent(it.instruction) })
        val bytes = file.readBytes()
        val cursor = original.steps[5].id
        app.seedLegacy(ActiveSession(original.id, cursor, bundledContentLanguage = "en"))
        val state = freshState()
        state.continueRoutine()
        assertEquals(cursor, state.activeSession?.currentStepId)
        assertEquals("Add the prepared salad to the bowl.", state.routine(original.id).steps.single { it.id == cursor }.instruction)
        assertEquals(original.steps[5].instruction, state.routine(copyId).steps[5].instruction)
        assertArrayEquals(bytes, file.readBytes())
    }

    @Test
    fun bundledCleaningRoutineUsesConcreteRealUseWording() {
        val routine = resourceExamples().first { it.id == "clean-a-room" }

        assertEquals("Clean a room", routine.name)
        assertEquals(8, routine.steps.size)
        assertEquals("Clear the floor for vacuuming.", routine.steps[1].instruction)
        assertEquals("Put the vacuum cleaner away.", routine.steps.last().instruction)
    }

    @Test fun savedCopiesAndPausedProgressSurviveReloadingTheResourceCatalog() {
        for (example in resourceExamples()) {
            val state = freshState()
            state.startRoutine(example.id)
            state.done()
            state.skip()
            state.confirmPause()
            val progress = state.progress.runs.getValue(example.id).session

            val copyName = example.name + " (copy)"
            state.openRoutineCopy(example.id)
            val draft = (state.screen as AppScreen.CreateRoutine).draft
            assertTrue(state.createRoutine(draft.title, draft.steps))
            val stored = file.readBytes()

            val restored = freshState()
            val copy = restored.routines.single { it.name == copyName }
            assertTrue(copy.id in restored.userRoutineIds)
            assertNotEquals(example.id, copy.id)
            assertEquals(RoutineReadingLanguage.English, copy.readingLanguage)
            assertEquals(example.steps, copy.steps.mapIndexed { index, step ->
                step.copy(id = example.steps[index].id)
            })
            assertEquals(draft.steps.map { it.id }, copy.steps.map { it.id })
            assertTrue(copy.steps.none { step -> example.steps.any { it.id == step.id } })
            assertEquals(resourceExamples(), restored.exampleRoutines)
            val selected = restored.progress.runs.getValue(example.id)
            assertEquals(progress, selected.session)
            restored.continueRoutine(selected)
            assertEquals(AppScreen.Runner, restored.screen)
            assertEquals(example.steps[2].id, restored.activeSession?.currentStepId)
            assertEquals(mapOf(example.steps[0].id to StepStatus.DONE,
                example.steps[1].id to StepStatus.SKIPPED), restored.activeSession?.statuses)
            assertArrayEquals(stored, file.readBytes())
        }
    }
}
