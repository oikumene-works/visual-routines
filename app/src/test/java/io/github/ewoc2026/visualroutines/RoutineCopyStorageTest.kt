package io.github.ewoc2026.visualroutines

import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reopen the production documents to distinguish persistent isolation from in-memory defaults. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 35], qualifiers = "fi-rFI")
class RoutineCopyStorageTest {
    private val f = ProgressFixture()
    private val app = f.context as VisualRoutinesApplication
    private val repository = app.routineRepository
    private fun fresh() = testState(app, repository)
    private fun uuid() = UUID.randomUUID().toString()

    @Test fun pausedSourceKeepsItsRunRecordedAndPendingCompletionsAndRetention() {
        val source = uuid()
        val steps = listOf(
            RoutineStepContent("Nouse.", "Ota rauhassa.", image = RoutineStepImage(
                RoutineImageSource.BUNDLED, "bed-linen-remove-sheet",
                RoutineImageSemanticRole.INFORMATIVE, "Lakana nostetaan patjalta.",
            )),
            RoutineStepContent("Pukeudu."),
        )
        repository.createRoutine(source, "Aamutoimet", steps, RoutineReadingLanguage.Finnish)
        repository.createRoutine(uuid(), "AAMUTOIMET (KOPIO)", steps)
        val store = JsonRoutineStore(JsonRoutineStore.appPrivateFile(app.filesDir))
        val before = store.load().routines
        val initial = fresh()
        initial.startRoutine(source)
        initial.done()
        initial.confirmPause()
        val run = initial.progress.runs.getValue(source)
        val today = HistoryClock.Device.today()
        val policy = RecordingPolicy(source, true, 365, today)
        val pending = Completion(uuid(), source, today)
        val recorded = Completion(uuid(), source, today)
        val settings = File(app.filesDir, "recording.json")
        val history = File(app.filesDir, "history.json")
        settings.writeText(Json.encodeToString(RecordingFile(1, listOf(policy), listOf(pending))))
        history.writeText(Json.encodeToString(HistoryFile(1, listOf(recorded))))
        val originals = listOf(f.file, settings, history).associateWith { it.readBytes() }

        val state = fresh()
        assertFalse(state.canEdit(source))
        state.openRoutineCopy(source)
        val screen = state.screen as AppScreen.CreateRoutine
        assertEquals("Aamutoimet (kopio 2)", screen.draft.title)
        assertEquals(before, store.load().routines)
        assertTrue(state.createRoutine(screen.draft.title, screen.draft.steps))
        val restarted = fresh()
        val original = restarted.routine(source)
        val copy = restarted.routine(screen.routineId)
        assertEquals(before, store.load().routines.dropLast(1))
        assertEquals(before.map { it.id } + copy.id, restarted.personalChoices.map { it.id })
        assertEquals(screen.draft.title, copy.name)
        assertEquals(original.readingLanguage, copy.readingLanguage)
        assertEquals(screen.draft.steps.map { it.id }, copy.steps.map { it.id })
        assertTrue(copy.steps.none { step -> original.steps.any { it.id == step.id } })
        assertEquals(original.steps, copy.steps.mapIndexed { i, step -> step.copy(id = original.steps[i].id) })
        assertEquals(listOf(run), restarted.unfinishedRuns)
        assertNull(restarted.currentRun)
        val snapshot = requireNotNull(restarted.progress.historySnapshot)
        val expected = RoutineRecords(source, policy, listOf(recorded), listOf(pending))
        assertEquals(expected, snapshot.records(source))
        val empty = requireNotNull(snapshot.records(copy.id))
        assertEquals(RoutineRecords(copy.id, null, emptyList(), emptyList()), empty)
        assertFalse(empty.enabled)
        assertEquals(90, empty.suggestedDays)
        originals.forEach { (document, bytes) -> assertArrayEquals(bytes, document.readBytes()) }

        runBlocking { assertTrue(app.historyStore.enable(copy.id, 90)) }
        val changed = requireNotNull(fresh().progress.historySnapshot)
        assertEquals(expected, changed.records(source))
        assertEquals(90, changed.records(copy.id)!!.policy!!.keepDays)
    }
}
