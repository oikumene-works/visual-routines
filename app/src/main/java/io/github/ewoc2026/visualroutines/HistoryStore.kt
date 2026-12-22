package io.github.ewoc2026.visualroutines

import java.io.File
import java.nio.charset.CharacterCodingException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The small file survives a failed write or read of the growing collection of recorded dates. */
@Serializable
internal data class RecordingFile(
    val formatVersion: Int,
    val policies: List<RecordingPolicy>,
    val staged: List<Completion>,
    val prepared: PreparedHistoryChange? = null,
    val removingRoutine: String? = null,
) {
    init {
        require(formatVersion == 1)
        val routines = policies.map { it.routineId }.toSet()
        require(routines.size == policies.size)
        require(staged.distinctBy { it.id }.size == staged.size)
        require(staged.all { it.routineId in routines })
        require(prepared == null || prepared.policy.routineId in routines)
        require(removingRoutine == null || prepared == null && removingRoutine in routines)
    }

    fun policy(id: String) = policies.singleOrNull { it.routineId == id }

    fun withPolicy(next: RecordingPolicy) = copy(
        policies = if (policy(next.routineId) == null) policies + next
        else policies.map { if (it.routineId == next.routineId) next else it },
    )
}

@Serializable
internal data class HistoryFile(
    val formatVersion: Int,
    val recorded: List<Completion>,
    val commit: String? = null,
) {
    init {
        require(formatVersion == 1)
        require(recorded.distinctBy { it.id }.size == recorded.size)
        require(commit == null || UUID.fromString(commit).toString() == commit)
    }
}

internal enum class RecordingResult { Recorded, Pending, NotSaved, Uncertain, Expired }

/** Unknown history must never turn into zero counts or a promise to record an already recorded run. */
internal class HistorySnapshot(
    val recording: RecordingFile,
    val history: HistoryFile?,
) {
    fun routine(id: String) = history?.let { RoutineHistory(recording.policy(id), it.recorded) }

    fun records(id: String) = history?.let {
        RoutineRecords(id, recording.policy(id), it.recorded.filter { entry -> entry.routineId == id },
            recording.staged.filter { entry -> entry.routineId == id })
    }

    fun pending(today: HistoryDay): List<Completion>? {
        val known = history?.recorded?.mapTo(mutableSetOf()) { it.id } ?: return null
        return recording.staged.filter {
            it.id !in known && recording.policy(it.routineId)?.retains(it.date, today) == true
        }
    }
}

/**
 * One process owner serializes both private documents. Stage the choice and local date before
 * recording. Keep that receipt until progress removal is verified, including across restart.
 * A retry only promotes that same receipt. Merely loading a snapshot never records anything.
 */
