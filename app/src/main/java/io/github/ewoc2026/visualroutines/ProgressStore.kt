package io.github.ewoc2026.visualroutines

import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Only a verified result can advance the caller's last saved position. */
internal sealed interface ProgressResult {
    /** Unavailable IDs still own their slots and must stay protected from edits and deletion. */
    data class Verified(
        val runs: Map<String, SavedRun>,
        val unavailable: Set<String>,
        val cleanupPending: Boolean,
    ) : ProgressResult

    enum class Failure : ProgressResult {
        Unreadable, InvalidData, Unavailable, Conflict, NotCommitted, Uncertain,
    }
}

/**
 * One instance owns progress and the legacy slot in one process. It never
 * holds UI state. Each operation reads the latest file while holding the
 * same lock across import, confirmation and any preference cleanup.
 */
internal class ProgressStore(
    private val io: AtomicDocumentIo,
    private val legacy: LegacyProgressSource,
    private val examples: BundledRoutineContentSource,
) : RunStorage {
    private val mutex = Mutex()
    // Even the last removal leaves an empty document. Once seen, absence cannot be a fresh install.
    private var documentSeen = false

    /** Import resolvable old progress. A new installation remains file-free until the first start. */
    override suspend fun load(catalog: RoutineCatalog): ProgressResult = transact(catalog, null) { _, _ -> null }

    /** Allocate a new UUID for every start. Reuse it only to resolve that same unconfirmed request. */
    override suspend fun start(catalog: RoutineCatalog, routineId: String, runId: UUID): ProgressResult =
        transact(catalog, routineId) { runs, routines ->
            val current = runs[routineId]
            if (current != null) {
                val alreadyStarted = current.runId == runId && current.revision == 1L
                return@transact if (alreadyStarted) null else ProgressResult.Failure.Conflict
            }
            if (runs.values.any { it.runId == runId }) return@transact ProgressResult.Failure.Conflict
            val language = if (routineId in catalog.userRoutineIds) null else examples.current().languageTag
            val step = routines.resolve(routineId, language)?.steps?.firstOrNull()
                ?: return@transact ProgressResult.Failure.Unavailable
            runs[routineId] = SavedRun(runId, 1, ActiveSession(routineId, step.id, bundledContentLanguage = language))
            null
        }

    /** Save one complete step state against the last verified revision, preserving the original language. */
    override suspend fun save(catalog: RoutineCatalog, expected: SavedRun, next: ActiveSession): ProgressResult {
        val id = expected.session.routineId
        val snapshot = next.copy(statuses = next.statuses.toMap())
        return transact(catalog, id) { runs, routines ->
            if (id != snapshot.routineId || expected.session.bundledContentLanguage != snapshot.bundledContentLanguage ||
                expected.revision == Long.MAX_VALUE || !routines.accepts(snapshot)
            ) return@transact ProgressResult.Failure.InvalidData
            val updated = expected.copy(revision = expected.revision + 1, session = snapshot)
            when (runs[id]) {
                updated -> return@transact null // A previous attempt committed before losing its acknowledgement.
                expected -> if (snapshot != expected.session) runs[id] = updated
                else -> return@transact ProgressResult.Failure.Conflict
            }
            null
        }
    }

    /** Discard or finish only the expected run. An already absent slot satisfies a retry. */
    override suspend fun remove(catalog: RoutineCatalog, expected: SavedRun): ProgressResult {
        val id = expected.session.routineId
        return transact(catalog, id) { runs, _ ->
            val current = runs[id] ?: return@transact null
            if (current != expected) return@transact ProgressResult.Failure.Conflict
            runs.remove(id)
            null
        }
    }

    /**
     * A staged finish is final even after process death. Expiry has no catalog or UI owner.
     * Retire only slots with both matching identities, preserving repeats, unresolved unrelated
     * runs and legacy reservations. No migration or preference writes belong to this operation.
     */
    suspend fun retireFinished(entries: List<Completion>): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val saved = readDocument { return@withLock false } ?: return@withLock true
            val ended = entries.associate { it.id to it.routineId }
            val keep = saved.runs.filterValues { run ->
                ended[run.runId.toString()] != run.session.routineId
            }
            keep.size == saved.runs.size || write(saved.copy(runs = keep)) == null
        }
    }

    private suspend fun transact(
        catalog: RoutineCatalog,
        target: String?,
        edit: (MutableMap<String, SavedRun>, ProgressRoutines) -> ProgressResult.Failure?,
    ): ProgressResult = withContext(Dispatchers.IO) {
        mutex.withLock { applyChange(ProgressRoutines(catalog, examples), target, edit) }
    }

    /** Null denotes a fresh installation. A read failure must never be treated as an empty file. */
    private inline fun readDocument(fail: (ProgressResult.Failure) -> Nothing): ProgressDocument? {
        val bytes = try {
            io.read()
        } catch (_: AtomicDocumentIoException) {
            documentSeen = true
            fail(ProgressResult.Failure.Unreadable)
        }
        if (bytes == null && documentSeen) fail(ProgressResult.Failure.Unreadable)
        if (bytes == null) return null
        documentSeen = true
        return try {
            ProgressJson.decode(bytes)
        } catch (_: Exception) {
            fail(ProgressResult.Failure.InvalidData)
        }
    }

    private fun applyChange(
        routines: ProgressRoutines,
        target: String?,
        edit: (MutableMap<String, SavedRun>, ProgressRoutines) -> ProgressResult.Failure?,
    ): ProgressResult {
        val source = readDocument { return it }
        val saved = source ?: ProgressDocument()

        // Even an empty committed file wins. Only an explicit reservation permits a later import.
        val pending = saved.legacy?.pendingId
        val document = if (source != null && pending == null) {
            saved
        } else {
            try {
                importLegacy(saved, routines)
            } catch (error: Exception) {
                // Once the slot is reserved, a failed legacy read cannot endanger other runs.
                if (pending == null) {
                    if (error is IllegalArgumentException) return ProgressResult.Failure.InvalidData
                    return ProgressResult.Failure.Unreadable
                }
                saved
            }
        }
        if (document.runs != saved.runs) write(document)?.let { return it }

        val reference = document.legacy
        val cleanupPending = reference != null && reference.pendingId == null && !retire(reference)
        val unavailable = document.runs.values.filterNot { routines.accepts(it.session) }
            .mapTo(mutableSetOf()) { it.session.routineId }
        reference?.pendingId?.let(unavailable::add)
        if (target != null && target in unavailable) return ProgressResult.Failure.Unavailable

        val runs = document.runs.toMutableMap()
        edit(runs, routines)?.let { return it }
        if (runs != document.runs) {
            val retained = reference?.takeIf { it.pendingId != null || cleanupPending }
            write(ProgressDocument(runs, retained))?.let { return it }
        }
        return ProgressResult.Verified(runs - unavailable, unavailable, cleanupPending)
    }

    private fun importLegacy(document: ProgressDocument, routines: ProgressRoutines): ProgressDocument {
        val old = legacy.read(routines::available) ?: return document
        val reference = LegacyReference(old.digest(), old.routineId)
        if (document.legacy != null && reference != document.legacy) return document
        // A reservation alone needs no file until a different routine actually saves.
        val session = routines.resolveLegacy(old) ?: return document.copy(legacy = reference)
        return document.copy(
            runs = document.runs + (old.routineId to SavedRun(UUID.randomUUID(), 1, session)),
            legacy = reference.copy(pendingId = null),
        )
    }

    private fun retire(reference: LegacyReference): Boolean = try {
        legacy.retire(reference.digest)
    } catch (_: Exception) {
        // Cleanup can be retried on a later read. The import itself was verified.
        false
    }

    /** A lost acknowledgement counts as success only if the entire intended document is readable. */
    private fun write(document: ProgressDocument): ProgressResult.Failure? {
        val bytes = try {
            ProgressJson.encode(document).also { require(ProgressJson.decode(it) == document) }
        } catch (_: Exception) {
            return ProgressResult.Failure.InvalidData
        }
        try {
            io.replace(bytes)
        } catch (error: AtomicDocumentIoException) {
            if (error.commitOutcome != DocumentCommitOutcome.MAY_HAVE_COMMITTED) {
                return ProgressResult.Failure.NotCommitted
            }
            val observed = try {
                io.read()
            } catch (_: AtomicDocumentIoException) {
                null
            }
            if (!bytes.contentEquals(observed)) return ProgressResult.Failure.Uncertain
        }
        documentSeen = true
        return null
    }

    companion object {
        fun appPrivateFile(filesDir: File): File = File(filesDir, "progress.json")
    }
}

