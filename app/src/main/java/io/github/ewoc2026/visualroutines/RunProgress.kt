package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/** A write without an acknowledgement can leave either revision on disk. */
internal data class OpenRun(
    val id: UUID,
    val session: ActiveSession,
    val saved: SavedRun? = null,
    val pending: SavedRun? = null,
    val saveFailed: Boolean = false,
    val discard: DiscardIssue? = null,
    val needsFinishCheck: Boolean = false,
) {
    constructor(run: SavedRun, needsFinishCheck: Boolean = false) :
        this(run.runId, run.session, run, needsFinishCheck = needsFinishCheck)

    val routineId get() = session.routineId
    val withoutSaving get() = saved == null
}

internal data class DiscardIssue(val uncertain: Boolean, val attempt: Int)
internal enum class StartResult { Started, Existing, Failed, Uncertain, Protected }

/**
 * Holds the in-memory cursors independently of the last verified file. Only a
 * user action on a particular run may write that run's in-memory progress.
 * All UI updates happen on the caller's dispatcher, outside the store lock.
 */
internal class RunProgress(
    private val store: RunStorage,
    private val history: HistoryStore?,
    private val readCatalog: () -> RoutineCatalog,
) {
    private val open = mutableStateMapOf<String, OpenRun>()
    val runs: Map<String, OpenRun> get() = open

    // A finish is final for this visit even if its old resume point is still on disk.
    private val finished = mutableStateMapOf<String, OpenRun>()
    // A successful retry can reveal an older saved run while a temporary one is in use.
    // Keep only the temporary card visible until the user finishes or discards it.
    private val deferred = mutableMapOf<String, OpenRun>()
    private var unavailableIds by mutableStateOf(emptySet<String>())
    var unreadable by mutableStateOf(false)
        private set
    var readAttempts by mutableIntStateOf(0)
        private set
    var historyUnavailable by mutableStateOf(false)
        private set
    var historySnapshot by mutableStateOf<HistorySnapshot?>(null)
        private set

    fun records(id: String) = historySnapshot?.recording?.policy(id)?.enabled == true
    fun mayRecord(id: String) = history != null && (historySnapshot == null || records(id))

    suspend fun refreshHistory(retirePrepared: Boolean = false): HistorySnapshot? {
        val snapshot = history?.load(retirePrepared, readCatalog)
        historySnapshot = snapshot
        historyUnavailable = history != null && snapshot?.history == null
        return snapshot
    }

    val readProblem get() = unreadable || unavailableIds.isNotEmpty()
    fun isProtected(id: String) = unreadable || id in unavailableIds || id in open || id in finished
    fun unavailable(id: String) = open[id]?.needsFinishCheck == true ||
        id in unavailableIds && open[id]?.withoutSaving != true
    fun finishUnconfirmed(id: String) = id in finished

    /** Refresh after startup or catalog recovery. Never serialize or demote an unsaved run. */
    suspend fun reload(catalog: RoutineCatalog, startup: Boolean = false) {
        readAttempts++
        var snapshot = refreshHistory(retirePrepared = true)
        val loaded = store.load(catalog)
        if (loaded !is ProgressResult.Verified) {
            unreadable = true
            return
        }
        // The settings document holds finish receipts even if the calendar cannot be read.
        // Retry only once, before exposing a saved position from an earlier visit.
        if (startup && history != null && snapshot == null && loaded.runs.isNotEmpty()) {
            snapshot = refreshHistory(retirePrepared = true)
        }
        val unknown = history != null && snapshot == null
        val result = if (snapshot != null && snapshot.recording.staged.isNotEmpty()) {
            recoverFinishes(catalog, loaded, snapshot)
        } else loaded
        unreadable = false
        unavailableIds = result.unavailable
        for ((id, run) in finished.toMap()) {
            val current = result.runs[id]
            if (id !in unavailableIds && (current == null || current != run.saved && current != run.pending)) {
                finished.remove(id)
            }
        }
        deferred.clear()
        for ((id, run) in open.toMap()) {
            if (run.withoutSaving) {
                if (id !in finished) result.runs[id]?.let { deferred[id] = OpenRun(it, unknown) }
                continue
            }
            if (id in unavailableIds) continue
            val stored = result.runs[id]
            when {
                stored == null -> open.remove(id)
                stored == run.pending -> open[id] = run.copy(
                    saved = stored, pending = null, saveFailed = stored.session != run.session,
                    discard = run.discard?.copy(uncertain = false),
                )
                run.needsFinishCheck || stored != run.saved -> open[id] = OpenRun(stored,
                    needsFinishCheck = unknown && (run.needsFinishCheck || run.id != stored.runId))
                run.pending != null || run.discard != null -> open[id] = run.copy(
                    pending = null, discard = run.discard?.copy(uncertain = false),
                )
            }
        }
        for ((id, run) in result.runs) {
            if (id !in open && id !in finished) open[id] = OpenRun(run, unknown)
        }
    }

    /**
     * Reconcile before exposing cards, including when a temporary run masks a newly readable
     * saved slot. A durable request ends that run even if recording still needs a manual retry.
     */
    private suspend fun recoverFinishes(
        catalog: RoutineCatalog,
        loaded: ProgressResult.Verified,
        snapshot: HistorySnapshot,
    ): ProgressResult.Verified {
        var verified = loaded
        val retired = mutableListOf<Completion>()
        for (entry in snapshot.recording.staged) {
            val id = entry.routineId
            if (id in verified.unavailable) continue
            val saved = verified.runs[id]
            if (saved != null && saved.runId.toString() == entry.id) {
                verified = removeAndCheck(catalog, saved) ?: verified
                if (id in verified.unavailable) continue
                val remaining = verified.runs[id]
                if (remaining?.runId == saved.runId) {
                    finished[id] = OpenRun(remaining)
                    if (open[id]?.id == saved.runId) open.remove(id)
                    continue
                }
            }
            retired.add(entry)
        }
        history?.acknowledge(retired)
        return verified
    }

    suspend fun start(
        catalog: RoutineCatalog,
        id: String,
        token: UUID,
        retry: StartResult? = null,
    ): StartResult {
        if (retry != null || unreadable) {
            reload(catalog)
            if (unreadable) return if (retry == StartResult.Uncertain) StartResult.Uncertain else StartResult.Protected
            if (confirmStart(id, token)) return StartResult.Started
        }
        if (id in open) return StartResult.Existing
        if (id in unavailableIds) return StartResult.Protected
        // Never replace a different run to make room for a repeat.
        finished[id]?.let { previous ->
            if (!remove(catalog, previous, finishing = true)) return StartResult.Failed
            if (id in open) return StartResult.Existing
        }
        val result = store.start(catalog, id, token)
        if (result is ProgressResult.Verified) {
            val saved = result.runs.getValue(id)
            open[id] = OpenRun(saved)
            return StartResult.Started
        }
        if (result == ProgressResult.Failure.NotCommitted) return StartResult.Failed

        // Look up the exact attempted start before offering a volatile alternative.
        reload(catalog)
        val current = open[id]
        return when {
            confirmStart(id, token) -> StartResult.Started
            current != null -> StartResult.Existing
            unreadable && result == ProgressResult.Failure.Uncertain -> StartResult.Uncertain
            unreadable -> StartResult.Protected
            id in unavailableIds -> StartResult.Protected
            else -> StartResult.Failed
        }
    }

    /** A just-created ID cannot belong to a completion from a previous visit. */
    private fun confirmStart(id: String, token: UUID): Boolean {
        val run = open[id]?.takeIf { it.id == token } ?: return false
        if (run.needsFinishCheck) open[id] = run.copy(needsFinishCheck = false)
        return true
    }

    fun startWithoutSaving(token: UUID, session: ActiveSession) {
        check(session.routineId !in open)
        open[session.routineId] = OpenRun(token, session)
    }

    /** Resume or retry must invalidate any previously offered destructive action. */
    fun resume(run: OpenRun) {
        open[run.routineId] = run.copy(discard = null)
    }

    suspend fun save(catalog: RoutineCatalog, run: OpenRun, next: ActiveSession) {
        if (open[run.routineId] != run) return
        if (run.withoutSaving) {
            open[run.routineId] = run.copy(session = next)
            return
        }
        val expected = anchor(catalog, run)
        if (expected == null) {
            open[run.routineId] = run.copy(session = next, saveFailed = true)
            return
        }
        val outcome = store.save(catalog, expected, next)
        if (outcome is ProgressResult.Verified) {
            open[run.routineId] = OpenRun(outcome.runs.getValue(run.routineId))
            return
        }
        val pending = if (outcome == ProgressResult.Failure.Uncertain) {
            expected.copy(revision = expected.revision + 1, session = next)
        } else null
        val updated = run.copy(session = next, saved = expected, pending = pending, saveFailed = true)
        val confirmed = if (pending == null) null else anchor(catalog, updated)
        open[run.routineId] = when (confirmed) {
            null -> updated
            pending -> OpenRun(confirmed)
            else -> updated.copy(pending = null)
        }
    }

    /** Accept only an exact earlier acknowledgement or the exact attempted update. */
    private suspend fun anchor(catalog: RoutineCatalog, run: OpenRun): SavedRun? {
        if (run.pending == null) return run.saved
        val observed = store.load(catalog) as? ProgressResult.Verified ?: return null
        return observed.runs[run.routineId]?.takeIf { it == run.pending || it == run.saved }
    }

    private fun endUnsaved(id: String) {
        val older = deferred.remove(id)
        if (older == null) open.remove(id) else open[id] = older
    }

    suspend fun finish(catalog: RoutineCatalog, run: OpenRun) {
        if (run.withoutSaving) endUnsaved(run.routineId)
        else if (!remove(catalog, run, finishing = true)) open.remove(run.routineId)
    }

    /** A receipt may be the only durable indication that an old resume point has already ended. */
    suspend fun releaseReceipts(catalog: RoutineCatalog, removing: Collection<Completion>): Boolean {
        for (entry in removing) {
            if (!progressKnown(entry)) return false
            val run = finished[entry.routineId] ?: continue
            if (entry.id == run.id.toString() && !remove(catalog, run, finishing = true)) return false
        }
        return true
    }

    private fun progressKnown(entry: Completion) = !unreadable && entry.routineId !in unavailableIds &&
        open[entry.routineId]?.id?.toString() != entry.id && deferred[entry.routineId]?.id?.toString() != entry.id

    /** Retry cannot stage a fresh request. A startup recovery may still need a recorded receipt. */
    suspend fun retryPending(batch: PendingBatch) {
        val store = history ?: return
        val recorded = mutableListOf<Completion>()
        for (entry in batch.entries) {
            if (store.retry(entry) == RecordingResult.Recorded && progressKnown(entry) &&
                !finishUnconfirmed(entry.routineId)) {
                recorded.add(entry)
            }
        }
        store.acknowledge(recorded)
    }

    suspend fun discard(catalog: RoutineCatalog, run: OpenRun) {
        if (run.needsFinishCheck || open[run.routineId] != run) return
        if (run.withoutSaving) endUnsaved(run.routineId) else remove(catalog, run, finishing = false)
    }

    /** The store rereads the slot under lock before every removal, including a retry. */
    private suspend fun remove(catalog: RoutineCatalog, run: OpenRun, finishing: Boolean): Boolean {
        val id = run.routineId
        val expected = anchor(catalog, run)
        val verified = removeAndCheck(catalog, expected)
        val known = verified != null && id !in verified.unavailable
        val current = verified?.runs?.get(id)
        if (known && (current == null || current != run.saved && current != run.pending)) {
            // An absent slot already satisfies a retry. A newer revision cancels the old request.
            finished.remove(id)
            if (current == null) open.remove(id) else open[id] = OpenRun(current)
            return true
        }
        if (finishing) {
            finished[id] = run
        } else {
            open[id] = run.copy(discard = DiscardIssue(!known, (run.discard?.attempt ?: 0) + 1))
        }
        return false
    }

    private suspend fun removeAndCheck(catalog: RoutineCatalog, expected: SavedRun?): ProgressResult.Verified? =
        expected?.let { store.remove(catalog, it) } as? ProgressResult.Verified
            ?: store.load(catalog) as? ProgressResult.Verified
}
