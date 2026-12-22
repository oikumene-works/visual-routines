package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** The two documents can fail independently, including loss of an acknowledgement after commit. */
class HistoryStoreTest {
    private val clock = TestHistoryClock()
    private val settings = RecordingAtomicDocumentBackend()
    private val dates = RecordingAtomicDocumentBackend()
    private fun open(
        policies: AtomicDocumentBackend = settings,
        entries: AtomicDocumentBackend = dates,
    ) = HistoryStore(AtomicDocumentIo(policies), AtomicDocumentIo(entries), clock)
    private fun entry(id: String = "morning") = Completion(UUID.randomUUID().toString(), id, clock.today())
    private suspend fun snapshot() = requireNotNull(open().load())
    private suspend fun recorded() = requireNotNull(snapshot().history).recorded

    // Store-only cases have no saved progress slots. Integration tests supply the real guard.
    private suspend fun HistoryStore.expire() = expire { true }

    @Test fun failedFirstOptInCanRetryAndNeverClaimsAnUnverifiedPolicy() = runBlocking {
        dates.failSync = true
        assertFalse(open().enable("morning", 30))
        assertNull(settings.committedBytes())
        dates.failSync = false
        settings.failSync = true
        assertFalse(open().enable("morning", 30))
        assertNull(snapshot().recording.policy("morning"))
        settings.failSync = false
        assertTrue(open().enable("morning", 30))
        assertFalse(open().enable("morning", 90))
        assertEquals(30, snapshot().recording.policy("morning")?.keepDays)
    }

    @Test fun failedStagingCannotPromisePreservationOrWriteTheRecordedCollection() = runBlocking {
        assertTrue(open().enable("morning", 90))
        val before = dates.committedBytes()
        val completion = entry()
        settings.failSync = true
        assertEquals(RecordingResult.NotSaved, open().record(completion))
        assertTrue(snapshot().recording.staged.isEmpty())
        assertArrayEquals(before, dates.committedBytes())
        settings.failSync = false
        assertEquals(RecordingResult.NotSaved, open().retry(completion))
        clock.on("2024-02-02")
        assertEquals(RecordingResult.Recorded, open().record(completion))
        assertEquals(listOf(completion), recorded())
    }

    @Test fun pendingRepeatsStayIndependentAndOnlyAnExplicitRetryCountsThem() = runBlocking {
        assertTrue(open().enable("morning", 30))
        val first = entry()
        val second = entry()
        dates.failSync = true
        assertEquals(RecordingResult.Pending, open().record(first))
        dates.failSync = false
        dates.applyCommit = false
        assertEquals(RecordingResult.Pending, open().record(second))
        dates.applyCommit = true
        assertTrue(open().pause("morning"))
        assertEquals(listOf(first, second), snapshot().pending(clock.today()))
        assertEquals(0, snapshot().routine("morning")!!.month(2024, 1, clock.today()).total)
        clock.on("2024-02-01")
        val owner = open()
        val attempts = List(8) { async { owner.retry(first) } }.awaitAll()
        assertTrue(attempts.all { it == RecordingResult.Recorded })
        assertEquals(listOf(second), snapshot().pending(clock.today()))
        assertEquals(listOf(first), recorded())
        assertEquals(RecordingResult.Recorded, open().retry(second))
        assertEquals(2, snapshot().routine("morning")!!.month(2024, 1, clock.today()).total)
        assertEquals(1, snapshot().routine("morning")!!.month(2024, 2, clock.today()).consecutiveDays)
    }

    @Test fun unknownCommitIsCheckedWithoutWritingOrRetryingAnything() = runBlocking {
        assertTrue(open().enable("morning", null))
        for (committed in listOf(true, false)) {
            val completion = entry()
            dates.applyCommit = committed
            dates.readFailuresAfterCommit = 3
            assertEquals(RecordingResult.Uncertain, open().record(completion))
            val writes = settings.startWriteCount to dates.startWriteCount
            val result = if (committed) RecordingResult.Recorded else RecordingResult.Pending
            assertEquals(result, open().check(completion))
            assertEquals(writes, settings.startWriteCount to dates.startWriteCount)
            dates.readFailuresAfterCommit = 0
            dates.applyCommit = true
            assertEquals(RecordingResult.Recorded, open().retry(completion))
        }
        assertEquals(2, recorded().size)
    }