/** Resolve examples against the saved language, independent of the current UI and Home filters. */
private class ProgressRoutines(
    private val catalog: RoutineCatalog,
    private val examples: BundledRoutineContentSource,
) {
    private val byId = catalog.routines.associateBy { it.id }

    fun available(id: String): Routine? = byId[id]

    fun resolve(id: String, language: String?): Routine? {
        val routine = byId[id] ?: return null
        return if (id in catalog.userRoutineIds) {
            routine.takeIf { language == null && catalog.userRoutineLoadError == null }
        } else {
            examples.inLanguage(language ?: return null)?.singleOrNull { it.id == id }
        }
    }

    fun resolveLegacy(old: LegacyProgress): ActiveSession? {
        val language = old.language
            ?: LEGACY_BUNDLED_CONTENT_LANGUAGE.takeUnless { old.routineId in catalog.userRoutineIds }
        return old.resolve(resolve(old.routineId, language) ?: return null, language)
    }

    fun accepts(session: ActiveSession): Boolean {
        val routine = resolve(session.routineId, session.bundledContentLanguage) ?: return false
        val ids = routine.steps.mapTo(mutableSetOf()) { it.id }
        if (session.awaitingRecordingChoice && (session.currentStepId != routine.steps.lastOrNull()?.id ||
            session.currentStepId !in session.statuses || ids.all { session.statuses[it] == StepStatus.DONE })
        ) return false
        return session.currentStepId in ids && ids.containsAll(session.statuses.keys)
    }
}
