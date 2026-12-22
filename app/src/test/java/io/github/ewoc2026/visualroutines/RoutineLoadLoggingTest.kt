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

/** Local fault evidence for standalone loads; real release-device Logcat remains separate. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoutineLoadLoggingTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val settings get() = SharedPreferencesSettingsStore(app)
    private val bundled = listOf(Routine("bundled-example", "Example", listOf(RoutineStep("step", "Example step"))))
    private fun repository(backend: LoadFaultBackend, logger: TechnicalErrorLogger) = RoutineLoadLoggingRepository(
        JsonRoutineRepository(JsonRoutineStore(AtomicDocumentIo(backend), LOAD_SENSITIVE), bundled, logger), logger,
    )
    private fun enable(value: Boolean) { settings.save(settings.load().copy(technicalErrorLoggingEnabled = value)) }
    private fun logs() = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG)

    @Test fun failedLoadsReadTheCurrentOptInWithoutBufferingOrChangingTheFallback() {
        val original = document()
        val backend = LoadFaultBackend(original, LoadFault.Read)
        val repo = repository(backend, TechnicalErrorLogger(isEnabled = { settings.load().technicalErrorLoggingEnabled }))
        fun failLoad() {
            val catalog = repo.loadCatalog()
            assertEquals(bundled, catalog.routines)
            assertTrue(catalog.userRoutineIds.isEmpty())
            assertFalse(catalog.userRoutineDocumentMissing)
            val error = requireNotNull(catalog.userRoutineLoadError)
            assertEquals(RoutineStoreFailureKind.Read, error.kind)
            assertSame(backend.injected, error.cause!!.cause)
        }
        assertFalse(settings.load().technicalErrorLoggingEnabled)
        failLoad()
        assertTrue(logs().isEmpty())
        enable(true)
        assertTrue(logs().isEmpty())
        failLoad()
        assertOnlyEntry("routine_load kind=read stage=read outcome=not_attempted")
        enable(false)
        failLoad()
        assertEquals(1, logs().size)
        assertArrayEquals(original, backend.bytes)
        assertEquals(3, backend.reads)
        assertEquals(0, backend.starts)
    }

    @Test fun rejectedDocumentsRetainTheirBytesAndNeverLogContentOrAttemptMigration() {
        val invalidDocuments = listOf(
            byteArrayOf(0xc3.toByte(), 0x28) + LOAD_SENSITIVE.encodeToByteArray(),
            LOAD_SENSITIVE.encodeToByteArray(),
            """{"routines":[]}""".encodeToByteArray(),
            """{"formatVersion":4,"routines":"$LOAD_SENSITIVE"}""".encodeToByteArray(),
            """{"formatVersion":4,"routines":[],"$LOAD_SENSITIVE":true}""".encodeToByteArray(),
            document().decodeToString().replace("\"title\":\"$LOAD_SENSITIVE\"", "\"title\":\"\"").encodeToByteArray(),
            document(1).decodeToString().replace(STEP_ID, LOAD_SENSITIVE).encodeToByteArray(),
        )
        val cases = invalidDocuments.map { it to "invalid_document" } +
            (document(999) to "unsupported_format")
        for ((bytes, kind) in cases) {
            ShadowLog.clear()
            val disabledBackend = LoadFaultBackend(bytes)
            val disabled = repository(disabledBackend, TechnicalErrorLogger.Disabled).loadCatalog()
            val backend = LoadFaultBackend(bytes)
            val catalog = repository(backend, TechnicalErrorLogger({ true })).loadCatalog()
            assertEquals(snapshot(disabled, disabledBackend), snapshot(catalog, backend))
            assertEquals(bundled, catalog.routines)
            assertTrue(catalog.userRoutineLoadError!!.message!!.contains(LOAD_SENSITIVE))
            assertOnlyEntry("routine_load kind=$kind stage=unknown outcome=not_attempted")
            assertArrayEquals(bytes, backend.bytes)
            assertEquals(1, backend.reads)
            assertEquals(0, backend.starts)
        }
    }

    @Test fun missingCurrentAndSuccessfullyMigratedDocumentsStayQuiet() {
        val missing = LoadFaultBackend(null)
        val missingCatalog = repository(missing, TechnicalErrorLogger({ true })).loadCatalog()
        assertTrue(missingCatalog.userRoutineDocumentMissing)
        assertNull(missingCatalog.userRoutineLoadError)
        assertEquals(bundled, missingCatalog.routines)
        assertEquals(0, missing.starts)
        for (version in 1..4) {
            val backend = LoadFaultBackend(document(version))
            val repo = repository(backend, TechnicalErrorLogger({ true }))
            val catalog = repo.loadCatalog()
            assertNull(catalog.userRoutineLoadError)
            assertFalse(catalog.userRoutineDocumentMissing)
            assertEquals(setOf(ROUTINE_ID), catalog.userRoutineIds)
            val routine = catalog.routines.first()
            assertEquals(LOAD_SENSITIVE, routine.name)
            assertEquals(STEP_ID, routine.steps.single().id)
            assertEquals(LOAD_SENSITIVE, routine.steps.single().instruction)
            assertEquals(LOAD_SENSITIVE, routine.steps.single().supportingInstruction)
            assertEquals(RoutineReadingLanguage.TalkBackDefault, routine.readingLanguage)
            assertEquals(if (version < 4) 1 else 0, backend.starts)
            val writes = backend.starts
            assertEquals(catalog, repo.loadCatalog())
            assertEquals(writes, backend.starts)
        }
        val empty = LoadFaultBackend("""{"formatVersion":4,"routines":[]}""".encodeToByteArray())
        val emptyCatalog = repository(empty, TechnicalErrorLogger({ true })).loadCatalog()
        assertFalse(emptyCatalog.userRoutineDocumentMissing)
        assertNull(emptyCatalog.userRoutineLoadError)
        assertEquals(bundled, emptyCatalog.routines)
        assertEquals(0, empty.starts)
        assertTrue(logs().isEmpty())
    }

    @Test fun failedMigrationsReportTheOriginalStageAndCertaintyWithoutExtraIo() {
        val cases = listOf(
            Triple(LoadFault.StartWrite, "write", "not_committed"),
            Triple(LoadFault.Write, "write", "not_committed"),
            Triple(LoadFault.Sync, "sync", "not_committed"),
            Triple(LoadFault.CommitBefore, "commit", "uncertain"),
            Triple(LoadFault.CommitAfter, "commit", "uncertain"),
            Triple(LoadFault.VerifyRead, "verify", "uncertain"),
            Triple(LoadFault.VerifyMismatch, "verify", "uncertain"),
        )
        for (version in 1..3) for ((fault, stage, outcome) in cases) {
            ShadowLog.clear()
            val original = document(version)
            val disabledBackend = LoadFaultBackend(original, fault)
            val disabled = repository(disabledBackend, TechnicalErrorLogger.Disabled).loadCatalog()
            val backend = LoadFaultBackend(original, fault)
            val catalog = repository(backend, TechnicalErrorLogger({ true })).loadCatalog()
            assertEquals("$version/$fault", snapshot(disabled, disabledBackend), snapshot(catalog, backend))
            val error = requireNotNull(catalog.userRoutineLoadError)
            assertEquals(RoutineStoreFailureKind.Migration, error.kind)
            assertEquals(outcome == "uncertain", error.mayHaveCommitted)
            assertEquals(stage, (error.cause as AtomicDocumentIoException).operation.description)
            if (fault != LoadFault.VerifyMismatch) assertSame(backend.injected, error.cause!!.cause)
            if (fault == LoadFault.Write || fault == LoadFault.Sync) assertEquals(1, error.cause!!.suppressed.size)
            assertOnlyEntry("routine_load kind=migration stage=$stage outcome=$outcome")
            assertEquals(bundled, catalog.routines)
            assertEquals(1, backend.starts)
            assertEquals(if (stage == "verify") 2 else 1, backend.reads)
            assertEquals(if (outcome == "uncertain") 1 else 0, backend.commits)
            if (fault == LoadFault.CommitAfter || fault == LoadFault.VerifyRead) {
                assertFalse(original.contentEquals(backend.bytes))
            } else {
                assertArrayEquals(original, backend.bytes)
            }
        }
    }

    @Test fun preferenceAndSinkFailuresCannotReplaceTheLoadResultOrTriggerRecovery() {
        val variants = listOf(
            TechnicalErrorLogger.Disabled,
            TechnicalErrorLogger({ true }, loadSink = RoutineLoadFailureSink { _, _, _ -> throw IOException(LOAD_SENSITIVE) }),
            TechnicalErrorLogger({ throw IOException(LOAD_SENSITIVE) },
                loadSink = RoutineLoadFailureSink { _, _, _ -> fail("A failed preference read must not emit anything") }),
        )
        val cases = LoadFault.entries.map { document(3) to it } +
            listOf(LOAD_SENSITIVE.encodeToByteArray() to LoadFault.None, document(999) to LoadFault.None)
        for ((bytes, fault) in cases) {
            val snapshots = variants.map { logger ->
                val backend = LoadFaultBackend(bytes, fault)
                snapshot(repository(backend, logger).loadCatalog(), backend)
            }
            assertEquals(fault.name, snapshots[0], snapshots[1])
            assertEquals(fault.name, snapshots[0], snapshots[2])
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun aLaterExplicitLoadCanReadAnUncertainMigrationWithoutReplayingTheFailure() {
        for (fault in listOf(LoadFault.CommitAfter, LoadFault.VerifyRead)) {
            ShadowLog.clear()
            val backend = LoadFaultBackend(document(3), fault)
            val repo = repository(backend, TechnicalErrorLogger({ true }))
            assertTrue(repo.loadCatalog().userRoutineLoadError!!.mayHaveCommitted)
            val reads = backend.reads
            assertEquals(1, logs().size)
            val catalog = repo.loadCatalog()
            assertNull(catalog.userRoutineLoadError)
            assertEquals(setOf(ROUTINE_ID), catalog.userRoutineIds)
            assertEquals(LOAD_SENSITIVE, catalog.routines.first().name)
            assertEquals(reads + 1, backend.reads)
            assertEquals(1, backend.starts)
            assertEquals(1, logs().size)
        }
    }

    @Test fun concurrentAndRepeatedLoadsKeepTheirOwnCategoriesWithoutSuppression() {
        val entries = ConcurrentLinkedQueue<Triple<RoutineStoreFailureKind, DocumentIoOperation?, DocumentCommitOutcome?>>()
        val logger = TechnicalErrorLogger({ true }, loadSink = RoutineLoadFailureSink { kind, stage, outcome ->
            entries.add(Triple(kind, stage, outcome))
        })
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        try {
            val results = listOf(LoadFault.Read, LoadFault.Sync).map { fault ->
                executor.submit<RoutineCatalog> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    repository(LoadFaultBackend(document(3), fault), logger).loadCatalog()
                }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            results.forEach { assertNotNull(it.get(5, TimeUnit.SECONDS).userRoutineLoadError) }
            assertEquals(2, entries.size)
            assertEquals(setOf(
                Triple(RoutineStoreFailureKind.Read, DocumentIoOperation.READ, DocumentCommitOutcome.NOT_ATTEMPTED),
                Triple(RoutineStoreFailureKind.Migration, DocumentIoOperation.SYNC, DocumentCommitOutcome.NOT_COMMITTED),
            ), entries.toSet())
            assertNotNull(repository(LoadFaultBackend(document(3), LoadFault.Read), logger).loadCatalog().userRoutineLoadError)
            assertEquals(3, entries.size)
        } finally {
            start.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun applicationWiringUsesTheSavedChoiceWithoutNewFilesOrChangesToStoredContent() {
        val file = JsonRoutineStore.appPrivateFile(app.filesDir)
        file.parentFile!!.mkdirs()
        file.writeText(LOAD_SENSITIVE)
        val repo = app.routineRepository
        assertNotNull(repo.loadCatalog().userRoutineLoadError)
        assertTrue(logs().isEmpty())
        fun files() = app.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(app.filesDir).path }.toSet()
        val beforeFiles = files()
        enable(true)
        assertNotNull(repo.loadCatalog().userRoutineLoadError)
        assertOnlyEntry("routine_load kind=invalid_document stage=unknown outcome=not_attempted")
        enable(false)
        assertNotNull(repo.loadCatalog().userRoutineLoadError)
        assertEquals(1, logs().size)
        assertEquals(LOAD_SENSITIVE, file.readText())
        assertEquals(beforeFiles, files())
    }

    private fun assertOnlyEntry(expected: String) {
        val entry = logs().single()
        assertEquals(expected, entry.msg)
        assertEquals(Log.WARN, entry.type)
        assertNull(entry.throwable)
        assertFalse(entry.msg.contains(LOAD_SENSITIVE))
        assertFalse(entry.msg.contains(ROUTINE_ID))
        assertFalse(entry.msg.contains(STEP_ID))
    }

    private fun snapshot(catalog: RoutineCatalog, backend: LoadFaultBackend): List<Any?> {
        val error = catalog.userRoutineLoadError
        val ioError = error?.cause as? AtomicDocumentIoException
        return listOf(catalog.routines, catalog.userRoutineIds, catalog.userRoutineDocumentMissing,
            error?.javaClass, error?.message, error?.kind, error?.mayHaveCommitted,
            error?.cause?.javaClass, error?.cause?.message, ioError?.operation, ioError?.commitOutcome,
            error?.cause?.cause?.message, error?.cause?.suppressed?.map { it.message },
            backend.bytes?.toList(), backend.probes, backend.reads, backend.starts, backend.commits, backend.aborts)
    }

    private fun document(version: Int = 4) = """
        {"formatVersion":$version,"routines":[{"id":"$ROUTINE_ID","title":"$LOAD_SENSITIVE","steps":[
          {"id":"$STEP_ID","instruction":"$LOAD_SENSITIVE","note":"$LOAD_SENSITIVE"}
        ]}]}
    """.trimIndent().encodeToByteArray()

    private companion object {
        const val ROUTINE_ID = "11111111-1111-4111-8111-111111111111"
        const val STEP_ID = "22222222-2222-4222-8222-222222222222"
    }
}

private const val LOAD_SENSITIVE = "Synthetic person@example.invalid /private/sensitive-path routine text"
private enum class LoadFault { None, Read, StartWrite, Write, Sync, CommitBefore, CommitAfter, VerifyRead, VerifyMismatch }

/** Records every I/O call, including presence probes, to detect logging-induced recovery. */
private class LoadFaultBackend(initial: ByteArray?, var fault: LoadFault = LoadFault.None) : AtomicDocumentBackend {
    var bytes = initial?.copyOf()
    var probes = 0
    var reads = 0
    var starts = 0
    var commits = 0
    var aborts = 0
    private var failNextRead = false
    val injected = IOException(LOAD_SENSITIVE, IllegalStateException(LOAD_SENSITIVE)).apply {
        addSuppressed(IOException(LOAD_SENSITIVE))
    }
    override val description = LOAD_SENSITIVE
    override fun hasReadableData(): Boolean { probes++; return bytes != null }
    override fun readFully(): ByteArray {
        reads++
        if (fault == LoadFault.Read) throw injected
        if (failNextRead) {
            failNextRead = false
            throw injected
        }
        return requireNotNull(bytes).copyOf()
    }
    override fun startWrite(): AtomicDocumentPendingWrite {
        starts++
        if (fault == LoadFault.StartWrite) throw injected
        return object : AtomicDocumentPendingWrite {
            private val pending = ByteArrayOutputStream()
            override fun write(bytes: ByteArray) {
                if (fault == LoadFault.Write) throw injected
                pending.write(bytes)
            }
            override fun sync() { if (fault == LoadFault.Sync) throw injected }
            override fun commit() {
                commits++
                if (fault == LoadFault.CommitBefore) throw injected
                if (fault != LoadFault.VerifyMismatch) bytes = pending.toByteArray()
                if (fault == LoadFault.CommitAfter) throw injected
                failNextRead = fault == LoadFault.VerifyRead
            }
            override fun abort() {
                aborts++
                throw IOException(LOAD_SENSITIVE)
            }
        }
    }
}
