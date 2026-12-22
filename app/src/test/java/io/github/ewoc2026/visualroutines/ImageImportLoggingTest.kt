package io.github.ewoc2026.visualroutines

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/** Local fault evidence using real image processing and files; no device-provider claim. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageImportLoggingTest {
    @get:Rule val temporary = TemporaryFolder()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val settings get() = SharedPreferencesSettingsStore(app)
    private fun enable(value: Boolean) { settings.save(settings.load().copy(technicalErrorLoggingEnabled = value)) }
    private fun logs() = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG)

    @Test fun applicationOwnedImporterReadsTheCurrentChoiceAndNeverReplaysFailures() {
        val store = app.importedImages
        store.beginDraft(DRAFT, emptySet())
        val before = snapshot(app.noBackupFilesDir)
        var opens = 0
        fun failImport() = assertThrows(ImageImportException::class.java) {
            store.importImage(DRAFT) { opens++; throw IOException(SENSITIVE) }
        }
        assertFalse(settings.load().technicalErrorLoggingEnabled)
        assertEquals(ImageImportFailure.UNREADABLE, failImport().failure)
        assertTrue(logs().isEmpty())
        enable(true)
        assertTrue(logs().isEmpty())
        failImport()
        assertOnlyEntry("import", "unreadable")
        enable(false)
        failImport()
        assertEquals(1, logs().size)
        assertEquals(3, opens)
        assertEquals(before, snapshot(app.noBackupFilesDir))
    }

    @Test fun technicalFailuresKeepTheirCategoriesAndExistingImageBytes() {
        for (fault in Fault.entries) {
            ShadowLog.clear()
            val fixture = Fixture(TechnicalErrorLogger({ true }))
            val error = fixture.fail(fault)
            val preparation = fault == Fault.DraftDirectory || fault == Fault.DraftPins
            val unreadable = fault in listOf(Fault.NullSource, Fault.DeniedSource, Fault.Read, Fault.Close)
            assertEquals(fault.name, if (unreadable) ImageImportFailure.UNREADABLE else ImageImportFailure.STORAGE, error.failure)
            assertOnlyEntry(if (preparation) "prepare_draft" else "import", if (unreadable) "unreadable" else "storage")
            fixture.assertRetained()
            assertFalse(fixture.root.walkTopDown().any { it.extension == "source" })
            if (fault == Fault.InactiveDraft || preparation) assertEquals(0, fixture.opens)
        }
    }

    @Test fun brokenOptInReadersAndSinksCannotChangeErrorsInputIoOrCleanup() {
        val variants = listOf(
            TechnicalErrorLogger.Disabled,
            TechnicalErrorLogger({ true }, imageImportSink = ImageImportFailureSink { _, _ -> }),
            TechnicalErrorLogger({ true }, imageImportSink = ImageImportFailureSink { _, _ ->
                throw IllegalStateException(SENSITIVE, IOException(SENSITIVE))
            }),
            TechnicalErrorLogger({ throw IllegalStateException(SENSITIVE) },
                imageImportSink = ImageImportFailureSink { _, _ -> fail("Failed opt-in reads must not emit anything") }),
        )
        for (fault in Fault.entries) {
            val outcomes = variants.map { logger ->
                val fixture = Fixture(logger)
                val error = fixture.fail(fault)
                fixture.assertRetained()
                listOf(error.javaClass, error.failure, error.message, error.cause,
                    fixture.opens, fixture.reads, fixture.closes, snapshot(fixture.root))
            }
            outcomes.drop(1).forEach { assertEquals(fault.name, outcomes.first(), it) }
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun sinkRunsAfterCleanupOutsideTheImageMonitorAndTheSameErrorReachesTheCaller() {
        lateinit var fixture: Fixture
        var events = 0
        var before: Map<String, List<Byte>> = emptyMap()
        val logger = TechnicalErrorLogger({ true }, imageImportSink = ImageImportFailureSink { _, _ ->
            assertFalse(Thread.holdsLock(fixture.store))
            assertEquals(before, snapshot(fixture.root))
            events++
        })
        fixture = Fixture(logger)
        fixture.ready()
        before = snapshot(fixture.root)
        val original = ImageImportException(ImageImportFailure.UNREADABLE).apply {
            addSuppressed(IOException(SENSITIVE))
        }
        var closes = 0
        val observed = assertThrows(ImageImportException::class.java) {
            fixture.store.importImage(DRAFT) {
                object : InputStream() {
                    override fun read(): Int = throw original
                    override fun close() { closes++ }
                }
            }
        }
        assertSame(original, observed)
        assertEquals(1, closes)
        assertEquals(1, events)
        assertThrows(IllegalArgumentException::class.java) { fixture.store.beginDraft(SENSITIVE, emptySet()) }
        assertEquals(1, events)
        // A later explicit retry remains possible; logging does not retry the failed call.
        requireNotNull(fixture.store.decode(fixture.store.importImage(DRAFT) { fixture.source.inputStream() }, 400)).recycle()
        assertEquals(1, events)

        fixture = Fixture(logger)
        fixture.drafts.writeText(SENSITIVE)
        before = snapshot(fixture.root)
        assertThrows(ImageImportException::class.java) { fixture.store.beginDraft(DRAFT, emptySet()) }
        assertEquals(2, events)
    }

    @Test fun successInputRefusalsCancellationPublicationAndPreviewFailuresStayQuiet() {
        var optInReads = 0
        val logger = TechnicalErrorLogger(isEnabled = { optInReads++; true })
        val fixture = Fixture(logger)
        fixture.ready()
        val imported = fixture.store.importImage(DRAFT) { fixture.source.inputStream() }
        requireNotNull(fixture.store.decode(imported, 400)).recycle()
        assertEquals(ImageImportFailure.UNSUPPORTED, assertThrows(ImageImportException::class.java) {
            fixture.store.importImage(DRAFT) { ByteArrayInputStream(SENSITIVE.toByteArray()) }
        }.failure)
        val endless = object : InputStream() {
            override fun read(): Int = 0
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int = length
        }
        assertEquals(ImageImportFailure.TOO_LARGE, assertThrows(ImageImportException::class.java) {
            fixture.store.importImage(DRAFT) { endless }
        }.failure)
        assertEquals(ImageImportFailure.TOO_LARGE, assertThrows(ImageImportException::class.java) {
            fixture.store.importImage(DRAFT) { throw OutOfMemoryError(SENSITIVE) }
        }.failure)
        fixture.assertRetained()
        fixture.store.finishDraft(DRAFT)
        assertNull(fixture.store.decode("../$SENSITIVE", 400))

        val blocked = File(fixture.root, "blocked-publication").apply { writeText(SENSITIVE) }
        val publicationStore = ImportedImageStore(blocked, File(fixture.root, "publication-drafts"), logger)
        publicationStore.beginDraft(DRAFT, emptySet())
        val id = publicationStore.importImage(DRAFT) { fixture.source.inputStream() }
        assertThrows(ImageImportException::class.java) { publicationStore.prepareForSave(setOf(id)) }
        requireNotNull(publicationStore.decode(id, 400)).recycle()
        assertEquals(0, optInReads)
        assertTrue(logs().isEmpty())
    }

    @Test fun concurrentAndRepeatedFailuresRetainTheirOwnOperationAndKind() {
        val entries = ConcurrentLinkedQueue<Pair<ImageImportOperation, ImageImportDiagnosticKind>>()
        val logger = TechnicalErrorLogger({ true }, imageImportSink = ImageImportFailureSink { operation, kind ->
            entries.add(operation to kind)
        })
        val fixtures = listOf(Fixture(logger), Fixture(logger))
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        try {
            val results = listOf(Fault.Read, Fault.DraftPins).mapIndexed { index, fault ->
                executor.submit<ImageImportFailure> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    fixtures[index].fail(fault).failure
                }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            assertEquals(ImageImportFailure.UNREADABLE, results[0].get(5, TimeUnit.SECONDS))
            assertEquals(ImageImportFailure.STORAGE, results[1].get(5, TimeUnit.SECONDS))
            assertEquals(2, entries.size)
            assertEquals(setOf(ImageImportOperation.Import to ImageImportDiagnosticKind.Unreadable,
                ImageImportOperation.PrepareDraft to ImageImportDiagnosticKind.Storage), entries.toSet())
            assertThrows(ImageImportException::class.java) { fixtures[1].store.beginDraft(DRAFT, emptySet()) }
            assertEquals(3, entries.size)
        } finally {
            start.countDown()
            executor.shutdownNow()
        }
    }

    private fun assertOnlyEntry(operation: String, kind: String) {
        val entry = logs().single()
        assertEquals("image_import operation=$operation kind=$kind outcome=failed", entry.msg)
        assertEquals(Log.WARN, entry.type)
        assertNull(entry.throwable)
        listOf(SENSITIVE, DRAFT, OLD_IMAGE, DRAFT_IMAGE).forEach { assertFalse(entry.msg.contains(it)) }
    }

    private fun snapshot(root: File): Map<String, List<Byte>> = root.walkTopDown().filter { it.isFile }
        .associate { it.relativeTo(root).path to it.readBytes().toList() }

    private inner class Fixture(logger: TechnicalErrorLogger) {
        val root = temporary.newFolder()
        val images = File(root, "images").apply { mkdirs() }
        val drafts = File(root, "drafts")
        val source = File(root, "source.png")
        val store = ImportedImageStore(images, drafts, logger)
        private val bytes = ByteArrayOutputStream().also { output ->
            Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.BLUE)
                check(compress(Bitmap.CompressFormat.PNG, 100, output))
                recycle()
            }
        }.toByteArray()
        var opens = 0
        var reads = 0
        var closes = 0
        private var hasDraftImage = false
        init {
            source.writeBytes(bytes)
            File(images, "$OLD_IMAGE.png").writeBytes(bytes)
        }
        fun ready() {
            store.beginDraft(DRAFT, setOf(OLD_IMAGE))
            File(drafts, "$DRAFT/$DRAFT_IMAGE.png").writeBytes(bytes)
            hasDraftImage = true
        }
        fun assertRetained() {
            assertArrayEquals(bytes, source.readBytes())
            assertArrayEquals(bytes, File(images, "$OLD_IMAGE.png").readBytes())
            if (hasDraftImage) {
                val directory = File(root, "retained-draft").takeIf { it.exists() } ?: File(drafts, DRAFT)
                assertArrayEquals(bytes, File(directory, "$DRAFT_IMAGE.png").readBytes())
                assertEquals(OLD_IMAGE, File(directory, "pins").readText())
            }
        }
        fun fail(fault: Fault): ImageImportException {
            when (fault) {
                Fault.DraftDirectory -> drafts.writeText(SENSITIVE)
                Fault.DraftPins -> { drafts.mkdirs(); File(drafts, DRAFT).writeText(SENSITIVE) }
                Fault.InactiveDraft -> Unit
                else -> ready()
            }
            return assertThrows(ImageImportException::class.java) {
                if (fault == Fault.DraftDirectory || fault == Fault.DraftPins) {
                    store.beginDraft(DRAFT, setOf(OLD_IMAGE))
                } else {
                    store.importImage(DRAFT) {
                        opens++
                        when (fault) {
                            Fault.NullSource -> null
                            Fault.DeniedSource -> throw SecurityException(SENSITIVE)
                            Fault.Unclassified -> throw IllegalStateException(SENSITIVE)
                            else -> {
                                if (fault == Fault.SourceWrite) {
                                    // Simulate a changed destination without destroying existing draft bytes.
                                    check(File(drafts, DRAFT).renameTo(File(root, "retained-draft")))
                                    File(drafts, DRAFT).writeText(SENSITIVE)
                                }
                                object : ByteArrayInputStream(bytes) {
                                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                                        reads++
                                        if (fault == Fault.Read && reads == 2) throw IOException(SENSITIVE)
                                        return super.read(buffer, offset, length)
                                    }
                                    override fun close() {
                                        closes++
                                        super.close()
                                        if (fault == Fault.Close) throw IOException(SENSITIVE)
                                        if (fault == Fault.TargetWrite) {
                                            val sourceFile = File(drafts, DRAFT).listFiles()!!.single { it.extension == "source" }
                                            check(File(sourceFile.parentFile, "${sourceFile.nameWithoutExtension}.png").mkdir())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private enum class Fault { DraftDirectory, DraftPins, InactiveDraft, NullSource, DeniedSource, Read, Close, SourceWrite, TargetWrite, Unclassified }
    private companion object {
        const val DRAFT = "11111111-1111-4111-8111-111111111111"
        const val OLD_IMAGE = "22222222-2222-4222-8222-222222222222"
        const val DRAFT_IMAGE = "33333333-3333-4333-8333-333333333333"
        const val SENSITIVE = "Synthetic person@example.invalid /private/path content://provider.invalid/private-image"
    }
}
