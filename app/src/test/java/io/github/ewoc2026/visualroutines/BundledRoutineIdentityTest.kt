package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Exercises persisted progress against changed bundled content, without changing production text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BundledRoutineIdentityTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val preferences get() = app.getSharedPreferences("active_routine", Context.MODE_PRIVATE)

    private fun freshState(examples: List<Routine> = resourceExamples()) = testState(
        app,
        JsonRoutineRepository(JsonRoutineStore(JsonRoutineStore.appPrivateFile(app.filesDir)), examples),
    )

    private fun savedProgress(routine: Routine) = ActiveSession(
        routine.id, routine.steps[2].id,
        mapOf(routine.steps[0].id to StepStatus.DONE, routine.steps[1].id to StepStatus.SKIPPED), "en",
    )

    private fun resumeChangedExample(original: Routine, updated: Routine): VisualRoutinesState {
        val saved = savedProgress(original)
        ProgressStore.appPrivateFile(app.filesDir).delete()
        app.seedLegacy(saved)
        val state = freshState(listOf(updated))
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(saved, state.activeSession)
        state.continueRoutine()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(saved, state.activeSession)
        assertTrue(preferences.all.isEmpty())
        return state
    }

    @Test fun publishedSnapshotsStillResumeEveryStepAfterImport() {
        // The 0.3.0 compatibility fixture describes persisted IDs, not future display positions.
        val releasedCounts = mapOf("prepare-for-exercise" to 8, "clean-a-room" to 8, "chickpea-salad-bowl" to 10)
        for ((routineId, count) in releasedCounts) {
            val routine = resourceExamples().single { it.id == routineId }
            val stepIds = routine.steps.map { it.id }
            assertEquals(stepIds.size, stepIds.toSet().size)
            for (number in 1..count) {
                val cursor = "$routineId-step-$number"
                val done = if (number > 1) setOf("$routineId-step-1") else emptySet()
                val skipped = if (number > 2) setOf("$routineId-step-2") else emptySet()
                assertTrue(preferences.edit().clear().putString("routine_id", routineId)
                    .putString("current_step_id", cursor).putStringSet("done_step_ids", done)
                    .putStringSet("skipped_step_ids", skipped).commit())
                ProgressStore.appPrivateFile(app.filesDir).delete()

                val state = freshState()
                state.continueRoutine()

                assertEquals(AppScreen.Runner, state.screen)
                assertEquals(ActiveSession(routineId, cursor,
                    done.associateWith { StepStatus.DONE } + skipped.associateWith { StepStatus.SKIPPED }, "en"),
                    state.activeSession)
                assertTrue(stepIds.contains(cursor))
                assertTrue(preferences.all.isEmpty())
            }
        }
    }

    @Test fun changedExampleWordingKeepsThePausedCursorAndBothStatusKinds() {
        for (original in resourceExamples()) {
            val updated = original.copy(
                name = "Reworded example",
                steps = original.steps.map { it.copy(instruction = "Reworded: ${it.instruction}") },
            )
            val state = resumeChangedExample(original, updated)
            val current = state.routine(original.id).steps.single { it.id == state.activeSession!!.currentStepId }
            assertEquals("Reworded: ${original.steps[2].instruction}", current.instruction)
            assertEquals(updated.name, state.routine(original.id).name)
        }
    }

    @Test fun anInsertedStepHasNoInheritedStatusAndCanBeReachedBeforeTheSavedCursor() {
        for (original in resourceExamples()) {
            val added = RoutineStep("${original.id}-added-action", "A newly inserted action.")
            val updated = original.copy(steps = original.steps.take(2) + added + original.steps.drop(2))
            val state = resumeChangedExample(original, updated)
            assertEquals(3, updated.stepIndex(state.activeSession!!.currentStepId))
            assertFalse(state.activeSession!!.statuses.containsKey(added.id))

            state.previous()
            assertEquals(added.id, state.activeSession!!.currentStepId)
            state.done()
            val expected = savedProgress(original).copy(
                statuses = savedProgress(original).statuses + (added.id to StepStatus.DONE),
            )
            assertEquals(expected, state.activeSession)
            assertEquals(expected, freshState(listOf(updated)).activeSession)
        }
    }

    @Test fun reorderingMovesTheCursorAndMarksWithTheirActionsAndUsesTheNewNextStep() {
        for (original in resourceExamples()) {
            val updated = original.copy(steps = listOf(original.steps[1], original.steps[2], original.steps[0]) +
                original.steps.drop(3))
            val state = resumeChangedExample(original, updated)
            assertEquals(1, updated.stepIndex(state.activeSession!!.currentStepId))
            assertEquals(StepStatus.SKIPPED, state.activeSession!!.statuses[updated.steps[0].id])
            assertEquals(StepStatus.DONE, state.activeSession!!.statuses[updated.steps[2].id])

            state.skip()
            val expected = savedProgress(original).copy(
                currentStepId = original.steps[0].id,
                statuses = savedProgress(original).statuses + (original.steps[2].id to StepStatus.SKIPPED),
            )
            assertEquals(expected, state.activeSession)
            assertEquals(expected, freshState(listOf(updated)).activeSession)
        }
    }

    @Test fun legacyIndexSnapshotsStillMigrateToThePublishedIdsInTheUnchangedCatalog() {
        for (routine in resourceExamples()) {
            ProgressStore.appPrivateFile(app.filesDir).delete()
            assertTrue(preferences.edit().clear().putString("routine_id", routine.id)
                .putInt("current_step", 2).putStringSet("done_steps", setOf("0"))
                .putStringSet("skipped_steps", setOf("1")).commit())
            val expected = ActiveSession(routine.id, "${routine.id}-step-3", mapOf(
                "${routine.id}-step-1" to StepStatus.DONE, "${routine.id}-step-2" to StepStatus.SKIPPED,
            ), "en")

            assertEquals(expected, freshState().activeSession)
            assertEquals(expected.currentStepId, app.savedRuns().values.single().session.currentStepId)
            assertFalse(preferences.contains("current_step"))
            val migrated = preferences.all.toMap()
            assertEquals(expected, freshState().activeSession)
            assertEquals(migrated, preferences.all)
        }
    }
}
