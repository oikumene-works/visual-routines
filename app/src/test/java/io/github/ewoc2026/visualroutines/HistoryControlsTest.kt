package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** Exercise both sides of the commit point with fresh owners over the same private bytes. */
class HistoryControlsTest {
    private val clock = TestHistoryClock()
    private val policies = RecordingAtomicDocumentBackend()
    private val dates = RecordingAtomicDocumentBackend()
    private val id = "workout"
    private val other = "evening"
    private fun open(entries: AtomicDocumentBackend = dates) =
        HistoryStore(AtomicDocumentIo(policies), AtomicDocumentIo(entries), clock)
    private fun writes() = policies.startWriteCount to dates.startWriteCount
    private fun entry(routine: String = id) = Completion(UUID.randomUUID().toString(), routine, clock.today())
    private suspend fun records(routine: String = id) = requireNotNull(open().load()!!.records(routine))
    private fun RoutineRecords.plan(action: HistoryAction) = plan(action, clock.today())

    private suspend fun mixed(): RoutineRecords {
        val store = open()
        assertTrue(store.enable(id, 90))
        assertTrue(store.enable(other, null))
        assertEquals(RecordingResult.Recorded, store.record(entry(other)))
        repeat(2) { assertEquals(RecordingResult.Recorded, store.record(entry())) }
        dates.failSync = true
        assertEquals(RecordingResult.Pending, store.record(entry()))
        assertEquals(RecordingResult.Pending, store.record(entry(other)))
        dates.failSync = false
        clock.on("2024-03-01")
        assertEquals(RecordingResult.Recorded, store.record(entry()))
        return records()
    }

    @Test fun shorterWindowAppliesItsOwnCountsOnceAndCannotReviveAnExpiredReceipt() = runBlocking {
        val before = mixed()
        val neighbor = records(other)
        val change = before.plan(HistoryAction.Enable(30))
        assertEquals(HistoryCounts(2, 1), change.removed)
        assertTrue(change.needsConfirmation)
        val waiting = before.staged.first { it !in before.recorded }
        assertEquals(HistoryOutcome.Applied, open().change(change))
        assertEquals(change.after, records())
        assertEquals(HistoryCounts(1, 0), records().counts(clock.today()))
        val longer = records().plan(HistoryAction.Enable(null))
        assertFalse(longer.needsConfirmation)
        assertEquals(HistoryOutcome.Applied, open().change(longer))
        assertEquals(RecordingResult.NotSaved, open().retry(waiting))
        assertEquals(HistoryCounts(1, 0), records().counts(clock.today()))
        assertEquals(neighbor, records(other))
    }

    @Test fun extendingAfterDelayedCleanupNeverBringsBackExpiredEntriesDuringAPause() = runBlocking {
        val before = mixed()
        assertEquals(HistoryOutcome.Applied, open().change(before.plan(HistoryAction.Pause)))
        clock.on("2024-04-30")
        val resume = records().plan(HistoryAction.Enable(null))
        assertFalse(resume.needsConfirmation)
        assertEquals(HistoryOutcome.Applied, open().change(resume))
        assertEquals(listOf(before.recorded.last()), records().recorded)
        assertEquals(records().recorded, records().staged)
        assertNull(records().suggestedDays)
    }

    @Test fun staleCountOrDateCannotExtendDestructiveConsent() = runBlocking {
        val before = mixed()
        val delete = before.plan(HistoryAction.Delete)
        val shorten = before.plan(HistoryAction.Enable(30))
        clock.on("2024-04-01")
        val previous = writes()
        assertEquals(HistoryOutcome.Stale, open().change(shorten))
        assertEquals(previous, writes())
        assertEquals(HistoryOutcome.Applied, open().change(delete))
        // Same counts as the earlier question, different identities.
        repeat(3) { assertEquals(RecordingResult.Recorded, open().record(entry())) }
        dates.failSync = true
        assertEquals(RecordingResult.Pending, open().record(entry()))
        val current = records()
        assertEquals(delete.removed, current.counts(clock.today()))
        val next = writes()
        assertEquals(HistoryOutcome.Stale, open().change(delete))
        assertEquals(HistoryOutcome.Stale, open().checkChange(delete))
        assertEquals(next, writes())
        assertEquals(current, records())
    }

    @Test fun failureAtEitherWritePreservesBothGroupsAndAPausedPolicyUntilRetry() = runBlocking {
        mixed()
        assertTrue(open().pause(id))
        val before = records()
        val neighbor = records(other)
        val delete = before.plan(HistoryAction.Delete)
        policies.failSync = true
        assertEquals(HistoryOutcome.Unchanged, open().change(delete))
        assertEquals(before, records())
        policies.failSync = false
        dates.failSync = true
        assertEquals(HistoryOutcome.Unchanged, open().change(delete))
        assertEquals(before, records())
        dates.failSync = false
        assertEquals(HistoryOutcome.Applied, open().change(delete))
        assertFalse(records().enabled)
        assertEquals(90, records().suggestedDays)
        for (request in before.staged) assertEquals(RecordingResult.NotSaved, open().retry(request))
        assertEquals(HistoryCounts(0, 0), records().counts(clock.today()))
        assertEquals(neighbor, records(other))
    }

    @Test fun unknownCommitOffersReadOnlyVerificationForEitherOutcome() = runBlocking {
        val before = mixed()
        val change = before.plan(HistoryAction.Enable(30))
        for (commit in listOf(false, true)) {
            dates.applyCommit = commit
            dates.readFailuresAfterCommit = 3
            assertEquals(HistoryOutcome.Unverified, open().change(change))
            val writesBefore = writes()
            assertEquals(if (commit) HistoryOutcome.Applied else HistoryOutcome.Unchanged,
                open().checkChange(change))
            assertEquals(if (commit) change.after else before, records())
            assertEquals(writesBefore, writes())
        }
    }

    @Test fun interruptedBeforeTheSwitchRestoresAllPriorEntries() = interruptChange(false)
    @Test fun interruptedAfterTheSwitchRestoresOnlyKeptEntriesAndTheNewPeriod() = interruptChange(true)

    private class Interrupted : Error()

    private fun interruptChange(applied: Boolean) = runBlocking {
        val before = mixed()
        val neighbor = records(other)
        val change = before.plan(HistoryAction.Enable(30))
        val cut = object : AtomicDocumentBackend by dates {
            override fun startWrite(): AtomicDocumentPendingWrite {
                val write = dates.startWrite()
                return object : AtomicDocumentPendingWrite by write {
                    override fun commit() {
                        if (applied) write.commit() else write.abort()
                        throw Interrupted()
                    }
                }
            }
        }
        try {
            open(cut).change(change)
            fail("The simulated interruption was not reached")
        } catch (_: Interrupted) {
            // A new owner cannot rely on the caller returning to finish its cleanup.
        }
        fun prepared() = Json.decodeFromString<RecordingFile>(policies.committedBytes()!!.decodeToString()).prepared
        assertNotNull(prepared())
        val expected = if (applied) change.after else before
        val initial = writes()
        assertEquals(expected, records())
        assertEquals(initial, writes())
        policies.failSync = true
        assertEquals(expected, open().load(retirePrepared = true)!!.records(id))
        assertNotNull(prepared())
        policies.failSync = false
        assertEquals(expected, open().load(retirePrepared = true)!!.records(id))
        assertNull(prepared())
        assertEquals(expected, records())
        assertEquals(neighbor, records(other))
    }
}
