package io.github.ewoc2026.visualroutines

import android.content.Context
import android.os.Looper
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** Drive real file operations to completion before the next synchronous fixture action. */
internal fun testState(
    context: Context,
    routineRepository: RoutineRepository,
    settingsStore: SettingsStore = InMemorySettingsStore(),
): VisualRoutinesState = testState(
    ProgressStore(
        AtomicDocumentIo(ProgressStore.appPrivateFile(context.filesDir)),
        LegacyProgressSource(context.getSharedPreferences("active_routine", Context.MODE_PRIVATE)),
        routineRepository.bundledContent,
    ), routineRepository, settingsStore, HistoryStore(context.filesDir),
)

internal fun testState(
    sessionStore: RunStorage,
    routineRepository: RoutineRepository,
    settingsStore: SettingsStore = InMemorySettingsStore(),
    historyStore: HistoryStore? = null,
) = VisualRoutinesState(sessionStore, routineRepository, settingsStore, historyStore) { action -> runBlocking { action() } }

/** Single-run assertions in earlier screen tests must fail if a second cursor appears. */
internal val VisualRoutinesState.activeSession: ActiveSession?
    get() = (currentRun ?: unfinishedRuns.singleOrNull())?.session

internal fun VisualRoutinesState.continueRoutine() = continueRoutine(unfinishedRuns.single())

/** Exercise the production ViewModel scope, returning to the main looper after real IO. */
internal fun VisualRoutinesState.awaitProgress(): VisualRoutinesState {
    val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
    while (progressBusy) {
        check(System.nanoTime() < end) { "Timed out waiting for a progress result" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.yield()
    }
    return this
}

internal fun Context.savedRuns(): Map<String, SavedRun> {
    val file = ProgressStore.appPrivateFile(filesDir)
    return if (file.exists()) ProgressJson.decode(file.readBytes()).runs else emptyMap()
}

internal fun Context.seedLegacy(session: ActiveSession) {
    val prefs = getSharedPreferences("active_routine", Context.MODE_PRIVATE)
    check(prefs.edit().clear().putString("routine_id", session.routineId)
        .putString("current_step_id", session.currentStepId)
        .putStringSet("done_step_ids", session.statuses.filterValues { it == StepStatus.DONE }.keys)
        .putStringSet("skipped_step_ids", session.statuses.filterValues { it == StepStatus.SKIPPED }.keys)
        .putString("bundled_content_language", session.bundledContentLanguage).commit())
}

/** Small non-Android fixture for editor and navigation tests. Persistence tests use ProgressStore. */
internal class FakeSessionStore(saved: ActiveSession? = null) : RunStorage {
    private val records = mutableMapOf<String, SavedRun>()
    val saved get() = records.values.singleOrNull()?.session
    var wasCleared = false
        private set

    init {
        saved?.let { records[it.routineId] = SavedRun(UUID.randomUUID(), 1, it) }
    }

    override suspend fun load(catalog: RoutineCatalog): ProgressResult.Verified {
        val missing = records.keys - catalog.routines.map { it.id }.toSet()
        return ProgressResult.Verified(records.toMap() - missing, missing, false)
    }

    override suspend fun start(catalog: RoutineCatalog, routineId: String, runId: UUID): ProgressResult {
        if (routineId in records) return ProgressResult.Failure.Conflict
        val routine = catalog.routines.single { it.id == routineId }
        records[routineId] = SavedRun(runId, 1, ActiveSession(routineId, routine.steps.first().id,
            bundledContentLanguage = "en".takeUnless { routineId in catalog.userRoutineIds }))
        return load(catalog)
    }

    override suspend fun save(catalog: RoutineCatalog, expected: SavedRun, next: ActiveSession): ProgressResult {
        if (records[next.routineId] != expected) return ProgressResult.Failure.Conflict
        records[next.routineId] = expected.copy(session = next, revision = expected.revision + 1)
        return load(catalog)
    }

    override suspend fun remove(catalog: RoutineCatalog, expected: SavedRun): ProgressResult {
        if (records[expected.session.routineId] != expected) return ProgressResult.Failure.Conflict
        records.remove(expected.session.routineId)
        wasCleared = true
        return load(catalog)
    }
}

internal fun withVirtualNodeIdentity(check: () -> Unit) {
    // Robolectric's default node equality compares only the host View. Use Android's
    // comparison so the two virtual buttons in the same Compose view are distinct.
    val key = "robolectric.useRealAni"
    val prior = System.setProperty(key, "true")
    try {
        check()
    } finally {
        if (prior == null) System.clearProperty(key) else System.setProperty(key, prior)
    }
}
