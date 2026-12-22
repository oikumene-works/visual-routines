package io.github.ewoc2026.visualroutines

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Synthetic 0.3.0 storage and a later multi-run catalog. No installed application is touched. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 35])
class RoutineNameUpgradeTest {
    private val f = ProgressFixture()
    private val app = f.context as VisualRoutinesApplication
    private val file = JsonRoutineStore.appPrivateFile(app.filesDir)
    private fun fresh() = testState(app, app.routineRepository, SharedPreferencesSettingsStore(app))
    private fun uuid() = UUID.randomUUID().toString()
    private val first = uuid()
    private val second = uuid()
    private val other = uuid()

    @Test fun upgradePreservesEditingOffAndLegacyPauseUntilAPermittedNameOnlySave() {
        val stepA = uuid()
        val stepB = uuid()
        file.writeText("""{"formatVersion":3,"routines":[
            {"id":"$first","title":"Aamutoimet","steps":[
                {"id":"$stepA","instruction":"Nouse."},{"id":"$stepB","instruction":"Pukeudu."}]},
            {"id":"$second","title":"Aamutoimet","steps":[{"id":"${uuid()}","instruction":"Syö."}]},
            {"id":"$other","title":"Bussille","steps":[{"id":"${uuid()}","instruction":"Lähde."}]}
        ]}""")
        f.seed {
            putString("routine_id", first)
            putString("current_step_id", stepB)
            putStringSet("done_step_ids", setOf(stepA))
            putStringSet("skipped_step_ids", setOf(stepB))
        }
        val preferences = app.getSharedPreferences("home_settings", Context.MODE_PRIVATE)
        assertTrue(preferences.edit().clear().putBoolean("allow_routine_editing", false).commit())
        val state = fresh()
        assertTrue(state.screen is AppScreen.CorrectNames)
        state.backHome()
        assertEquals(listOf(other), state.homeRoutines.filter { it.id in state.userRoutineIds }.map { it.id })
        assertTrue(state.unfinishedRuns.isEmpty())
        val catalog = JsonRoutineStore(file).load()
        assertEquals(listOf("Aamutoimet", "Aamutoimet", "Bussille"), catalog.routines.map { it.title })
        val names = requireNotNull(state.personalNames)
        assertEquals(listOf(first, second), names.groups.single().map { it.id })
        val change = names.rename(first, "Aamutoimet arkipäivinä") as RoutineNameChange
        val before = file.readBytes()
        val progress = f.file.readBytes()
        val run = state.progress.runs.getValue(first)
        assertEquals(stepB, run.session.currentStepId)
        assertEquals(mapOf(stepA to StepStatus.DONE, stepB to StepStatus.SKIPPED), run.session.statuses)
        for (blocked in listOf<() -> Unit>(
            { state.openRoutine(second) }, { state.startRoutine(second) }, { state.continueRoutine(run) },
            { state.requestReset(run) }, { state.openEditRoutine(second) }, { state.requestDeleteRoutine(second) },
            { state.openRunnerAt(first, 1) }, { state.openComplete(second) },
        )) {
            state.backHome()
            blocked()
            assertTrue(state.screen is AppScreen.CorrectNames)
            assertNull(state.dialog)
            assertEquals(run, state.progress.runs.getValue(first))
            assertNull(state.currentRun)
        }
        assertFalse(state.homeSettings.allowRoutineEditing)
        assertTrue(state.showEditingAccessGuidance)
        assertEquals(NameSaveResult.NotAllowed, state.saveNameCorrection(change))
        state.openRoutine(other)
        assertEquals(AppScreen.RoutineStart(other), state.screen)
        state.openSettings()
        assertEquals(AppScreen.Settings, state.screen)
        assertFalse(state.homeSettings.allowRoutineEditing)
        assertEquals(NameSaveResult.NotAllowed, state.saveNameCorrection(names.number(first) as RoutineNameChange))
        assertArrayEquals(before, file.readBytes())
        assertFalse(fresh().homeSettings.allowRoutineEditing)
        assertEquals(1, fresh().personalNames!!.groups.size)
        state.openEditingSettings()
        state.updateAllowRoutineEditing(true)
        assertFalse(state.canEdit(first))
        assertFalse(state.updateRoutine(first, "Title", listOf(RoutineStepContent("Changed"))))
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(change))
        val restarted = fresh()
        assertTrue(restarted.homeSettings.allowRoutineEditing)
        assertTrue(restarted.personalNames!!.groups.isEmpty())
        assertEquals(catalog.routines.map { if (it.id == first) it.copy(title = "Aamutoimet arkipäivinä") else it },
            JsonRoutineStore(file).load().routines)
        assertArrayEquals(progress, f.file.readBytes())
        assertEquals(run, restarted.progress.runs.getValue(first))
        assertEquals("Aamutoimet arkipäivinä", restarted.routine(first).name)
    }

    @Test fun bothPausedKeepTheirOwnHistoryPendingCompletionsAndRecordingSettings() {
        val ids = listOf(first, second)
        val store = JsonRoutineStore(file)
        for (id in ids) store.seedLegacyRoutine(id, "Aamutoimet",
            listOf(RoutineStepContent("Nouse."), RoutineStepContent("Pukeudu.")))
        val catalog = app.routineRepository.loadCatalog()
        val progress = f.open(content = app.routineRepository.bundledContent)
        runBlocking {
            for (id in ids) {
                val routine = catalog.routines.single { it.id == id }
                val run = progress.start(catalog, id, UUID.randomUUID()).run(routine)
                progress.save(catalog, run, f.marked(routine, null)).verified()
            }
        }
        val today = HistoryClock.Device.today()
        val policies = ids.map { RecordingPolicy(it, it == first, 90, today) }
        val pending = ids.map { Completion(uuid(), it, today) }
        val recorded = ids.map { Completion(uuid(), it, today) }
        val settings = File(app.filesDir, "recording.json")
        val history = File(app.filesDir, "history.json")
        settings.writeText(Json.encodeToString(RecordingFile(1, policies, pending)))
        history.writeText(Json.encodeToString(HistoryFile(1, recorded)))
        val originals = listOf(f.file, settings, history).associateWith { it.readBytes() }
        val state = fresh()
        val runs = state.progress.runs.toMap()
        assertEquals(ids.toSet(), runs.keys)
        assertTrue(ids.none(state::canEdit))
        state.backHome()
        state.openSharedHistory()
        val shared = (state.screen as AppScreen.SharedHistory).view
        shared.openDay(today)
        state.openHistoryFromDay(shared, first)
        assertTrue(state.screen is AppScreen.CorrectNames)
        state.backHome()
        state.openPending()
        val view = (state.screen as AppScreen.Pending).view
        view.choose(view.page)
        view.select(view.page as PendingPage.Selector, second)
        assertTrue(state.screen is AppScreen.CorrectNames)
        assertTrue(state.unfinishedRuns.isEmpty())
        val change = state.personalNames!!.number(first) as RoutineNameChange
        state.updateAllowRoutineEditing(false)
        assertEquals(NameSaveResult.NotAllowed, state.saveNameCorrection(change))
        state.updateAllowRoutineEditing(true)
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(change))
        val again = fresh()
        assertEquals(runs, again.progress.runs.toMap())
        assertEquals(ids, again.unfinishedRuns.map { it.routineId })
        again.openSharedHistory()
        val checked = (again.screen as AppScreen.SharedHistory).view
        checked.openDay(today)
        again.openHistoryFromDay(checked, second)
        assertEquals(second, (again.screen as AppScreen.History).view.id)
        assertEquals("Aamutoimet (2)", again.routine(second).name)
        val snapshot = requireNotNull(again.progress.historySnapshot)
        assertEquals(recorded, snapshot.history!!.recorded)
        assertEquals(pending, snapshot.pending(today))
        assertEquals(policies, snapshot.recording.policies)
        originals.forEach { (document, bytes) -> assertArrayEquals(bytes, document.readBytes()) }
    }

    @Test fun affectedPendingEntriesCannotBeDeletedAsABatchAndTheOtherRoutineStillWorks() {
        val store = JsonRoutineStore(file)
        for (id in listOf(first, second, other)) {
            store.seedLegacyRoutine(id, if (id == other) "Bussille" else "Aamutoimet",
                listOf(RoutineStepContent("Go")))
        }
        val today = HistoryClock.Device.today()
        val policies = listOf(first, other).map { RecordingPolicy(it, true, 90, today) }
        val pending = policies.map { Completion(uuid(), it.routineId, today) }
        val settings = File(app.filesDir, "recording.json")
        settings.writeText(Json.encodeToString(RecordingFile(1, policies, pending)))
        File(app.filesDir, "history.json").writeText(Json.encodeToString(HistoryFile(1, emptyList())))
        val state = fresh()
        val before = settings.readBytes()
        fun visit(): PendingState {
            state.backHome()
            state.openPending()
            return (state.screen as AppScreen.Pending).view
        }
        val all = visit()
        all.requestDeletion(all.page)
        all.all(all.page as PendingPage.Scope)
        assertTrue(state.screen is AppScreen.CorrectNames)
        assertArrayEquals(before, settings.readBytes())
        val individual = visit()
        individual.requestDeletion(individual.page)
        individual.choose(individual.page)
        individual.select(individual.page as PendingPage.Selector, other)
        val confirm = individual.page as PendingPage.Confirm
        assertEquals(other, confirm.batch.routineId)
        individual.delete(confirm)
        assertEquals(pending.take(1), state.progress.historySnapshot!!.pending(today))
        state.openPending()
        assertTrue(state.screen is AppScreen.CorrectNames)
    }

    @Test fun unreadableProgressDoesNotOfferTemporaryStartsForMatchingRoutines() {
        val store = JsonRoutineStore(file)
        for (id in listOf(first, second, other)) {
            store.seedLegacyRoutine(id, if (id == other) "Bussille" else "Aamutoimet",
                listOf(RoutineStepContent("Go")))
        }
        val damaged = byteArrayOf(123)
        AtomicDocumentIo(f.file).replace(damaged)
        val state = fresh()
        assertTrue(state.progress.unreadable)
        state.backHome()
        state.chooseTemporaryRoutine()
        assertEquals(listOf(other), state.temporaryChoices.map { it.id }.filter { it in state.userRoutineIds })
        state.previewTemporary(first)
        assertTrue(state.screen is AppScreen.CorrectNames)
        state.backHome()
        state.chooseTemporaryRoutine()
        state.previewTemporary(other)
        state.startTemporary(other)
        assertEquals(other, state.currentRun!!.routineId)
        assertArrayEquals(damaged, f.file.readBytes())
    }
}
