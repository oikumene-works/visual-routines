package io.github.ewoc2026.visualroutines

import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** Expiry is a physical removal. Inspect both documents rather than filtered counts. */
class HistoryExpiryTest {
    private val clock = TestHistoryClock()
    private val settings = RecordingAtomicDocumentBackend()
    private val dates = RecordingAtomicDocumentBackend()
    private fun open() = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(dates), clock)
    private fun entry(id: String = "morning") = Completion(UUID.randomUUID().toString(), id, clock.today())
    private fun writes() = settings.startWriteCount to dates.startWriteCount

    @Test fun noHistoryAndAlreadyCleanCollectionsDoNotWriteOrTouchProgress() = runBlocking {
        val store = open()
        assertTrue(store.expire { error("No receipt") })
        assertEquals(0 to 0, writes())
        assertNull(settings.committedBytes())
        assertNull(dates.committedBytes())
        assertTrue(store.enable("morning", null))
        assertEquals(RecordingResult.Recorded, store.record(entry()))
        val before = writes()
        clock.on("2035-09-11")
        assertTrue(store.expire { error("Keep indefinitely") })
        assertEquals(before, writes())
        assertEquals(0L, store.expiryVersion.value)
    }

    @Test fun mixedWindowsPurgeOnlyExpiredIdsIncludingPausedAndRepeatedCompletions() = runBlocking {
        clock.on("2025-01-01")
        val first = HistoryDay.of(2023, 1, 1)
        val policies = listOf(30, 90, 365, null).mapIndexed { index, days ->
            RecordingPolicy("r$index", index % 2 == 1, days, first)
        }
        val recorded = policies.flatMap { p -> syntheticHistory(p.routineId) { if (it.dayOfMonth == 1) 3 else 1 } }
        val waiting = policies.flatMap { p ->
            syntheticHistory(p.routineId + "-pending") { if (it.dayOfWeek.value == 1) 1 else 0 }
                .map { it.copy(routineId = p.routineId) }
        }
        val receipts = waiting + recorded.filterIndexed { i, _ -> i % 9 == 0 }
        AtomicDocumentIo(settings).replace(Json.encodeToString(RecordingFile(1, policies, receipts)).encodeToByteArray())
        AtomicDocumentIo(dates).replace(Json.encodeToString(HistoryFile(1, recorded)).encodeToByteArray())
        fun keep(item: Completion): Boolean {
            val days = policies.single { it.routineId == item.routineId }.keepDays ?: return true
            return LocalDate.ofEpochDay(item.date.epochDay.toLong()) > LocalDate.of(2025, 1, 1).minusDays(days.toLong())
        }
        val store = open()
        assertTrue(store.expire {
            assertEquals(receipts.filterNot(::keep), it)
            true
        })
        val after = open().load()!!
        assertEquals(policies, after.recording.policies)
        assertEquals(recorded.filter(::keep), after.history!!.recorded)
        assertEquals(receipts.filter(::keep), after.recording.staged)
        assertEquals(waiting.filter(::keep), after.pending(clock.today()))
        val before = writes()
        assertTrue(open().expire { error("Already clean") })
        assertEquals(before, writes())
        assertEquals(2 to 2, writes())
    }

    @Test fun localMidnightAfterTheShortHelsinkiDayExpiresAnOriginalMarchDate() = runBlocking {
        clock.zone = TimeZone.getTimeZone("Europe/Helsinki")
        clock.on("2024-03-02")
        val store = open()
        assertTrue(store.enable("morning", 30))
        val old = entry()
        assertEquals(RecordingResult.Recorded, store.record(old))
        assertTrue(store.pause("morning"))
        clock.instant = Instant.parse("2024-03-31T20:59:59Z")
        assertTrue(store.expire { error("Still March 31") })
        assertEquals(listOf(old), open().load()!!.history!!.recorded)
        clock.instant = clock.instant.plusSeconds(1)
        assertTrue(store.expire { it == listOf(old) })
        assertEquals(RecordingResult.Expired, store.retry(old))
        clock.zone = TimeZone.getTimeZone("America/New_York")
        assertTrue(open().load()!!.history!!.recorded.isEmpty())
        assertTrue(open().load()!!.recording.staged.isEmpty())
        assertEquals(RecordingResult.NotSaved, store.retry(old))
    }

    @Test fun interruptionNeverTurnsAnExpiredRecordingBackIntoAPendingRequest() = runBlocking {
        val store = open()
        assertTrue(store.enable("morning", 30))
        val recorded = entry()
        val pending = entry()
        assertEquals(RecordingResult.Recorded, store.record(recorded))
        dates.failSync = true
        assertEquals(RecordingResult.Pending, store.record(pending))
        clock.on("2024-03-01")
        val before = writes()
        assertFalse(store.expire { false })
        assertEquals(before, writes())
        settings.failSync = true
        assertFalse(open().expire { true })
        assertEquals(before.second, dates.startWriteCount)
        assertEquals(listOf(recorded, pending), open().load()!!.recording.staged)
        settings.failSync = false
        assertFalse(open().expire { true })
        val interrupted = open().load()!!
        assertTrue(interrupted.recording.staged.isEmpty())
        assertEquals(listOf(recorded), interrupted.history!!.recorded)
        assertTrue(interrupted.pending(recorded.date)!!.isEmpty())
        dates.failSync = false
        dates.readFailuresAfterCommit = 1
        assertTrue(open().expire { error("Already retired") })
        assertTrue(open().load()!!.history!!.recorded.isEmpty())
    }

    @Test fun aBlockedReceiptCannotPreventUnrelatedRecordedDatesFromExpiring() = runBlocking {
        val store = open()
        assertTrue(store.enable("morning", 30))
        assertTrue(store.enable("evening", 30))
        val blocked = entry()
        val other = entry("evening")
        for (item in listOf(blocked, other)) assertEquals(RecordingResult.Recorded, store.record(item))
        store.acknowledge(listOf(other))
        clock.on("2024-03-01")
        assertFalse(store.expire { false })
        val after = open().load()!!
        assertEquals(listOf(blocked), after.recording.staged)
        assertEquals(listOf(blocked), after.history!!.recorded)
        assertTrue(after.pending(blocked.date)!!.isEmpty())
        assertTrue(store.expire { it == listOf(blocked) })
        assertTrue(open().load()!!.history!!.recorded.isEmpty())
    }

    @Test(timeout = 10_000) fun delayedCleanupSerializesWithRetryAnotherExpiryAndANewFinish() = runBlocking {
        val store = open()
        assertTrue(store.enable("morning", 30))
        dates.failSync = true
        val old = entry()
        assertEquals(RecordingResult.Pending, store.record(old))
        dates.failSync = false
        clock.on("2024-03-01")
        val fresh = entry()
        val entered = CompletableDeferred<Unit>()
        val proceed = CompletableDeferred<Unit>()
        val cleanup = async {
            store.expire {
                entered.complete(Unit)
                proceed.await()
                it == listOf(old)
            }
        }
        entered.await()
        val retry = async(start = CoroutineStart.UNDISPATCHED) { store.retry(old) }
        val finish = async(start = CoroutineStart.UNDISPATCHED) { store.record(fresh) }
        val another = async(start = CoroutineStart.UNDISPATCHED) { store.expire { error("Already removed") } }
        proceed.complete(Unit)
        assertTrue(cleanup.await())
        assertTrue(another.await())
        assertEquals(RecordingResult.Expired, retry.await())
        assertEquals(RecordingResult.Recorded, finish.await())
        val after = open().load()!!
        assertEquals(listOf(fresh), after.history!!.recorded)
        assertEquals(listOf(fresh), after.recording.staged)
    }
}