internal class HistoryStore(
    private val settings: AtomicDocumentIo,
    private val history: AtomicDocumentIo,
    val clock: HistoryClock = HistoryClock.Device,
) {
    constructor(filesDir: File, clock: HistoryClock = HistoryClock.Device) : this(
        AtomicDocumentIo(File(filesDir, "recording.json")),
        AtomicDocumentIo(File(filesDir, "history.json")),
        clock,
    )

    private val mutex = Mutex()
    private var settingsSeen = false
    private val expiryChanges = MutableStateFlow(0L)
    val expiryVersion = expiryChanges.asStateFlow()
    private val timedRetention = MutableStateFlow<Boolean?>(null)
    val needsDailyExpiry = timedRetention.asStateFlow()

    private suspend fun <T> locked(action: suspend () -> T) = withContext(Dispatchers.IO) {
        mutex.withLock { action() }
    }

    suspend fun load(
        retirePrepared: Boolean = false,
        readCatalog: (() -> RoutineCatalog)? = null,
    ): HistorySnapshot? = locked {
        val saved = readSettings(retirePrepared, allowRemoval = true) ?: return@locked null
        // Even while recovery is blocked, keep all finish receipts available to progress.
        val recording = recoverRemoval(saved, if (retirePrepared) readCatalog else null)
            ?: return@locked HistorySnapshot(saved, null)
        val known = readHistory(recording)
        // A paused policy still expires. Never cancel existing work on an unreadable history.
        if (known != null && settingsSeen) {
            timedRetention.value = recording.policies.any { it.keepDays != null }
        }
        HistorySnapshot(recording, known)
    }

    /**
     * The catalog replacement commits removal. Keep the original policy and both collections
     * intact until then. A crash on either side is resolved from a fresh, verified catalog.
     * Null asks the caller to refresh the preview without accepting new targets.
     */
    suspend fun deleteRoutine(
        target: Routine,
        preview: RoutineDeletionHistory?,
        repository: RoutineRepository,
        authorized: () -> Boolean,
    ): RoutineCatalog? = locked {
        val current = readSettings() ?: return@locked null
        val known = readHistory(current) ?: return@locked null
        val snapshot = HistorySnapshot(current, known)
        if (snapshot.forDeletion(target.id, clock.today()) != preview) return@locked null
        val catalog = repository.loadCatalog()
        if (!catalog.verifiesPersonal(target)) throw RoutineStoreException("Could not verify the selected routine.")
        if (!authorized()) return@locked null
        if (preview == null) return@locked repository.deleteRoutine(target.id)

        val intent = current.copy(removingRoutine = target.id)
        if (!saveSettings(intent)) throw RoutineStoreException("Could not prepare routine removal.")
        if (!authorized()) {
            saveSettings(current)
            return@locked null
        }
        val after = try {
            repository.deleteRoutine(target.id)
        } catch (error: RoutineStoreException) {
            if (!error.mayHaveCommitted) saveSettings(current)
            throw error
        }
        settleRemoval(intent, after)
        after
    }

    private fun recoverRemoval(saved: RecordingFile, readCatalog: (() -> RoutineCatalog)?): RecordingFile? {
        if (saved.removingRoutine == null) return saved
        return readCatalog?.let { settleRemoval(saved, it()) }
    }

    /** Never infer deletion from a missing file, a failed read or the filtered Home list. */
    private fun settleRemoval(saved: RecordingFile, catalog: RoutineCatalog): RecordingFile? {
        val id = requireNotNull(saved.removingRoutine)
        if (catalog.userRoutineDocumentMissing || catalog.userRoutineLoadError != null) return null
        val next = if (id in catalog.userRoutineIds) {
            saved.copy(removingRoutine = null)
        } else {
            if (catalog.routines.any { it.id == id }) return null
            val known = readHistory(saved) ?: return null
            val kept = known.recorded.filterNot { it.routineId == id }
            if (kept.size != known.recorded.size && !history.writeVerified(known.copy(recorded = kept))) return null
            saved.copy(
                policies = saved.policies.filterNot { it.routineId == id },
                staged = saved.staged.filterNot { it.routineId == id },
                removingRoutine = null,
            )
        }
        return next.takeIf { saveSettings(it) }
    }

    /** Read at finish even when the run started before a setting change. */
    suspend fun settings(): RecordingFile? = locked { readSettings() }

    /** A confirmation covers only the exact entries and cutoff the user reviewed. */
    suspend fun change(request: HistoryChange): HistoryOutcome = locked {
        val current = readSettings() ?: return@locked HistoryOutcome.Unverified
        val known = readHistory(current) ?: return@locked HistoryOutcome.Unverified
        val id = request.before.id
        val actual = HistorySnapshot(current, known).records(id) ?: return@locked HistoryOutcome.Unverified
        if (actual == request.after) return@locked HistoryOutcome.Applied
        if (actual != request.before || actual.plan(request.action, clock.today()) != request) {
            return@locked HistoryOutcome.Stale
        }
        val policy = requireNotNull(request.after.policy)
        val keptRequests = request.after.staged.toSet()
        val updated = current.withPolicy(policy).copy(staged = current.staged.filter {
            it.routineId != id || it in keptRequests
        })
        if (current.policies.isEmpty() && !history.writeVerified(known)) return@locked verify(request)
        if (actual.recorded == request.after.recorded) {
            return@locked if (saveSettings(updated)) HistoryOutcome.Applied else verify(request)
        }
        val keep = request.after.recorded.toSet()
        val retained = known.recorded.filter { it.routineId != id || it in keep }
        if (current == updated) {
            return@locked if (history.writeVerified(known.copy(recorded = retained))) HistoryOutcome.Applied
                else verify(request)
        }
        val update = PreparedHistoryChange(known.commit, UUID.randomUUID().toString(), policy,
            request.after.staged.map { it.id })
        if (!saveSettings(current.copy(prepared = update))) return@locked verify(request)
        // The atomic switch in the recorded collection also commits the policy and pending set.
        // A crash before or after this point can be resolved without replaying a deletion.
        val committed = history.writeVerified(HistoryFile(1, retained, update.replacement))
        val outcome = if (committed) HistoryOutcome.Applied else verify(request)
        when (outcome) {
            HistoryOutcome.Applied -> saveSettings(updated)
            HistoryOutcome.Unchanged -> saveSettings(current)
            else -> Unit
        }
        outcome
    }

    /** Verification is read-only, even if a prepared change is still on disk. */
    suspend fun checkChange(request: HistoryChange) = locked { verify(request) }

    private fun verify(request: HistoryChange): HistoryOutcome {
        val current = readSettings() ?: return HistoryOutcome.Unverified
        val actual = HistorySnapshot(current, readHistory(current)).records(request.before.id)
        return when (actual) {
            request.after -> HistoryOutcome.Applied
            request.before -> HistoryOutcome.Unchanged
            null -> HistoryOutcome.Unverified
            else -> HistoryOutcome.Stale
        }
    }

    /** Start only from a new finish or its still-open, unpreserved failure screen. */
    suspend fun record(entry: Completion): RecordingResult = locked {
        val current = readSettings() ?: return@locked RecordingResult.Uncertain
        // Check the durable identity before staging. A late conflicting request must not poison
        // a readable collection even after the receipt for the original finish is gone.
        val known = readHistory(current)
        if (known != null && known.recorded.any { it.id == entry.id }) {
            return@locked result(current, known, entry)
        }
        if (current.staged.any { it.id == entry.id }) return@locked promote(current, known, entry)
        val policy = current.policy(entry.routineId)
        if (policy?.enabled != true) return@locked RecordingResult.NotSaved
        if (!policy.retains(entry.date, clock.today())) return@locked RecordingResult.Expired
        val next = current.copy(staged = current.staged + entry)
        if (!saveSettings(next)) return@locked checkResult(entry)
        promote(next, known, entry)
    }

    /** No new receipt on retry. Expiry or deletion while the request was waiting must win. */
    suspend fun retry(entry: Completion): RecordingResult = locked {
        val current = readSettings() ?: return@locked RecordingResult.Uncertain
        promote(current, readHistory(current), entry)
    }

    /** A pending-only deletion is one verified replacement of the receipt file, for either scope. */
    suspend fun deletePending(batch: PendingBatch): HistoryOutcome = locked {
        val current = readSettings() ?: return@locked HistoryOutcome.Unverified
        val snapshot = HistorySnapshot(current, readHistory(current))
        val pending = snapshot.pending(clock.today()) ?: return@locked HistoryOutcome.Unverified
        if (!batch.matches(pending)) return@locked HistoryOutcome.Stale
        val targets = batch.entries.toSet()
        val next = current.copy(staged = current.staged.filterNot { it in targets })
        if (saveSettings(next)) return@locked HistoryOutcome.Applied
        val observed = readSettings() ?: return@locked HistoryOutcome.Unverified
        batch.deletionOutcome(HistorySnapshot(observed, readHistory(observed)), clock.today())
    }

    suspend fun check(entry: Completion): RecordingResult = locked { checkResult(entry) }

    private fun promote(current: RecordingFile, known: HistoryFile?, entry: Completion): RecordingResult {
        if (known == null) return RecordingResult.Uncertain
        val status = result(current, known, entry)
        if (status != RecordingResult.Pending) return status
        return if (history.writeVerified(known.copy(recorded = known.recorded + entry))) {
            RecordingResult.Recorded
        } else checkResult(entry)
    }

    private fun checkResult(entry: Completion): RecordingResult {
        val current = readSettings() ?: return RecordingResult.Uncertain
        val known = readHistory(current) ?: return RecordingResult.Uncertain
        return result(current, known, entry)
    }

    private fun result(current: RecordingFile, known: HistoryFile, entry: Completion): RecordingResult {
        val saved = known.recorded.singleOrNull { it.id == entry.id }
        val staged = current.staged.singleOrNull { it.id == entry.id }
        return when {
            saved != null && saved != entry || staged != null && staged != entry -> RecordingResult.Uncertain
            current.policy(entry.routineId)?.retains(entry.date, clock.today()) == false -> RecordingResult.Expired
            saved != null -> RecordingResult.Recorded
            staged != null -> RecordingResult.Pending
            else -> RecordingResult.NotSaved
        }
    }

    /** Only forget verified, recorded receipts whose exact progress slots have already been retired. */
    suspend fun acknowledge(entries: Collection<Completion>) = locked {
        if (entries.isEmpty()) return@locked
        val current = readSettings() ?: return@locked
        val recorded = readHistory(current)?.recorded?.toSet() ?: return@locked
        val retired = entries.toSet()
        val remaining = current.staged.filterNot { it in retired && it in recorded }
        if (remaining != current.staged) saveSettings(current.copy(staged = remaining))
    }

    suspend fun expire(retireFinished: suspend (List<Completion>) -> Boolean) = expire(null, retireFinished)

    /**
     * Use one local date and one serialized snapshot. Only expiry takes both store locks,
     * always history before progress. A retry rereads the files, never a saved list of targets.
     */
    suspend fun expire(
        readCatalog: (() -> RoutineCatalog)?,
        retireFinished: suspend (List<Completion>) -> Boolean,
    ): Boolean = locked {
        val saved = readSettings(retirePrepared = true, allowRemoval = true) ?: return@locked false
        // A scheduled run may be the first process after an interrupted deletion.
        val current = recoverRemoval(saved, readCatalog) ?: return@locked false
        if (saved.removingRoutine != null) expiryChanges.value++
        val known = readHistory(current) ?: return@locked false
        val today = clock.today()
        val policies = current.policies.associateBy { it.routineId }
        fun retained(entry: Completion) = policies.getValue(entry.routineId).retains(entry.date, today)
        val (staged, expired) = current.staged.partition(::retained)
        val released = expired.isEmpty() || retireFinished(expired)
        // A progress failure protects receipts and their matches. Other recorded dates can expire.
        val protectedEntries = if (released) emptySet() else expired.toSet()
        val kept = known.recorded.filter { retained(it) || it in protectedEntries }
        val removeReceipts = released && expired.isNotEmpty()
        if (!removeReceipts && kept.size == known.recorded.size) return@locked released
        try {
            // Receipts first. Interruption must never turn a recorded match back into a
            // pending request, even if the device date is later moved backwards.
            if (removeReceipts && !saveSettings(current.copy(staged = staged))) return@locked false
            if (kept.size != known.recorded.size && !history.writeVerified(known.copy(recorded = kept))) return@locked false
            released
        } finally {
            // A lost acknowledgement can also mean the file changed. Refresh any live reader.
            expiryChanges.value++
        }
    }

    private fun saveSettings(next: RecordingFile): Boolean {
        if (!settings.writeVerified(next)) return false
        settingsSeen = true
        return true
    }

    private fun readSettings(retirePrepared: Boolean = false, allowRemoval: Boolean = false): RecordingFile? = readSafely {
        val bytes = settings.read()
        if (bytes != null) {
            settingsSeen = true
            val saved = decode<RecordingFile>(bytes)
            if (!allowRemoval && saved.removingRoutine != null) return@readSafely null
            val change = saved.prepared ?: return@readSafely saved
            val committed = requireNotNull(readHistory(saved)).commit
            val resolved = change.resolve(saved, committed)
            if (retirePrepared) saveSettings(resolved)
            resolved
        } else {
            // An interrupted first opt-in can leave an empty collection but no policy.
            require(!settingsSeen)
            history.read()?.let { require(decode<HistoryFile>(it).recorded.isEmpty()) }
            RecordingFile(1, emptyList(), emptyList())
        }
    }

    private fun readHistory(current: RecordingFile): HistoryFile? = readSafely {
        val bytes = history.read()
        if (bytes == null) {
            require(current.policies.isEmpty())
            HistoryFile(1, emptyList())
        } else {
            val file = decode<HistoryFile>(bytes)
            val ids = current.policies.mapTo(mutableSetOf()) { it.routineId }
            val staged = current.staged.associateBy { it.id }
            require(file.recorded.all { it.routineId in ids && (staged[it.id] ?: it) == it })
            file
        }
    }

    private inline fun <T> readSafely(block: () -> T): T? = try {
        block()
    } catch (_: AtomicDocumentIoException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: CharacterCodingException) {
        null
    }

    /** Private canonical bytes also reject duplicate field names before rewriting a damaged document. */
    private inline fun <reified T> decode(bytes: ByteArray): T {
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        val data = Json.decodeFromString<T>(text)
        require(Json.encodeToString(data) == text)
        return data
    }

    private inline fun <reified T> AtomicDocumentIo.writeVerified(value: T): Boolean {
        val bytes = readSafely {
            Json.encodeToString(value).encodeToByteArray(throwOnInvalidSequence = true).also {
                require(decode<T>(it) == value)
            }
        } ?: return false
        return try {
            replace(bytes)
            true
        } catch (failure: AtomicDocumentIoException) {
            failure.commitOutcome == DocumentCommitOutcome.MAY_HAVE_COMMITTED &&
                readSafely { read() }?.contentEquals(bytes) == true
        }
    }
}
