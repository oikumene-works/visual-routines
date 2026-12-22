package io.github.ewoc2026.visualroutines

import java.util.UUID

/** Operations are conditional on the identity and revision the user actually saw. */
internal interface RunStorage {
    suspend fun load(catalog: RoutineCatalog): ProgressResult
    suspend fun start(catalog: RoutineCatalog, routineId: String, runId: UUID): ProgressResult
    suspend fun save(catalog: RoutineCatalog, expected: SavedRun, next: ActiveSession): ProgressResult
    suspend fun remove(catalog: RoutineCatalog, expected: SavedRun): ProgressResult
}

/** Existing, definite restore rejections; an unavailable routine is not evidence of corrupt progress. */
internal enum class ProgressRestoreFailureKind(val code: String) {
    InvalidValueType("invalid_value_type"),
    InconsistentSnapshot("inconsistent_snapshot"),
    LegacyCursorUnavailable("legacy_cursor_unavailable"),
}
