package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A background process has neither a loaded catalog nor the UI's memory of a failed finish. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HistoryExpiryRecoveryTest {
    private val f = ProgressFixture()
    private val pending = PendingFixture(listOf(0, 0), days = 30)
    private val disk = RecordingAtomicDocumentBackend()
    private val repository = BundledRoutineRepository(pending.routines)
    private fun progress() = f.open(disk, content = repository.bundledContent)
    private fun restart() = pending.fresh(progress = progress())
    private fun saved() = ProgressJson.decode(requireNotNull(disk.committedBytes()))
    private fun expire() = runBlocking { pending.store().expire(progress()::retireFinished) }

    @Test fun expiryWhileTheFinishIsOpenStopsOfferingAnExpiredRetry() {
        val app = restart()
        app.startRoutine("r0")
        pending.reject = setOf(1)
        app.done()
        val offered = app.recordingFinish as RecordingFinish.Attempt
        assertEquals(RecordingResult.Pending, offered.result)
        pending.clock.on("2024-03-01")
        assertTrue(expire())
        app.historyExpired()
        assertEquals(RecordingResult.Expired, (app.recordingFinish as RecordingFinish.Attempt).result)
        val before = pending.writes()
        app.resolveRecording(offered)
        app.completeToHome()
        assertEquals(before, pending.writes())
        assertNull(app.pendingNotice)
    }

    @Test fun expiryRefreshesAnOpenHistoryAndVoidsAnOldConfirmation() {
        val app = restart()
        app.startRoutine("r0")
        app.done()
        app.completeToHome()
        app.openRoutine("r0")
        app.openHistory()
        val view = (app.screen as AppScreen.History).view
        view.requestDeletion()
        val old = view.page as HistoryPage.Confirm
        pending.clock.on("2024-03-01")
        assertTrue(expire())
        app.historyExpired()
        assertEquals(HistoryNotice.ChangedElsewhere, (view.page as HistoryPage.Overview).notice)
        assertTrue(view.records!!.recorded.isEmpty())
        val before = pending.writes()
        view.confirm(old)
        assertEquals(before, pending.writes())
    }

    @Test fun expiryInvalidatesPendingSelectionEvenIfTheClockThenMovesBack() {
        val data = PendingFixture(listOf(1), days = 30)
        val app = data.fresh()
        val view = app.pendingVisit()
        val before = view.page
        data.clock.on("2024-03-01")
        assertTrue(runBlocking { data.store().expire(progress()::retireFinished) })
        data.clock.on("2024-01-31")
        app.historyExpired()
        assertEquals(PendingPage.Changed, view.page)
        view.start(before)
        assertTrue(data.recorded().isEmpty())
        assertTrue(app.progress.historySnapshot!!.recording.staged.isEmpty())
    }

    @Test @Config(sdk = [23, 35])
    fun aFailedProgressWriteKeepsTheOnlyProofOfFinishUntilCleanupCanVerifyRemoval() {
        val app = restart()
        app.startRoutine("r1")
        app.requestPause()
        app.confirmPause()
        app.startRoutine("r0")
        pending.reject = setOf(1)
        disk.failSync = true
        app.done()
        assertTrue(app.showFinishWarning)
        val before = saved()
        assertEquals(2, before.runs.size)
        val old = pending.waiting().single()
        assertEquals(before.runs.getValue("r0").runId.toString(), old.id)
        pending.clock.on("2024-03-01")
        assertFalse(expire())
        assertEquals(before, saved())
        assertEquals(listOf(old), pending.snapshot().recording.staged)
        assertTrue(pending.waiting().isEmpty())
        assertEquals("r1", restart().unfinishedRuns.single().routineId)
        disk.failSync = false
        assertTrue(expire())
        assertEquals(before.runs - "r0", saved().runs)
        assertTrue(pending.snapshot().recording.staged.isEmpty())
        assertEquals("r1", restart().unfinishedRuns.single().routineId)
    }

    @Test fun anInterruptedRecordedFinishCannotReturnAfterRetiringItsReceipt() {
        val app = restart()
        app.startRoutine("r0")
        disk.failSync = true
        app.done()
        assertEquals(pending.recorded().single(), pending.snapshot().recording.staged.single())
        pending.clock.on("2024-03-01")
        disk.failSync = false
        disk.readFailuresAfterCommit = 3
        assertFalse(expire())
        assertEquals(1, pending.snapshot().recording.staged.size)
        assertEquals(1, pending.recorded().size)
        assertFalse(expire())
        assertTrue(expire())
        assertTrue(pending.recorded().isEmpty())
        assertTrue(pending.snapshot().recording.staged.isEmpty())
        assertTrue(restart().unfinishedRuns.isEmpty())
    }

    @Test fun aRepeatAndUnresolvedProgressStayByteIdenticalEvenWithLegacyCleanupPending() {
        val app = restart()
        app.startRoutine("r0")
        pending.reject = setOf(1)
        app.done()
        app.completeToHome()
        app.startRoutine("r0")
        val repeat = saved().runs.getValue("r0")
        assertNotEquals(pending.waiting().single().id, repeat.runId.toString())
        val unresolved = SavedRun(UUID.randomUUID(), 1, ActiveSession("missing", "unknown"))
        val document = ProgressDocument(
            mapOf("r0" to repeat, "missing" to unresolved), LegacyReference("a".repeat(64), "reserved"),
        )
        AtomicDocumentIo(disk).replace(ProgressJson.encode(document))
        val before = disk.startWriteCount
        pending.clock.on("2024-03-01")
        assertTrue(expire())
        assertTrue(pending.snapshot().recording.staged.isEmpty())
        assertEquals(before, disk.startWriteCount)
        assertArrayEquals(ProgressJson.encode(document), disk.committedBytes())
        assertEquals(repeat.runId, restart().unfinishedRuns.single().id)
    }

    @Test fun malformedProgressBlocksReceiptRemovalWithoutCreatingOrMigratingProgress() {
        val data = PendingFixture(listOf(1), days = 30)
        val broken = RecordingAtomicDocumentBackend("invalid".encodeToByteArray())
        f.seedIds()
        val legacy = f.preferences.all
        data.clock.on("2024-03-01")
        assertFalse(runBlocking { data.store().expire(f.open(broken)::retireFinished) })
        assertEquals(data.original, data.snapshot().recording.staged)
        assertEquals(0, broken.startWriteCount)
        assertEquals(0 to 0, data.writes())
        assertEquals(legacy, f.preferences.all)
    }
}
