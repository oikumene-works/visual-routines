package io.github.ewoc2026.visualroutines

import androidx.test.core.app.ApplicationProvider
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reopen all three independent documents at the boundaries of one confirmed deletion. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoutineDeletionHistoryTest {
    private val clock = TestHistoryClock()
    private fun uuid() = UUID.randomUUID().toString()
    private val id = uuid()
    private val other = uuid()
    private val steps = listOf(RoutineStepContent("Go"))
    private val routines = RecordingAtomicDocumentBackend()
    private val routineStore = JsonRoutineStore(AtomicDocumentIo(routines), "personal routines").apply {
        seedLegacyRoutine(id, "Same", steps)
        seedLegacyRoutine(other, "Other", steps)
    }
    private val repository = JsonRoutineRepository(routineStore, resourceExamples())

    private fun entry(target: String, age: Int = 0) =
        Completion(uuid(), target, HistoryDay(clock.today().epochDay - age))

    private val pending = entry(id)
    private val kept = entry(other)
    private val policy = RecordingPolicy(id, false, 30, HistoryDay.of(2023, 1, 1))
    private val original = RecordingFile(1, listOf(policy, policy.copy(routineId = other, enabled = true)),
        listOf(pending, entry(id, 30), entry(other)))
    private val initial = HistoryFile(1, listOf(entry(id), entry(id, 29), entry(id, 30), kept))
    private val settings = RecordingAtomicDocumentBackend(Json.encodeToString(original).encodeToByteArray())
    private val dates = RecordingAtomicDocumentBackend(Json.encodeToString(initial).encodeToByteArray())
    private fun recording() = Json.decodeFromString<RecordingFile>(settings.committedBytes()!!.decodeToString())
    private fun recorded() = Json.decodeFromString<HistoryFile>(dates.committedBytes()!!.decodeToString())
    private fun store() = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(dates), clock)
    private fun fresh(repo: RoutineRepository = repository) =
        testState(FakeSessionStore(), repo, historyStore = store())

    private fun VisualRoutinesState.preview(): AppDialog.DeleteRoutine {
        openManageRoutines()
        requestDeleteRoutine(id)
        return dialog as AppDialog.DeleteRoutine
    }

    private fun VisualRoutinesState.delete() = confirmDeleteRoutine(id, preview())

    private fun assertIntact() {
        assertTrue(id in repository.loadCatalog().userRoutineIds)
        assertEquals(original, recording())
        assertEquals(initial, recorded())
    }

    private fun assertDeleted() {
        assertEquals(setOf(other), repository.loadCatalog().userRoutineIds)
        assertEquals(original.copy(policies = original.policies.takeLast(1), staged = original.staged.takeLast(1)), recording())
        assertEquals(initial.copy(recorded = listOf(kept)), recorded())
        assertEquals(RecordingResult.NotSaved, runBlocking { store().retry(pending) })
    }

    @Test fun cancelAndRevokedEditingKeepEverythingEvenWhenRecordingIsPaused() {
        val state = fresh()
        val preview = state.preview()
        assertEquals(HistoryCounts(2, 1), preview.history!!.counts)
        state.dismissDialog()
        state.confirmDeleteRoutine(id, preview)
        state.preview()
        state.updateAllowRoutineEditing(false)
        state.confirmDeleteRoutine(id)
        assertIntact()
        assertEquals(0, settings.startWriteCount)
    }

    @Test fun sameNameAndSameDayDoNotMergeTargetsOrCountMatchingReceiptsTwice() {
        routineStore.update { document ->
            document.copy(routines = document.routines.map { it.copy(title = "Same") })
        }
        val state = fresh()
        state.openManageRoutines()
        state.requestDeleteRoutine(id)
        assertNull(state.dialog)
        val correction = (state.screen as AppScreen.CorrectNames).view
        correction.choose()
        correction.select(correction.rows.first())
        correction.confirm()
        assertEquals(NamePage.Complete, correction.page)
        assertIntact()
        val beforeDeletion = routines.startWriteCount
        val matched = original.copy(staged = original.staged + initial.recorded.first())
        AtomicDocumentIo(settings).replace(Json.encodeToString(matched).encodeToByteArray())
        val preview = state.preview()
        assertEquals(HistoryCounts(2, 1), preview.history!!.counts)
        state.confirmDeleteRoutine(id, preview)
        state.confirmDeleteRoutine(id, preview)
        assertEquals(beforeDeletion + 1, routines.startWriteCount)
        assertDeleted()
        assertEquals(fresh().userRoutineIds, state.userRoutineIds)
    }

    @Test fun staleConfirmationCannotDeleteAnotherRequestWithTheSameCount() {
        val state = fresh()
        val first = state.preview()
        val replacement = original.copy(staged = listOf(entry(id)) + original.staged.drop(1))
        AtomicDocumentIo(settings).replace(Json.encodeToString(replacement).encodeToByteArray())
        state.confirmDeleteRoutine(id, first)
        val second = state.dialog as AppDialog.DeleteRoutine
        assertTrue(second.changed)
        assertEquals(first.history!!.counts, second.history!!.counts)
        state.confirmDeleteRoutine(id, first)
        assertEquals(replacement, recording())
        assertEquals(2, routines.startWriteCount)
        state.confirmDeleteRoutine(id, second)
        assertDeleted()
    }

    @Test fun changingTheCutoffRequiresReviewEvenBeforeScheduledCleanup() {
        val state = fresh()
        val first = state.preview()
        clock.on("2024-02-01")
        state.confirmDeleteRoutine(id, first)
        val second = state.dialog as AppDialog.DeleteRoutine
        assertTrue(second.changed)
        assertEquals(HistoryCounts(1, 1), second.history!!.counts)
        assertIntact()
    }

    @Test fun turningOnRecordingWithoutAnyDatesStillRequiresTheNewPolicyToBeReviewed() {
        val third = uuid()
        repository.createRoutine(third, "New", steps)
        val state = fresh()
        state.openManageRoutines()
        state.requestDeleteRoutine(third)
        val first = state.dialog as AppDialog.DeleteRoutine
        assertNull(first.history)
        assertTrue(runBlocking { store().enable(third, 90) })
        state.confirmDeleteRoutine(third, first)
        val second = state.dialog as AppDialog.DeleteRoutine
        assertTrue(second.changed)
        assertEquals(HistoryCounts(0, 0), second.history!!.counts)
        state.confirmDeleteRoutine(third, second)
        assertEquals(setOf(id, other), state.userRoutineIds)
        assertIntact()
        assertEquals(0, dates.startWriteCount)
    }

    @Test fun aPausedRunBlocksRemovalOfItsRecordingPolicyAndHistory() {
        val state = fresh()
        state.startRoutine(id)
        state.confirmPause()
        state.openManageRoutines()
        state.requestDeleteRoutine(id)
        assertNull(state.dialog)
        state.confirmDeleteRoutine(id)
        assertIntact()
    }

    @Test fun aChangedRoutineCannotBeDeletedFromAnOldPreview() {
        val state = fresh()
        val first = state.preview()
        repository.updateRoutine(id, "Changed", steps)
        state.confirmDeleteRoutine(id, first)
        assertEquals(1, (state.dialog as AppDialog.DeleteRoutine).failures)
        assertIntact()
    }

    @Test fun aFailedPreparationOrCatalogWriteCanBeRetriedWithoutLosingAnything() {
        val state = fresh()
        settings.failSync = true
        state.delete()
        assertIntact()
        assertEquals(2, routines.startWriteCount)
        settings.failSync = false
        routines.failSync = true
        state.confirmDeleteRoutine(id)
        assertIntact()
        assertEquals(2, (state.dialog as AppDialog.DeleteRoutine).failures)
        routines.failSync = false
        state.confirmDeleteRoutine(id)
        assertDeleted()
    }

    @Test fun checkingAnUncertainCommitNeverRepeatsTheCatalogWrite() {
        val state = fresh()
        routines.readFailuresAfterCommit = 3
        state.delete()
        assertTrue((state.dialog as AppDialog.DeleteRoutine).unconfirmed)
        state.checkDeletion(state.dialog as AppDialog.DeleteRoutine)
        assertEquals(id, recording().removingRoutine)
        state.checkDeletion(state.dialog as AppDialog.DeleteRoutine)
        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.dialog)
        assertEquals(initial, recorded())
        state.reloadProgress()
        assertDeleted()
        assertEquals(3, routines.startWriteCount)
    }

    @Test fun missingDocumentDuringWriteVerificationCannotMasqueradeAsAnEmptyCatalog() {
        routines.applyCommit = false
        val priorWrites = routines.startWriteCount
        val missing = object : AtomicDocumentBackend by routines {
            override fun hasReadableData() = routines.startWriteCount == priorWrites
        }
        val repository = JsonRoutineRepository(
            JsonRoutineStore(AtomicDocumentIo(missing), "lost catalog"), resourceExamples(),
        )
        val state = fresh(repository)
        state.delete()
        assertTrue((state.dialog as? AppDialog.DeleteRoutine)?.unconfirmed == true)
        assertEquals(original.copy(removingRoutine = id), recording())
        assertEquals(initial, recorded())
        fresh()
        assertIntact()
    }

    @Test fun aHomeRetryCanResolveTheDisputedRoutineAsWellAsItsHistory() {
        routines.readFailuresAfterCommit = 3
        val state = fresh()
        state.delete()
        state.dismissDialog()
        assertEquals(AppScreen.Home, state.screen)
        assertTrue(state.progress.historyUnavailable)
        assertTrue(id in state.userRoutineIds)
        assertTrue(state.homeRoutines.none { it.id == id })
        state.reloadProgress()
        assertEquals(setOf(other), state.userRoutineIds)
        assertFalse(state.progress.historyUnavailable)
        assertDeleted()
    }

    private class Interrupted : Error()

    private fun interrupt(committed: Boolean) {
        val broken = object : RoutineRepository by repository {
            override fun deleteRoutine(routineId: String): RoutineCatalog {
                if (committed) repository.deleteRoutine(routineId)
                throw Interrupted()
            }
        }
        assertThrows(Interrupted::class.java) { fresh(broken).delete() }
        assertEquals(original.copy(removingRoutine = id), recording())
        assertEquals(initial, recorded())
    }

    @Test fun restartingBeforeTheCommitRestoresBothCollections() {
        interrupt(committed = false)
        val state = fresh()
        assertFalse(state.progress.historyUnavailable)
        assertIntact()
        assertEquals(2, routines.startWriteCount)
    }

    @Test fun restartingAfterTheCommitFinishesOnlyTheConfirmedRemoval() {
        interrupt(committed = true)
        val state = fresh()
        assertEquals(setOf(other), state.userRoutineIds)
        assertDeleted()
        val writes = settings.startWriteCount to dates.startWriteCount
        fresh()
        assertEquals(writes, settings.startWriteCount to dates.startWriteCount)
    }

    @Test fun missingOrBrokenCatalogIsNeverEvidenceThatTheRoutineWasRemoved() {
        interrupt(committed = false)
        for (bytes in listOf(null, "broken".encodeToByteArray())) {
            val damaged = JsonRoutineRepository(
                JsonRoutineStore(AtomicDocumentIo(RecordingAtomicDocumentBackend(bytes)), "catalog"), resourceExamples(),
            )
            val state = fresh(damaged)
            assertTrue(state.progress.historyUnavailable)
            assertNull(state.progress.historySnapshot!!.pending(clock.today()))
            assertFalse(runBlocking { store().expire(damaged::loadCatalog) { true } })
            assertEquals(original.copy(removingRoutine = id), recording())
            assertEquals(initial, recorded())
        }
        fresh()
        assertIntact()
    }

    @Test fun aScheduledLaunchCanFinishRecoveryThenExpireOtherDates() {
        interrupt(committed = true)
        val active = store()
        val retired = mutableListOf<Completion>()
        clock.on("2024-03-01")
        assertTrue(runBlocking { active.expire(repository::loadCatalog) { retired.addAll(it) } })
        assertEquals(original.staged.takeLast(1), retired)
        assertEquals(original.policies.takeLast(1), recording().policies)
        assertNull(recording().removingRoutine)
        assertTrue(recording().staged.isEmpty())
        assertTrue(recorded().recorded.isEmpty())
        assertTrue(active.expiryVersion.value > 0)
    }

    @Test fun failedDateCleanupCanFinishFromHomeWithoutRepeatingDeletion() {
        val state = fresh()
        dates.failSync = true
        state.delete()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(setOf(other), state.userRoutineIds)
        assertTrue(state.progress.historyUnavailable)
        assertEquals(initial, recorded())
        assertEquals(RecordingResult.Uncertain, runBlocking { store().retry(pending) })
        dates.failSync = false
        state.reloadProgress()
        assertFalse(state.progress.historyUnavailable)
        assertDeleted()
        assertEquals(3, routines.startWriteCount)
    }

    @Test fun afterDatesAreRemovedNoStagedRequestCanRecreateThem() {
        val broken = object : RoutineRepository by repository {
            override fun deleteRoutine(routineId: String) =
                repository.deleteRoutine(routineId).also { settings.failSync = true }
        }
        val state = fresh(broken)
        state.delete()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(listOf(kept), recorded().recorded)
        assertEquals(original.copy(removingRoutine = id), recording())
        assertEquals(RecordingResult.Uncertain, runBlocking { store().retry(pending) })
        assertFalse(runBlocking { store().expire { true } })
        settings.failSync = false
        fresh()
        assertDeleted()
        assertEquals(1, dates.startWriteCount)
    }

    @Test @Config(sdk = [23, 35])
    fun deletingTheLastPolicyFromPrivateFilesStopsDailyWorkAndLeavesAnEmptyCatalog() {
        val app = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
        val store = app.historyStore
        val repository = app.routineRepository
        repository.createRoutine(id, "Last", steps)
        runBlocking {
            assertTrue(store.enable(id, 90))
            val completion = pending.copy(date = store.clock.today())
            assertEquals(RecordingResult.Recorded, store.record(completion))
            store.acknowledge(listOf(completion))
        }
        val state = testState(app.progressStore, repository, historyStore = store)
        assertEquals(true, store.needsDailyExpiry.value)
        state.delete()
        assertEquals(false, store.needsDailyExpiry.value)
        val reopened = HistoryStore(app.filesDir)
        val snapshot = runBlocking { reopened.load()!! }
        assertEquals(false, reopened.needsDailyExpiry.value)
        assertEquals(RecordingFile(1, emptyList(), emptyList()), snapshot.recording)
        assertTrue(snapshot.history!!.recorded.isEmpty())
        assertTrue(repository.loadCatalog().userRoutineIds.isEmpty())
        assertFalse(repository.loadCatalog().userRoutineDocumentMissing)
    }
}
