package io.github.ewoc2026.visualroutines

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** Local evidence for existing restore rejections, not a disk-write acknowledgement test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressRestoreLoggingTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val preferences get() = app.getSharedPreferences("active_routine", Context.MODE_PRIVATE)
    private val settings get() = SharedPreferencesSettingsStore(app)
    private val routine get() = resourceExamples().first()
    private fun enable(value: Boolean) { settings.save(settings.load().copy(technicalErrorLoggingEnabled = value)) }
    private fun logs() = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG)
    private fun actualState() = VisualRoutinesViewModel.Factory(app).create(VisualRoutinesViewModel::class.java).state.awaitProgress()

    @Test fun rejectedSnapshotsPreserveAppDataAndEmitOnlyTheirFixedReason() {
        app.seedLegacyRoutine(USER_ID, SENSITIVE, listOf(RoutineStepContent(SENSITIVE)))
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val catalogBytes = catalog.readBytes()
        val image = File(app.filesDir, "user_images/$USER_ID.png")
        image.parentFile!!.mkdirs()
        val imageBytes = byteArrayOf(1, 2, 3, 4)
        image.writeBytes(imageBytes)
        val beforeSettings = settings.load()
        for (case in invalidSnapshots()) {
            ShadowLog.clear()
            seed(change = case.change)
            val before = preferences.all.toMap()
            assertNull(RestoreProbe(app).load(listOf(routine)))
            assertTrue(logs().isEmpty())
            assertNull(RestoreProbe(app, TechnicalErrorLogger({ true })).load(listOf(routine)))
            assertOnlyEntry(case.kind)
            assertEquals(case.name, before, preferences.all)
            assertEquals(beforeSettings, settings.load())
            assertArrayEquals(catalogBytes, catalog.readBytes())
            assertArrayEquals(imageBytes, image.readBytes())
        }
    }

    @Test fun oneStoreReadsTheCurrentChoiceAndNeverReplaysFailuresFromWhileItWasOff() {
        seed { putString("done_step_ids", SENSITIVE) }
        val before = preferences.all.toMap()
        val store = RestoreProbe(app, app.technicalErrorLogger)
        assertFalse(settings.load().technicalErrorLoggingEnabled)
        assertNull(store.load(listOf(routine)))
        assertTrue(logs().isEmpty())
        enable(true)
        assertTrue(logs().isEmpty())
        assertNull(store.load(listOf(routine)))
        assertOnlyEntry("invalid_value_type")
        enable(false)
        assertNull(store.load(listOf(routine)))
        assertEquals(1, logs().size)
        assertEquals(before, preferences.all)
    }

    @Test fun missingValidAndSuccessfullyMigratedProgressAndNormalWritesStayQuiet() {
        val store = RestoreProbe(app, TechnicalErrorLogger({ true }))
        assertNull(store.load(listOf(routine)))
        assertTrue(preferences.all.isEmpty())
        seed()
        val expected = ActiveSession(routine.id, routine.steps[2].id, mapOf(
            routine.steps[0].id to StepStatus.DONE,
            routine.steps[1].id to StepStatus.SKIPPED,
        ), "en")
        assertEquals(expected, store.load(listOf(routine)))
        assertTrue(preferences.all.isEmpty())
        assertEquals(expected, store.load(listOf(routine)))
        store.remove(routine)
        assertNull(store.load(listOf(routine)))
        seed {
            remove("current_step_id")
            putInt("current_step", 2)
            putStringSet("done_steps", setOf("0"))
            putStringSet("skipped_steps", setOf("1"))
        }
        assertEquals(expected, RestoreProbe(app, TechnicalErrorLogger({ true })).load(listOf(routine)))
        assertTrue(preferences.all.isEmpty())
        assertTrue(logs().isEmpty())
    }

    @Test fun unavailableRoutinesStepsOrContentLanguagesAreNotDiagnosedAsCorruptSnapshots() {
        enable(true)
        val changes = listOf<SharedPreferences.Editor.() -> Unit>(
            { putString("routine_id", SENSITIVE); putInt("current_step_id", 7) },
            { putString("current_step_id", SENSITIVE) },
            { putStringSet("done_step_ids", setOf(SENSITIVE)) },
            { putString("bundled_content_language", SENSITIVE) },
        )
        for (change in changes) {
            seed(change = change)
            val before = preferences.all.toMap()
            assertNull(actualState().activeSession)
            assertEquals(before, preferences.all)
        }
        seed { putInt("current_step_id", 7) }
        val before = preferences.all.toMap()
        assertNull(RestoreProbe(app, app.technicalErrorLogger).load(emptyList()))
        assertEquals(before, preferences.all)
        assertTrue(logs().isEmpty())
    }

    @Test fun brokenPreferenceReadersAndSinksPreserveResultsSnapshotsAndProgressIo() {
        val variants = listOf(
            TechnicalErrorLogger.Disabled,
            TechnicalErrorLogger({ true }, progressRestoreSink = ProgressRestoreFailureSink {
                throw IllegalStateException(SENSITIVE, IllegalArgumentException(SENSITIVE))
            }),
            TechnicalErrorLogger({ throw IllegalStateException(SENSITIVE) },
                progressRestoreSink = ProgressRestoreFailureSink { fail("Failed opt-in reads must not emit anything") }),
        )
        val cases = invalidSnapshots() + listOf(
            InvalidSnapshot("valid current", "") {},
            InvalidSnapshot("valid legacy", "") { remove("current_step_id"); putInt("current_step", 1) },
            InvalidSnapshot("missing", "") {},
        )
        for (case in cases) {
            val results = variants.map { logger ->
                if (case.name == "missing") assertTrue(preferences.edit().clear().commit()) else seed(change = case.change)
                val context = ObservedProgressContext(app, preferences)
                val result = RestoreProbe(context, logger).load(listOf(routine))
                assertEquals(case.name, if (case.name.startsWith("valid ")) 1 else 0, context.calls.count { it == "edit" })
                listOf(result, preferences.all.toMap(), context.calls.toList())
            }
            assertEquals(case.name, results[0], results[1])
            assertEquals(case.name, results[0], results[2])
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun concurrentAndRepeatedRejectedLoadsKeepTheirOwnReasons() {
        val entries = ConcurrentLinkedQueue<ProgressRestoreFailureKind>()
        val logger = TechnicalErrorLogger({ true }, progressRestoreSink = ProgressRestoreFailureSink { entries.add(it) })
        val badType = app.getSharedPreferences("test_bad_type", Context.MODE_PRIVATE)
        val mixed = app.getSharedPreferences("test_mixed", Context.MODE_PRIVATE)
        seed(badType) { putInt("current_step_id", 7) }
        seed(mixed) { remove("current_step_id"); putString("bundled_content_language", SENSITIVE) }
        val stores = listOf(badType, mixed).map { RestoreProbe(ObservedProgressContext(app, it), logger) }
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        try {
            val results = stores.map { store ->
                executor.submit<ActiveSession?> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    store.load(listOf(routine))
                }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            results.forEach { assertNull(it.get(5, TimeUnit.SECONDS)) }
            assertEquals(2, entries.size)
            assertEquals(setOf(ProgressRestoreFailureKind.InvalidValueType, ProgressRestoreFailureKind.InconsistentSnapshot), entries.toSet())
            assertNull(stores.first().load(listOf(routine)))
            assertEquals(3, entries.size)
        } finally {
            start.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun actualViewModelFactoryUsesTheSavedChoiceWithoutNewFilesOrClearingProgress() {
        seed { putInt("current_step_id", 7) }
        val before = preferences.all.toMap()
        fun files() = app.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(app.filesDir).path }.toSet()
        val beforeFiles = files()
        assertNull(actualState().activeSession)
        assertTrue(logs().isEmpty())
        enable(true)
        assertNull(actualState().activeSession)
        assertOnlyEntry("invalid_value_type")
        enable(false)
        assertNull(actualState().activeSession)
        assertEquals(1, logs().size)
        assertEquals(before, preferences.all)
        assertEquals(beforeFiles, files())
    }

    @Test fun failedCatalogLoadingDoesNotInventAProgressFailureForTheUnavailableRoutine() {
        seed { putString("routine_id", USER_ID); putInt("current_step_id", 7) }
        val before = preferences.all.toMap()
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        catalog.parentFile!!.mkdirs()
        catalog.writeText(SENSITIVE)
        enable(true)
        val state = actualState()
        assertNotNull(state.userRoutineLoadError)
        assertNull(state.activeSession)
        assertEquals(listOf("routine_load kind=invalid_document stage=unknown outcome=not_attempted"), logs().map { it.msg })
        assertEquals(before, preferences.all)
        assertEquals(SENSITIVE, catalog.readText())
    }

    private fun assertOnlyEntry(kind: String) {
        val entry = logs().single()
        assertEquals("progress_restore kind=$kind outcome=not_restored", entry.msg)
        assertEquals(Log.WARN, entry.type)
        assertNull(entry.throwable)
        assertFalse(entry.msg.contains(SENSITIVE))
        assertFalse(entry.msg.contains(USER_ID))
        assertFalse(entry.msg.contains(routine.id))
        routine.steps.forEach { assertFalse(entry.msg.contains(it.id)) }
    }

    private fun seed(target: SharedPreferences = preferences, change: SharedPreferences.Editor.() -> Unit = {}) {
        val editor = target.edit().clear()
            .putString("routine_id", routine.id)
            .putString("current_step_id", routine.steps[2].id)
            .putStringSet("done_step_ids", setOf(routine.steps[0].id))
            .putStringSet("skipped_step_ids", setOf(routine.steps[1].id))
            .apply(change)
        assertTrue(editor.commit())
        if (!target.contains("current_step_id")) {
            assertTrue(target.edit().remove("done_step_ids").remove("skipped_step_ids").commit())
        }
    }

    private fun invalidSnapshots() = listOf(
        InvalidSnapshot("routine type", "invalid_value_type") { putInt("routine_id", 7) },
        InvalidSnapshot("cursor type", "invalid_value_type") { putInt("current_step_id", 7) },
        InvalidSnapshot("done type", "invalid_value_type") { putString("done_step_ids", SENSITIVE) },
        InvalidSnapshot("skipped type", "invalid_value_type") { putString("skipped_step_ids", SENSITIVE) },
        InvalidSnapshot("language type", "invalid_value_type") { putInt("bundled_content_language", 7) },
        InvalidSnapshot("legacy cursor type", "invalid_value_type") { remove("current_step_id"); putString("current_step", SENSITIVE) },
        InvalidSnapshot("legacy done type", "invalid_value_type") { remove("current_step_id"); putString("done_steps", SENSITIVE) },
        InvalidSnapshot("legacy skipped type", "invalid_value_type") { remove("current_step_id"); putInt("skipped_steps", 7) },
        InvalidSnapshot("mixed snapshot", "inconsistent_snapshot") { remove("current_step_id"); putString("bundled_content_language", SENSITIVE) },
        InvalidSnapshot("negative legacy cursor", "legacy_cursor_unavailable") { remove("current_step_id"); putInt("current_step", -1) },
        InvalidSnapshot("out-of-range legacy cursor", "legacy_cursor_unavailable") { remove("current_step_id"); putInt("current_step", 1000) },
    )

    private data class InvalidSnapshot(val name: String, val kind: String, val change: SharedPreferences.Editor.() -> Unit)

    private companion object {
        const val USER_ID = "11111111-1111-4111-8111-111111111111"
        const val SENSITIVE = "Synthetic person@example.invalid /private/sensitive-path routine text"
    }
}

/** Observes calls to real progress preferences; opt-in reads use their separate settings store. */
private class ObservedProgressContext(base: Context, backing: SharedPreferences) : ContextWrapper(base) {
    val calls = mutableListOf<String>()
    private val observed = object : SharedPreferences by backing {
        override fun getAll(): MutableMap<String, *> {
            calls.add("getAll")
            return backing.all
        }
        override fun edit(): SharedPreferences.Editor {
            calls.add("edit")
            return backing.edit()
        }
    }
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
        if (name == "active_routine") observed else super.getSharedPreferences(name, mode)
}

/** Exercise the production import with a separate document for each observed preference set. */
private class RestoreProbe(context: Context, logger: TechnicalErrorLogger = TechnicalErrorLogger.Disabled) {
    private val source = LegacyProgressSource(context.getSharedPreferences("active_routine", Context.MODE_PRIVATE), logger)
    private val io = AtomicDocumentIo(RecordingAtomicDocumentBackend())

    fun load(routines: List<Routine>): ActiveSession? = runBlocking {
        val store = ProgressStore(io, source, EnglishBundledRoutineContentSource(routines))
        val result = store.load(RoutineCatalog(routines)) as? ProgressResult.Verified
        result?.runs?.values?.singleOrNull()?.session
    }

    fun remove(routine: Routine) = runBlocking {
        val store = ProgressStore(io, source, EnglishBundledRoutineContentSource(listOf(routine)))
        val catalog = RoutineCatalog(listOf(routine))
        val saved = (store.load(catalog) as ProgressResult.Verified).runs.getValue(routine.id)
        check(store.remove(catalog, saved) is ProgressResult.Verified)
    }
}
