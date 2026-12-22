package io.github.ewoc2026.visualroutines

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/** Real-file publication faults; does not establish device storage or process-death behavior. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImagePublicationLoggingTest {
    @get:Rule val temporary = TemporaryFolder()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val settings get() = SharedPreferencesSettingsStore(app)
    private fun enable(value: Boolean) { settings.save(settings.load().copy(technicalErrorLoggingEnabled = value)) }
    private fun logs() = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG)

    @Test fun applicationWiringReadsTheCurrentChoiceWithoutReplayingEarlierFailures() {
        val images = app.importedImages
        images.beginDraft(DRAFT, emptySet())
        val id = images.importImage(DRAFT) { png().inputStream() }
        val destination = File(app.filesDir, ImportedImageStore.DIRECTORY_NAME).apply { mkdirs() }
        File(destination, "$id.png").apply { mkdir(); File(this, "blocker").writeText(SENSITIVE) }
        val before = snapshot(app.noBackupFilesDir)
        val repo = app.routineRepository
        fun save() = assertThrows(RoutineStoreException::class.java) {
            repo.createRoutine(NEW_ROUTINE, SENSITIVE, listOf(step(id)))
        }
        assertFalse(settings.load().technicalErrorLoggingEnabled)
        save()
        assertTrue(logs().isEmpty())
        enable(true)
        assertTrue(logs().isEmpty())
        repeat(2) { save() }
        assertEntries(2)
        enable(false)
        save()
        assertEntries(2)
        assertEquals(before, snapshot(app.noBackupFilesDir))
        assertFalse(JsonRoutineStore.appPrivateFile(app.filesDir).exists())
        assertFalse(File(destination, "$id.pending").exists())
        requireNotNull(images.decode(id, 400)).recycle()
    }

    @Test fun createAndUpdateFailuresEmitOnceAndNeverEnterTheRequestedRoutineMutation() {
        for (fault in Fault.entries) for (update in listOf(false, true)) {
            ShadowLog.clear()
            val fixture = Fixture(TechnicalErrorLogger({ true }), fault)
            val original = fixture.catalog.readBytes()
            val error = fixture.fail(update)
            assertEquals("Could not retain the selected image.", error.message)
            assertNull(error.cause)
            assertFalse(error.mayHaveCommitted)
            assertEntries(1)
            assertEquals(1, fixture.delegate.loads)
            assertEquals(0, fixture.delegate.creates + fixture.delegate.updates)
            assertArrayEquals(original, fixture.catalog.readBytes())
            fixture.assertImagesRetained()
            assertFalse(fixture.root.walkTopDown().any { it.isFile && it.extension == "pending" })
            if (fault == Fault.SecondPublication) {
                assertArrayEquals(fixture.bytes, File(fixture.published, "$FIRST.png").readBytes())
            }
        }
    }

    @Test fun preferenceAndSinkExceptionsPreserveErrorsCallsAndAllFileBytes() {
        val variants = listOf(
            TechnicalErrorLogger.Disabled,
            TechnicalErrorLogger({ true }, imagePublicationSink = ImagePublicationFailureSink {}),
            TechnicalErrorLogger({ true }, imagePublicationSink = ImagePublicationFailureSink {
                throw IllegalStateException(SENSITIVE, IOException(SENSITIVE))
            }),
            TechnicalErrorLogger({ throw IllegalStateException(SENSITIVE) },
                imagePublicationSink = ImagePublicationFailureSink { fail("Failed preference reads must stay quiet") }),
        )
        for (fault in Fault.entries) for (update in listOf(false, true)) {
            val outcomes = variants.map { logger ->
                val fixture = Fixture(logger, fault)
                val error = fixture.fail(update)
                fixture.assertImagesRetained()
                listOf(error.javaClass, error.message, error.kind, error.cause, error.mayHaveCommitted,
                    fixture.delegate.loads, fixture.delegate.creates, fixture.delegate.updates, snapshot(fixture.root))
            }
            outcomes.drop(1).forEach { assertEquals("$fault update=$update", outcomes.first(), it) }
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun sinkRunsAfterTemporaryFileCleanupAndOutsideTheRepositoryMonitor() {
        lateinit var fixture: Fixture
        lateinit var before: Map<String, List<Byte>>
        var events = 0
        val logger = TechnicalErrorLogger({ true }, imagePublicationSink = ImagePublicationFailureSink {
            assertFalse(Thread.holdsLock(fixture.images))
            assertEquals(before, snapshot(fixture.root))
            assertEquals(1, fixture.delegate.loads)
            assertEquals(0, fixture.delegate.creates + fixture.delegate.updates)
            events++
        })
        fixture = Fixture(logger, Fault.Publication)
        before = snapshot(fixture.root)
        val error = fixture.fail(update = true)
        assertEquals("Could not retain the selected image.", error.message)
        assertEquals(1, events)
    }

    @Test fun partialPublicationKeepsBothCopiesAndAllowsAnExplicitRetry() {
        val fixture = Fixture(TechnicalErrorLogger({ true }), Fault.SecondPublication)
        val originalCatalog = fixture.catalog.readBytes()
        fixture.fail(update = true)
        assertEntries(1)
        assertArrayEquals(originalCatalog, fixture.catalog.readBytes())
        assertArrayEquals(fixture.bytes, File(fixture.published, "$FIRST.png").readBytes())
        fixture.assertImagesRetained()
        assertTrue(requireNotNull(fixture.blocker).deleteRecursively())
        val result = fixture.repository.updateRoutine(OLD_ROUTINE, SENSITIVE, fixture.steps)
        assertEquals(listOf(FIRST, SECOND, FIRST), result.routines.single().steps.map { it.image?.assetId })
        assertArrayEquals(fixture.bytes, File(fixture.published, "$SECOND.png").readBytes())
        fixture.assertImagesRetained()
        assertEntries(1)
        assertEquals(1, fixture.delegate.updates)
    }

    @Test fun successfulPublicationAndLaterRoutineErrorsDoNotProduceImageFailureEntries() {
        var optInReads = 0
        val fixture = Fixture(TechnicalErrorLogger({ optInReads++; true }))
        fixture.repository.createRoutine(NEW_ROUTINE, "$SENSITIVE 2", fixture.steps + step(MISSING))
        fixture.repository.updateRoutine(OLD_ROUTINE, SENSITIVE, fixture.steps)
        fixture.repository.reorderUserRoutines(listOf(NEW_ROUTINE, OLD_ROUTINE))
        fixture.repository.deleteRoutine(NEW_ROUTINE)
        assertEquals(0, optInReads)
        assertTrue(logs().isEmpty())
        fixture.assertImagesRetained()

        val corrupt = Fixture(TechnicalErrorLogger({ true }))
        corrupt.catalog.writeText(SENSITIVE)
        corrupt.fail(update = false)
        assertEquals(listOf("routine_save stage=unknown outcome=unknown"), logs().map { it.msg })
        assertNull(logs().single().throwable)
        assertEquals(SENSITIVE, corrupt.catalog.readText())
        assertEquals(1, corrupt.delegate.creates)
        for (id in listOf(FIRST, SECOND)) {
            assertArrayEquals(corrupt.bytes, File(corrupt.published, "$id.png").readBytes())
        }
        corrupt.assertImagesRetained()
    }

    @Test fun concurrentAndRepeatedAttemptsRetainOneIndependentEventEach() {
        val events = AtomicInteger()
        val logger = TechnicalErrorLogger({ true }, imagePublicationSink = ImagePublicationFailureSink {
            events.incrementAndGet()
        })
        val fixtures = listOf(Fixture(logger, Fault.PendingFile), Fixture(logger, Fault.SecondPublication))
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        try {
            val futures = fixtures.map { fixture -> executor.submit<RoutineStoreException> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                fixture.fail(update = true)
            } }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            futures.forEach { assertFalse(it.get(5, TimeUnit.SECONDS).mayHaveCommitted) }
            assertEquals(2, events.get())
            fixtures.first().fail(update = false)
            assertEquals(3, events.get())
        } finally {
            start.countDown()
            executor.shutdownNow()
        }
    }

    private fun assertEntries(count: Int) {
        assertEquals(count, logs().size)
        logs().forEach { entry ->
            assertEquals("image_publish outcome=failed", entry.msg)
            assertEquals(Log.WARN, entry.type)
            assertNull(entry.throwable)
            listOf(SENSITIVE, DRAFT, FIRST, SECOND, OLD_IMAGE, OLD_ROUTINE, NEW_ROUTINE).forEach {
                assertFalse(entry.msg.contains(it))
            }
        }
    }

    private fun snapshot(root: File): Map<String, List<Byte>> = root.walkTopDown().filter { it.isFile }
        .associate { it.relativeTo(root).path to it.readBytes().toList() }

    private fun png() = ByteArrayOutputStream().also { output ->
        Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
            check(compress(Bitmap.CompressFormat.PNG, 100, output))
            recycle()
        }
    }.toByteArray()

    private fun step(id: String) = RoutineStepContent(SENSITIVE, note = SENSITIVE,
        image = RoutineStepImage(RoutineImageSource.IMPORTED, id, RoutineImageSemanticRole.INFORMATIVE, SENSITIVE))

    private inner class Fixture(logger: TechnicalErrorLogger, fault: Fault? = null) {
        val root = temporary.newFolder()
        val bytes = png()
        val source = File(root, "source.png").apply { writeBytes(bytes) }
        val published = File(root, "destination/images")
        val drafts = File(root, "drafts")
        val images = ImportedImageStore(published, drafts, logger)
        val catalog = JsonRoutineStore.appPrivateFile(root)
        private val jsonRepository = JsonRoutineRepository(JsonRoutineStore(catalog), emptyList(), logger)
        val delegate = CountingRepository(jsonRepository)
        val repository = ImageRoutineRepository(delegate, images, logger)
        val steps = listOf(step(FIRST), step(SECOND), step(FIRST))
        val blocker: File?
        private val hasOldImage = fault != Fault.Directory
        init {
            jsonRepository.createRoutine(OLD_ROUTINE, "Original routine", listOf(step(OLD_IMAGE)))
            images.beginDraft(DRAFT, setOf(OLD_IMAGE))
            for (id in listOf(FIRST, SECOND)) File(drafts, "$DRAFT/$id.png").writeBytes(bytes)
            if (hasOldImage) {
                check(published.mkdirs())
                File(published, "$OLD_IMAGE.png").writeBytes(bytes)
            }
            blocker = when (fault) {
                Fault.Directory -> requireNotNull(published.parentFile).apply { writeText(SENSITIVE) }
                Fault.PendingFile -> File(published, "$FIRST.pending")
                Fault.Publication -> File(published, "$FIRST.png")
                Fault.SecondPublication -> File(published, "$SECOND.png")
                null -> null
            }
            if (blocker != null && fault != Fault.Directory) {
                check(blocker.mkdir())
                File(blocker, "blocker").writeText(SENSITIVE)
            }
        }
        fun fail(update: Boolean): RoutineStoreException = assertThrows(RoutineStoreException::class.java) {
            if (update) repository.updateRoutine(OLD_ROUTINE, SENSITIVE, steps)
            else repository.createRoutine(NEW_ROUTINE, SENSITIVE, steps)
        }
        fun assertImagesRetained() {
            assertArrayEquals(bytes, source.readBytes())
            for (id in listOf(FIRST, SECOND)) assertArrayEquals(bytes, File(drafts, "$DRAFT/$id.png").readBytes())
            assertEquals(OLD_IMAGE, File(drafts, "$DRAFT/pins").readText())
            if (hasOldImage) assertArrayEquals(bytes, File(published, "$OLD_IMAGE.png").readBytes())
        }
    }

    private class CountingRepository(private val delegate: RoutineRepository) : RoutineRepository by delegate {
        var loads = 0
        var creates = 0
        var updates = 0
        override fun loadCatalog(): RoutineCatalog { loads++; return delegate.loadCatalog() }
        override fun createRoutine(routineId: String, title: String, steps: List<RoutineStepContent>,
            readingLanguage: RoutineReadingLanguage): RoutineCatalog {
            creates++
            return delegate.createRoutine(routineId, title, steps, readingLanguage)
        }
        override fun updateRoutine(routineId: String, title: String, steps: List<RoutineStepContent>,
            readingLanguage: RoutineReadingLanguage): RoutineCatalog {
            updates++
            return delegate.updateRoutine(routineId, title, steps, readingLanguage)
        }
    }

    private enum class Fault { Directory, PendingFile, Publication, SecondPublication }
    private companion object {
        const val DRAFT = "11111111-1111-4111-8111-111111111111"
        const val FIRST = "22222222-2222-4222-8222-222222222222"
        const val SECOND = "33333333-3333-4333-8333-333333333333"
        const val OLD_IMAGE = "44444444-4444-4444-8444-444444444444"
        const val OLD_ROUTINE = "55555555-5555-4555-8555-555555555555"
        const val NEW_ROUTINE = "66666666-6666-4666-8666-666666666666"
        const val MISSING = "77777777-7777-4777-8777-777777777777"
        const val SENSITIVE = "x@example.invalid /private/path content://test.invalid/pic"
    }
}
