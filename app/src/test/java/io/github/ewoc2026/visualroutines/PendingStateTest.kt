package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PendingStateTest {
    private val data = PendingFixture()

    @Test fun failedRealFinishRestartsWithOriginalDateEvenAfterPausingRecordingAndDisablingEditing() {
        val f = PendingFixture(listOf(0, 0))
        f.reject = setOf(1)
        val state = f.fresh()
        state.startRoutine("r0")
        val runId = state.currentRun!!.id.toString()
        state.done()
        val entry = f.waiting().single()
        assertEquals(runId, entry.id)
        assertEquals(RecordingResult.Pending, (state.recordingFinish as RecordingFinish.Attempt).result)
        state.backFromFinish()
        assertTrue(state.pendingNotice is PendingNotice.Finish)
        f.clock.on("2024-02-29")
        runBlocking { assertTrue(f.store().pause("r0")) }
        val fresh = f.fresh(editable = false)
        val writes = f.writes()
        val view = fresh.pendingVisit()
        val page = view.page as PendingPage.Summary
        assertEquals("r0", page.batch.routineId)
        view.requestDeletion(page)
        assertSame(page, view.page)
        assertEquals(writes, f.writes())
        view.start(page)
        view.start(page)
        assertEquals(2, f.dates.startWriteCount)
        assertNull((view.page as PendingPage.Result).remaining)
        assertEquals(listOf(entry), f.recorded())
        assertEquals(HistoryDay.of(2024, 1, 31), entry.date)
        assertFalse(f.snapshot().recording.policy("r0")!!.enabled)
        val restart = f.fresh()
        restart.openPending()
        assertEquals(AppScreen.Home, restart.screen)
    }

    @Test fun choosingAndBackingOutNeverWritesAndOldActionsCannotRunAfterReturn() {
        val state = data.fresh()
        val view = state.pendingVisit()
        val scope = view.page as PendingPage.Scope
        view.choose(scope)
        val pick = view.page as PendingPage.Selector
        view.select(pick, "r0")
        view.back()
        assertSame(scope, view.page)
        view.all(scope)
        val summary = view.page
        view.back()
        view.back()
        view.start(summary)
        view.start(pick)
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(0 to 0, data.writes())
    }

    @Test fun selectedRetryCannotSweepInAnUnselectedRoutineWithTheSameName() {
        val f = PendingFixture(names = listOf("Same", "Same"))
        f.reject = setOf(2)
        val visit = f.fresh().pendingVisit()
        visit.choose(visit.page)
        val pick = visit.page as PendingPage.Selector
        visit.select(pick, "r0")
        visit.start(pick)
        val partial = visit.page as PendingPage.Result
        assertEquals(listOf(f.original[1]), partial.remaining!!.entries)
        assertEquals("r0", partial.remaining.routineId)
        visit.start(partial)
        assertEquals(f.original.take(2), f.recorded())
        assertEquals(f.original.drop(2), f.waiting())
        assertEquals(3, f.dates.startWriteCount)
    }

    @Test fun interruptedBatchLeavesOnlyUnrecordedRequestsAndNeverReplaysTheFirstOne() {
        data.interruptBefore = 2
        val visit = data.fresh().pendingVisit()
        visit.all(visit.page as PendingPage.Scope)
        try {
            visit.start(visit.page)
            fail("Expected interruption after the first commit")
        } catch (_: PendingFixture.Interrupted) {
            assertEquals(1, data.dates.startWriteCount)
        }
        data.interruptBefore = null
        assertEquals(data.original.drop(1), data.waiting())
        val reopened = data.fresh().pendingVisit()
        assertEquals(1, data.dates.startWriteCount)
        reopened.all(reopened.page as PendingPage.Scope)
        reopened.start(reopened.page)
        assertEquals(data.original, data.recorded())
        assertEquals(3, data.dates.startWriteCount)
        assertTrue(data.snapshot().recording.staged.isEmpty())
    }

    @Test fun staleSelectionCannotRecordOrDeleteReplacedIdsOrExpiredEntries() {
        for (delete in listOf(false, true)) {
            for (expire in listOf(false, true)) {
                val f = PendingFixture(listOf(1), days = 30)
                val view = f.fresh().pendingVisit()
                if (delete) view.requestDeletion(view.page)
                val request = view.page
                if (expire) f.clock.on("2024-03-01") else runBlocking {
                    val store = f.store()
                    val batch = PendingBatch(f.original)
                    assertEquals(HistoryOutcome.Applied, store.deletePending(batch))
                    f.reject = setOf(1)
                    assertEquals(RecordingResult.Pending, store.record(f.original.single().copy(id = UUID.randomUUID().toString())))
                }
                val before = f.writes()
                if (delete) view.delete(request) else view.start(request)
                assertEquals(PendingPage.Changed, view.page)
                assertEquals(before, f.writes())
                assertEquals(if (expire) 0 else 1, f.waiting().size)
                assertTrue(f.recorded().isEmpty())
            }
        }
    }

    @Test fun fullHistoryDeletionWhileAQuestionIsOpenWinsOverALateRetry() {
        val view = data.fresh().pendingVisit()
        view.all(view.page as PendingPage.Scope)
        val records = data.snapshot().records("r0")!!
        runBlocking {
            assertEquals(HistoryOutcome.Applied, data.store().change(records.plan(HistoryAction.Delete, data.clock.today())))
        }
        val writes = data.writes()
        view.start(view.page)
        assertEquals(PendingPage.Changed, view.page)
        assertEquals(writes, data.writes())
        assertEquals(data.original.takeLast(1), data.waiting())
    }

    @Test fun aLostRecordingAcknowledgementCanBeCheckedWithoutAnotherWrite() {
        for (commit in listOf(false, true)) {
            val f = PendingFixture(listOf(1))
            val view = f.fresh().pendingVisit()
            f.dates.applyCommit = commit
            f.dates.readFailuresAfterCommit = 4
            view.start(view.page)
            val unknown = view.page as PendingPage.Unknown
            assertFalse(unknown.deleting)
            val writes = f.writes()
            view.check(unknown)
            assertEquals(writes, f.writes())
            assertEquals(!commit, (view.page as PendingPage.Result).remaining != null)
            assertEquals(if (commit) f.original else emptyList<Completion>(), f.recorded())
        }
    }

    @Test fun failedDeletionMayBeRetriedWithoutAffectingRecordedHistoryOrAnUnfinishedRun() {
        runBlocking { assertEquals(RecordingResult.Recorded, data.store().retry(data.original.first())) }
        val active = ActiveSession("r0", "one", bundledContentLanguage = "en")
        val progress = FakeSessionStore(active)
        val state = data.fresh(progress = progress)
        val saved = data.dates.committedBytes()
        val start = data.settings.committedBytes()
        val view = state.pendingVisit()
        view.requestDeletion(view.page)
        view.all(view.page as PendingPage.Scope)
        val ask = view.page as PendingPage.Confirm
        assertEquals(2, ask.batch.count)
        data.settings.failSync = true
        view.delete(ask)
        assertTrue(view.page is PendingPage.DeleteFailed)
        assertArrayEquals(start, data.settings.committedBytes())
        assertEquals(data.original.drop(1), data.waiting())
        data.settings.failSync = false
        view.delete(view.page)
        assertEquals(AppScreen.Home, state.screen)
        assertTrue(data.waiting().isEmpty())
        assertArrayEquals(saved, data.dates.committedBytes())
        assertEquals(active, progress.saved)
    }

    @Test fun unknownDeletionNeverShowsAnUnverifiedCountAndCheckingNeverWrites() {
        for (commit in listOf(false, true)) {
            val f = PendingFixture()
            val state = f.fresh()
            val view = state.pendingVisit()
            view.requestDeletion(view.page)
            view.all(view.page as PendingPage.Scope)
            f.settings.applyCommit = commit
            f.settings.readFailuresAfterCommit = 4
            view.delete(view.page)
            assertTrue(state.progress.historyUnavailable)
            assertNull(state.progress.historySnapshot)
            val unknown = view.page as PendingPage.Unknown
            val before = f.writes()
            view.check(unknown)
            assertEquals(before, f.writes())
            assertEquals(commit, state.screen == AppScreen.Home)
            assertEquals(commit, f.waiting().isEmpty())
            if (!commit) assertTrue(view.page is PendingPage.DeleteFailed)
        }
    }

    @Test fun permissionLossCancelsDeletionAndAnOldQuestionCannotBecomeLiveAgain() {
        val state = data.fresh()
        val view = state.pendingVisit()
        val first = view.page
        view.requestDeletion(first)
        view.all(view.page as PendingPage.Scope)
        val stale = view.page
        state.updateAllowRoutineEditing(false)
        assertSame(first, view.page)
        view.requestDeletion(first)
        view.delete(stale)
        state.updateAllowRoutineEditing(true)
        view.delete(stale)
        assertSame(first, view.page)
        assertEquals(0 to 0, data.writes())
    }
}
