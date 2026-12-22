package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.core.util.AtomicFile
import java.util.UUID
import kotlinx.coroutines.runBlocking

/** Screen-only fixtures never read or write the installed app's progress. */
internal fun accessibilityState(repository: RoutineRepository) =
    VisualRoutinesState(EmptyRuns, repository) { action -> runBlocking { action() } }

private object EmptyRuns : RunStorage {
    override suspend fun load(catalog: RoutineCatalog) = ProgressResult.Verified(emptyMap(), emptySet(), false)
    override suspend fun start(catalog: RoutineCatalog, routineId: String, runId: UUID) = error("Unexpected start")
    override suspend fun save(catalog: RoutineCatalog, expected: SavedRun, next: ActiveSession) = error("Unexpected save")
    override suspend fun remove(catalog: RoutineCatalog, expected: SavedRun) = error("Unexpected removal")
}

/** Called only by disposable-package fixtures before launching the activity. */
internal fun Context.clearTrialProgress() {
    check(packageName.startsWith("io.github.ewoc2026.visualroutines."))
    check(getSharedPreferences("active_routine", Context.MODE_PRIVATE).edit().clear().commit())
    val file = ProgressStore.appPrivateFile(filesDir)
    AtomicFile(file).delete()
    check(!file.exists())
}
