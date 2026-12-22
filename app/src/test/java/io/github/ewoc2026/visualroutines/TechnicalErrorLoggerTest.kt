package io.github.ewoc2026.visualroutines

import android.util.Log
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** Fault-injected local evidence; release-device Logcat inspection is deferred. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TechnicalErrorLoggerTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val settings get() = SharedPreferencesSettingsStore(app)
    private val steps = listOf(RoutineStepContent(SENSITIVE, note = SENSITIVE))
    private fun repository(backend: LoggingFaultBackend, logger: TechnicalErrorLogger) = JsonRoutineRepository(
        JsonRoutineStore(AtomicDocumentIo(backend), SENSITIVE), bundledRoutines = emptyList(), errorLogger = logger,
    )
    private fun logger() = TechnicalErrorLogger(isEnabled = { settings.load().technicalErrorLoggingEnabled })
    private fun enable(value: Boolean) { settings.save(settings.load().copy(technicalErrorLoggingEnabled = value)) }
    private fun logs() = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG)

    @Test fun oneLoggerReadsTheCurrentOptInAndDisablingStopsSubsequentEntries() {
        val backend = LoggingFaultBackend(fault = Fault.Sync)
        val repository = repository(backend, logger())
        fun failSave() { assertThrows(RoutineStoreException::class.java) { repository.createRoutine(ID, SENSITIVE, steps) } }
        failSave()
        assertTrue(logs().isEmpty())
        enable(true)
        failSave()
        assertEquals(1, logs().size)
        enable(false)
        failSave()
        assertEquals(1, logs().size)
        assertFalse(settings.load().technicalErrorLoggingEnabled)
    }

    @Test fun everyFaultProducesOnlyItsOriginalStageAndCheckedOutcomeOnce() {
        val cases = listOf(
            Triple(Fault.Read, "read", "not_attempted"),
            Triple(Fault.Write, "write", "not_committed"),
            Triple(Fault.Sync, "sync", "not_committed"),
            Triple(Fault.CommitBefore, "commit", "uncertain"),
            Triple(Fault.CommitAfter, "commit", "requested_state_found"),
            Triple(Fault.VerifyOnce, "verify", "requested_state_found"),
            Triple(Fault.VerifyTwice, "verify", "uncertain"),
            Triple(Fault.VerifyMismatch, "verify", "uncertain"),
        )
        for ((fault, stage, outcome) in cases) {
            ShadowLog.clear()
            val backend = LoggingFaultBackend(fault = fault)
            val result = runCatching { repository(backend, TechnicalErrorLogger({ true })).createRoutine(ID, SENSITIVE, steps) }
            assertEquals(fault.name, outcome == "requested_state_found", result.isSuccess)
            assertEquals(fault.name, 1, logs().size)
            val entry = logs().single()
            assertEquals("routine_save stage=$stage outcome=$outcome", entry.msg)
            assertEquals(Log.WARN, entry.type)
            assertNull(entry.throwable)
            assertFalse(entry.msg.contains(ID))
            assertFalse(entry.msg.contains(SENSITIVE))
            if (result.isFailure) {
                val error = result.exceptionOrNull() as RoutineStoreException
                assertTrue(error.message!!.contains(SENSITIVE))
                assertEquals(stage, (error.cause as AtomicDocumentIoException).operation.description)
                if (fault != Fault.VerifyMismatch) assertSame(backend.injected, error.cause!!.cause)
                if (fault == Fault.Write || fault == Fault.Sync) assertEquals(1, error.cause!!.suppressed.size)
            } else {
                assertEquals(SENSITIVE, result.getOrThrow().routines.single().name)
            }
        }
    }

    @Test fun preferenceAndSinkExceptionsCannotChangeStorageResultsOrAddRecoveryIo() {
        val variants = listOf(
            TechnicalErrorLogger.Disabled,
            TechnicalErrorLogger({ true }, RoutineSaveFailureSink { _, _ -> throw IllegalStateException(SENSITIVE) }),
            TechnicalErrorLogger({ throw IllegalStateException(SENSITIVE) },
                RoutineSaveFailureSink { _, _ -> fail("A failed preference read must not emit anything") }),
        )
        for (fault in Fault.entries) {
            val snapshots = variants.map { logger ->
                val backend = LoggingFaultBackend(fault = fault)
                val result = runCatching { repository(backend, logger).createRoutine(ID, SENSITIVE, steps) }
                val error = result.exceptionOrNull()
                if (error != null) assertTrue(error is RoutineStoreException)
                listOf(result.isSuccess, result.getOrNull()?.routines, error?.message,
                    (error?.cause as? AtomicDocumentIoException)?.operation,
                    backend.bytes?.decodeToString(), backend.reads, backend.starts, backend.commits, backend.aborts)
            }
            assertEquals(fault.name, snapshots[0], snapshots[1])
            assertEquals(fault.name, snapshots[0], snapshots[2])
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun unclassifiedFailureStaysUnknownAndDoesNotExposeContentOrExceptionDetails() {
        val backend = LoggingFaultBackend(initial = SENSITIVE.encodeToByteArray())
        val before = backend.bytes!!.copyOf()
        val error = assertThrows(RoutineStoreException::class.java) {
            repository(backend, TechnicalErrorLogger({ true })).createRoutine(ID, SENSITIVE, steps)
        }
        assertTrue(error.message!!.contains(SENSITIVE))
        assertEquals("routine_save stage=unknown outcome=unknown", logs().single().msg)
        assertNull(logs().single().throwable)
        assertArrayEquals(before, backend.bytes)
        assertEquals(0, backend.starts)
    }

    @Test fun normalUseLoadsAndIdempotentWritesStayQuiet() {
        val backend = LoggingFaultBackend(initial = null)
        val repo = repository(backend, TechnicalErrorLogger({ true }))
        assertTrue(repo.loadCatalog().userRoutineIds.isEmpty())
        repo.createRoutine(ID, SENSITIVE, steps)
        val writes = backend.starts
        repo.createRoutine(ID, SENSITIVE, steps)
        assertEquals(writes, backend.starts)
        repo.updateRoutine(ID, "Changed $SENSITIVE", steps)
        repo.loadCatalog()
        repo.deleteRoutine(ID)
        assertTrue(logs().isEmpty())
    }

    @Test fun rejectedNamesNeverProduceStorageDiagnostics() {
        val backend = LoggingFaultBackend()
        val repo = repository(backend, TechnicalErrorLogger({ true }))
        repo.createRoutine(ID, SENSITIVE, steps)
        val writes = backend.starts
        assertThrows(NameRejected::class.java) { repo.createRoutine(SECOND_ID, SENSITIVE, steps) }
        assertThrows(NameRejected::class.java) { repo.updateRoutine(ID, "X".repeat(61), steps) }
        assertEquals(writes, backend.starts)
        assertTrue(logs().isEmpty())
    }

    @Test fun createUpdateDeleteAndReorderEachReportOneFailedSave() {
        for (operation in listOf("create", "update", "delete", "reorder")) {
            ShadowLog.clear()
            val backend = LoggingFaultBackend()
            val repo = repository(backend, TechnicalErrorLogger({ true }))
            repo.createRoutine(ID, SENSITIVE, steps)
            repo.createRoutine(SECOND_ID, "Second", steps)
            val before = backend.bytes!!.copyOf()
            backend.fault = Fault.Sync
            assertThrows(RoutineStoreException::class.java) {
                when (operation) {
                    "create" -> repo.createRoutine(THIRD_ID, "Third $SENSITIVE", steps)
                    "update" -> repo.updateRoutine(ID, "Changed", steps)
                    "delete" -> repo.deleteRoutine(ID)
                    "reorder" -> repo.reorderUserRoutines(listOf(SECOND_ID, ID))
                }
            }
            assertEquals(operation, listOf("routine_save stage=sync outcome=not_committed"), logs().map { it.msg })
            assertArrayEquals(before, backend.bytes)
        }
    }

    @Test fun concurrentAndRepeatedFailuresRetainEachFinalOutcomeWithoutDuplicates() {
        val entries = ConcurrentLinkedQueue<Pair<DocumentIoOperation?, RoutineSaveOutcome>>()
        val logger = TechnicalErrorLogger({ true }, RoutineSaveFailureSink { stage, outcome -> entries.add(stage to outcome) })
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        try {
            val results = listOf(Fault.Sync, Fault.VerifyOnce).map { fault ->
                executor.submit<Boolean> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    runCatching { repository(LoggingFaultBackend(fault = fault), logger).createRoutine(ID, SENSITIVE, steps) }.isSuccess
                }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            assertFalse(results[0].get(5, TimeUnit.SECONDS))
            assertTrue(results[1].get(5, TimeUnit.SECONDS))
            val expected = listOf(DocumentIoOperation.SYNC to RoutineSaveOutcome.NotCommitted,
                DocumentIoOperation.VERIFY to RoutineSaveOutcome.RequestedStateFound)
            assertEquals(2, entries.size)
            assertEquals(expected.toSet(), entries.toSet())
            assertThrows(RoutineStoreException::class.java) {
                repository(LoggingFaultBackend(fault = Fault.Sync), logger).createRoutine(ID, SENSITIVE, steps)
            }
            assertEquals(3, entries.size)
        } finally {
            start.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun applicationWiringUsesTheSavedChoiceWithoutAUiOrNewLogFile() {
        val file = JsonRoutineStore.appPrivateFile(app.filesDir)
        file.parentFile!!.mkdirs()
        file.writeText(SENSITIVE)
        val repo = app.routineRepository
        fun save() { assertThrows(RoutineStoreException::class.java) { repo.createRoutine(ID, SENSITIVE, steps) } }
        save()
        assertTrue(logs().isEmpty())
        val beforeFiles = app.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(app.filesDir).path }.toSet()
        enable(true)
        save()
        assertEquals("routine_save stage=unknown outcome=unknown", logs().single().msg)
        enable(false)
        save()
        assertEquals(1, logs().size)
        assertEquals(SENSITIVE, file.readText())
        assertEquals(beforeFiles, app.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(app.filesDir).path }.toSet())
    }

    private companion object {
        const val ID = "11111111-1111-4111-8111-111111111111"
        const val SECOND_ID = "22222222-2222-4222-8222-222222222222"
        const val THIRD_ID = "33333333-3333-4333-8333-333333333333"
    }
}

private const val SENSITIVE = "person@example.invalid /private/path routine text"
private enum class Fault { None, Read, Write, Sync, CommitBefore, CommitAfter, VerifyOnce, VerifyTwice, VerifyMismatch }

/** Counts I/O so diagnostics cannot silently add reads, writes or recovery attempts. */
private class LoggingFaultBackend(
    initial: ByteArray? = """{"formatVersion":4,"routines":[]}""".encodeToByteArray(),
    var fault: Fault = Fault.None,
) : AtomicDocumentBackend {
    var bytes = initial?.copyOf()
    var reads = 0
    var starts = 0
    var commits = 0
    var aborts = 0
    private var readFailures = 0
    val injected = IOException(SENSITIVE, IllegalStateException(SENSITIVE)).apply {
        addSuppressed(IOException(SENSITIVE))
    }
    override val description = SENSITIVE
    override fun hasReadableData() = bytes != null
    override fun readFully(): ByteArray {
        reads++
        if (fault == Fault.Read) throw injected
        if (readFailures > 0) {
            readFailures--
            throw injected
        }
        return requireNotNull(bytes).copyOf()
    }
    override fun startWrite(): AtomicDocumentPendingWrite {
        starts++
        return object : AtomicDocumentPendingWrite {
            private val pending = ByteArrayOutputStream()
            override fun write(bytes: ByteArray) {
                if (fault == Fault.Write) throw injected
                pending.write(bytes)
            }
            override fun sync() { if (fault == Fault.Sync) throw injected }
            override fun commit() {
                commits++
                if (fault == Fault.CommitBefore) throw injected
                if (fault != Fault.VerifyMismatch) bytes = pending.toByteArray()
                if (fault == Fault.CommitAfter) throw injected
                readFailures = when (fault) { Fault.VerifyOnce -> 1; Fault.VerifyTwice -> 2; else -> 0 }
            }
            override fun abort() {
                aborts++
                // Ensure even suppressed recovery errors cannot enter the diagnostic output.
                throw IOException(SENSITIVE)
            }
        }
    }
}
