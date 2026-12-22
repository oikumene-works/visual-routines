package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/** Independent owners use the same bytes across restarts. Faults can affect just one attempt. */
internal class PendingFixture(
    val counts: List<Int> = listOf(2, 1),
    names: List<String> = listOf("Bussille", "Workout"),
    val clock: TestHistoryClock = TestHistoryClock(),
    val days: Int = 90,
) {
    val routines = counts.mapIndexed { index, _ ->
        Routine("r$index", names.getOrNull(index) ?: "Routine $index", listOf(RoutineStep("one", "Go")))
    }
    val original = routines.flatMapIndexed { index, routine ->
        List(counts[index]) { Completion(UUID.randomUUID().toString(), routine.id, clock.today()) }
    }
    private val initial = RecordingFile(1, routines.map { RecordingPolicy(it.id, true, days, clock.today()) }, original)
    val settings = RecordingAtomicDocumentBackend(Json.encodeToString(initial).encodeToByteArray())
    val dates = RecordingAtomicDocumentBackend(Json.encodeToString(HistoryFile(1, emptyList())).encodeToByteArray())
    var reject = emptySet<Int>()
    var interruptBefore: Int? = null
    class Interrupted : Error()
    private val controlled = object : AtomicDocumentBackend by dates {
        override fun startWrite(): AtomicDocumentPendingWrite {
            val next = dates.startWriteCount + 1
            if (interruptBefore == next) throw Interrupted()
            dates.failSync = next in reject
            return dates.startWrite()
        }
    }

    fun store() = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(controlled), clock)
    fun fresh(editable: Boolean = true, progress: RunStorage = FakeSessionStore()) =
        testState(progress, BundledRoutineRepository(routines),
            InMemorySettingsStore(HomeSettings(allowRoutineEditing = editable)), store())
    fun snapshot() = runBlocking { requireNotNull(store().load()) }
    fun waiting() = snapshot().pending(clock.today())!!
    fun recorded() = snapshot().history!!.recorded
    fun writes() = settings.startWriteCount to dates.startWriteCount
}

internal fun VisualRoutinesState.pendingVisit(): PendingState {
    openPending()
    return (screen as AppScreen.Pending).view
}
