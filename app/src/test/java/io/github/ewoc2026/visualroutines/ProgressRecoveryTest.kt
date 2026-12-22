package io.github.ewoc2026.visualroutines

import android.content.SharedPreferences
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Inject faults at the same boundaries as the file backend, then reopen with no injected fault. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressRecoveryTest {
    private val f = ProgressFixture()
    private val catalog = f.catalog
    private val a = f.first
    private val b = f.second
    private val beforeCommit = listOf(Fault.Start, Fault.Write, Fault.Sync)

    private fun failing(fault: Fault) = f.open(FaultBackend(f.file, fault))

    @Test fun failedImportLeavesOnlyTheOriginalSlot() = runBlocking {
        f.seedIds()
        val before = f.preferences.all
        for (fault in beforeCommit) {
            assertEquals(ProgressResult.Failure.NotCommitted, failing(fault).start(catalog, b.id, UUID.randomUUID()))
            assertEquals(before, f.preferences.all)
            assertFalse(f.file.exists())
        }
        assertEquals(ProgressResult.Failure.Uncertain, failing(Fault.CommitLost).load(catalog))
        assertEquals(before, f.preferences.all)
        assertFalse(f.file.exists())
        val recovered = f.open().load(catalog).verified()
        assertEquals(setOf(a.id), recovered.runs.keys)
        assertEquals(f.marked(a), recovered.runs.getValue(a.id).session)
        assertTrue(f.preferences.all.isEmpty())
    }

    @Test fun interruptedMergeKeepsTheOriginalAndTheOtherRunUntilSuccessfulRetry() = runBlocking {
        f.seedIds(a)
        val source = f.preferences.all
        val hidden = RoutineCatalog(listOf(b))
        val other = f.open().start(hidden, b.id, UUID.randomUUID()).run(b)
        val reserved = f.file.readBytes()
        assertEquals(ProgressResult.Failure.NotCommitted, failing(Fault.Sync).load(catalog))
        assertArrayEquals(reserved, f.file.readBytes())
        assertEquals(source, f.preferences.all)
        assertEquals(other, f.open().load(hidden).run(b))
        assertEquals(ProgressResult.Failure.Uncertain, failing(Fault.BothReads).load(catalog))
        assertEquals(source, f.preferences.all)
        val merged = f.open().load(catalog).verified()
        assertEquals(other, merged.runs[b.id])
        assertEquals(f.marked(a), merged.runs.getValue(a.id).session)
        assertTrue(f.preferences.all.isEmpty())
        assertEquals(merged, f.open().load(catalog).verified())
    }

    @Test fun lostImportAcknowledgementAndInterruptedCleanupNeverDuplicateOrReviveARun() = runBlocking {
        f.seedIds()
        val before = f.preferences.all
        assertEquals(ProgressResult.Failure.Uncertain, failing(Fault.BothReads).load(catalog))
        val committed = f.file.readBytes()
        assertEquals(before, f.preferences.all)
        val blockedCleanup = object : SharedPreferences by f.preferences {
            override fun edit(): SharedPreferences.Editor = throw IOException("Interrupted cleanup")
        }
        val checked = f.open(source = blockedCleanup).load(catalog).verified()
        assertTrue(checked.cleanupPending)
        assertEquals(setOf(a.id), checked.runs.keys)
        assertArrayEquals(committed, f.file.readBytes())
        val removed = f.open(source = blockedCleanup).remove(catalog, checked.runs.getValue(a.id)).verified()
        assertTrue(removed.cleanupPending)
        assertEquals(before, f.preferences.all)
        val reopened = f.open().load(catalog).verified()
        assertFalse(reopened.cleanupPending)
        assertTrue(reopened.runs.isEmpty())
        assertTrue(f.preferences.all.isEmpty())
        assertTrue(f.open().load(catalog).verified().runs.isEmpty())
    }

    @Test fun cleanupNeverClearsAChangedLegacySource() = runBlocking {
        f.seedIds()
        assertEquals(ProgressResult.Failure.Uncertain, failing(Fault.BothReads).load(catalog))
        f.seedIds(b)
        val changed = f.preferences.all
        val reopened = f.open().load(catalog).verified()
        assertTrue(reopened.cleanupPending)
        assertEquals(f.marked(a), reopened.runs.getValue(a.id).session)
        assertEquals(1, reopened.runs.size)
        assertEquals(changed, f.preferences.all)
    }

    @Test fun failedSaveAndRemovalPreserveBothPreviouslyVerifiedRuns() = runBlocking {
        val first = f.open().start(catalog, a.id, UUID.randomUUID()).run(a)
        val both = f.open().start(catalog, b.id, UUID.randomUUID()).verified()
        val bytes = f.file.readBytes()
        for (fault in beforeCommit + listOf(Fault.CommitLost, Fault.SilentCommitLoss)) {
            val result = if (fault in beforeCommit) {
                ProgressResult.Failure.NotCommitted
            } else {
                ProgressResult.Failure.Uncertain
            }
            assertEquals(result, failing(fault).save(catalog, first, f.marked(a)))
            assertArrayEquals(bytes, f.file.readBytes())
            assertEquals(both, f.open().load(catalog).verified())
            assertEquals(result, failing(fault).remove(catalog, first))
            assertArrayEquals(bytes, f.file.readBytes())
            assertEquals(both, f.open().load(catalog).verified())
        }
        val saved = f.open().save(catalog, first, f.marked(a)).run(a)
        assertEquals(f.marked(a), saved.session)
        assertEquals(both.runs - a.id, f.open().remove(catalog, saved).verified().runs)
        assertEquals(both.runs - a.id, f.open().load(catalog).verified().runs)
    }

    @Test fun oneFailedReadbackOrExceptionAfterCommitCanBeReconciled() = runBlocking {
        val token = UUID.randomUUID()
        val first = failing(Fault.AfterCommit).start(catalog, a.id, token).run(a)
        val saved = failing(Fault.Readback).save(catalog, first, f.marked(a)).run(a)
        assertEquals(saved, f.open().load(catalog).run(a))
        assertTrue(failing(Fault.Readback).remove(catalog, saved).verified().runs.isEmpty())
        assertTrue(f.open().load(catalog).verified().runs.isEmpty())
    }

    @Test fun uncertainStartUpdateAndRemovalRetriesAreIdempotent() = runBlocking {
        val other = f.open().start(catalog, b.id, UUID.randomUUID()).run(b)
        val token = UUID.randomUUID()
        val uncertain = ProgressResult.Failure.Uncertain
        assertEquals(uncertain, failing(Fault.BothReads).start(catalog, a.id, token))
        val started = f.open().load(catalog).run(a)
        assertEquals(started, f.open().start(catalog, a.id, token).run(a))
        assertEquals(uncertain, failing(Fault.BothReads).save(catalog, started, f.marked(a)))
        val saved = f.open().load(catalog).run(a)
        assertEquals(2L, saved.revision)
        assertEquals(saved, f.open().save(catalog, started, f.marked(a)).run(a))
        assertEquals(uncertain, failing(Fault.BothReads).remove(catalog, saved))
        assertEquals(mapOf(b.id to other), f.open().load(catalog).verified().runs)
        assertEquals(mapOf(b.id to other), f.open().remove(catalog, saved).verified().runs)
    }

    @Test fun readErrorsNeverFallBackToOldPreferencesOrOverwriteTheDocument() = runBlocking {
        val stored = f.open().start(catalog, a.id, UUID.randomUUID()).run(a)
        f.seedIds(b)
        val before = f.preferences.all
        val bytes = f.file.readBytes()
        assertEquals(ProgressResult.Failure.Unreadable, failing(Fault.Read).load(catalog))
        assertEquals(ProgressResult.Failure.Unreadable, failing(Fault.Read).start(catalog, b.id, UUID.randomUUID()))
        assertEquals(ProgressResult.Failure.Unreadable, failing(Fault.Read).remove(catalog, stored))
        assertArrayEquals(bytes, f.file.readBytes())
        assertEquals(mapOf(a.id to stored), f.open().load(catalog).verified().runs)
        assertEquals(before, f.preferences.all)
    }

    private enum class Fault { Read, Start, Write, Sync, CommitLost, SilentCommitLoss, AfterCommit, Readback, BothReads }

    private class FaultBackend(
        file: File,
        private val fault: Fault,
        private val disk: AtomicDocumentBackend = AndroidXAtomicDocumentBackend(file),
    ) : AtomicDocumentBackend by disk {
        private var blockedReads = 0

        private fun fail(): Nothing = throw IOException("Injected progress fault")

        override fun readFully(): ByteArray {
            if (fault == Fault.Read) fail()
            if (blockedReads > 0) {
                blockedReads--
                fail()
            }
            return disk.readFully()
        }

        override fun startWrite(): AtomicDocumentPendingWrite {
            if (fault == Fault.Start) fail()
            val pending = disk.startWrite()
            return object : AtomicDocumentPendingWrite by pending {
                override fun write(bytes: ByteArray) {
                    if (fault == Fault.Write) {
                        pending.write(bytes.copyOf(bytes.size / 2))
                        fail()
                    }
                    pending.write(bytes)
                }

                override fun sync() {
                    if (fault == Fault.Sync) fail()
                    pending.sync()
                }

                override fun commit() {
                    if (fault == Fault.CommitLost || fault == Fault.SilentCommitLoss) {
                        pending.abort()
                        if (fault == Fault.CommitLost) fail()
                        return
                    }
                    pending.commit()
                    when (fault) {
                        Fault.AfterCommit -> fail()
                        Fault.Readback -> blockedReads = 1
                        Fault.BothReads -> blockedReads = 2
                        else -> Unit
                    }
                }
            }
        }
    }
}