    @Test fun lostReceiptsAndRetriesCannotDuplicateOrRelabelAPreviouslyRecordedId() = runBlocking {
        assertTrue(open().enable("morning", null))
        assertTrue(open().enable("evening", 365))
        val completion = entry()
        settings.readFailuresAfterCommit = 1
        dates.readFailuresAfterCommit = 1
        assertEquals(RecordingResult.Recorded, open().record(completion))
        open().acknowledge(listOf(completion))
        val writes = settings.startWriteCount to dates.startWriteCount
        clock.on("2024-02-03")
        for (sameId in listOf(completion.copy(date = clock.today()), completion.copy(routineId = "evening"))) {
            assertEquals(RecordingResult.Uncertain, open().record(sameId))
            assertEquals(RecordingResult.Uncertain, open().retry(sameId))
            assertEquals(listOf(completion), recorded())
        }
        assertEquals(RecordingResult.Recorded, open().record(completion))
        assertEquals(writes, settings.startWriteCount to dates.startWriteCount)
    }

    @Test fun dateCutoffSurvivesPausingRetryPartialCleanupAndReopening() = runBlocking {
        clock.on("2024-04-01")
        assertTrue(open().enable("morning", 30))
        assertTrue(open().enable("evening", null))
        val first = entry()
        val waiting = entry()
        val permanent = entry("evening")
        for (e in listOf(first, permanent)) assertEquals(RecordingResult.Recorded, open().record(e))
        dates.failSync = true
        assertEquals(RecordingResult.Pending, open().record(waiting))
        dates.failSync = false
        assertTrue(open().pause("morning"))
        clock.on("2024-04-30")
        assertTrue(open().expire())
        assertEquals(listOf(waiting), snapshot().pending(clock.today()))
        clock.on("2024-05-01")
        assertEquals(0, snapshot().routine("morning")!!.month(2024, 4, clock.today()).total)
        assertTrue(snapshot().pending(clock.today())!!.isEmpty())
        assertEquals(RecordingResult.Expired, open().retry(waiting))
        settings.failSync = true
        assertFalse(open().expire())
        assertEquals(RecordingResult.Expired, open().retry(first))
        settings.failSync = false
        assertTrue(open().expire())
        assertEquals(listOf(permanent), recorded())
        assertEquals(RecordingResult.Expired, open().retry(waiting))
        assertEquals(RecordingResult.Expired, open().retry(first))
        assertEquals(listOf(permanent), recorded())
    }

    @Test fun malformedFilesAndFutureFormatsStayUntouchedAndCannotMasqueradeAsEmpty() = runBlocking {
        assertTrue(open().enable("morning", 90))
        val completion = entry()
        assertEquals(RecordingResult.Recorded, open().record(completion))
        val original = dates.committedBytes()!!.decodeToString()
        val item = original.substringAfter("[").substringBeforeLast("]")
        val invalid = listOf(
            "", "{}", original.dropLast(1), original + original,
            original.replace("\"formatVersion\":1", "\"formatVersion\":2"),
            original.replace("\"recorded\":", "\"recorded\":[],\"recorded\":"),
            original.replace(completion.id, "invalid"),
            original.replace("morning", "missing"),
            original.replace(item, "$item,$item"),
            original.replace(clock.today().epochDay.toString() + "}", "2147483647}"),
        ).map { it.encodeToByteArray() } + listOf(byteArrayOf(0xc3.toByte(), 0x28))
        for ((i, bytes) in invalid.withIndex()) {
            val damaged = RecordingAtomicDocumentBackend(bytes)
            val store = open(entries = damaged)
            assertNull("invalid file $i", store.load()!!.history)
            assertEquals(RecordingResult.Uncertain, store.retry(completion))
            assertFalse(store.expire())
            assertEquals(0, damaged.startWriteCount)
            assertArrayEquals(bytes, damaged.committedBytes())
        }
        val invalidSettings = RecordingAtomicDocumentBackend("{}".encodeToByteArray())
        val broken = open(policies = invalidSettings)
        assertNull(broken.load())
        assertFalse(broken.enable("morning", 30))
        assertEquals(RecordingResult.Uncertain, broken.record(entry()))
        assertEquals(0, invalidSettings.startWriteCount)
        assertNull(open(policies = RecordingAtomicDocumentBackend()).load())
        assertEquals(listOf(completion), recorded())
    }
}
