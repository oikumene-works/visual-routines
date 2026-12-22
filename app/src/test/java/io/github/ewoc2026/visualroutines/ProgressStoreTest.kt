package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressStoreTest {
    private val f = ProgressFixture()
    private val a = f.first
    private val b = f.second
    private val catalog = f.catalog

    @Test
    @Config(sdk = [23, 35])
    fun firstUseAndLastRemovalAreDifferentStates() = runBlocking {
        assertTrue(f.open().load(catalog).verified().runs.isEmpty())
        assertFalse(f.file.exists())
        val token = UUID.randomUUID()
        val run = f.open().start(catalog, a.id, token).run(a)
        assertEquals(ActiveSession(a.id, a.steps.first().id, bundledContentLanguage = "en"), run.session)
        assertEquals(token, run.runId)
        assertEquals(1L, run.revision)
        assertEquals(run, f.open().start(catalog, a.id, token).run(a))
        assertTrue(f.open().remove(catalog, run).verified().runs.isEmpty())
        assertTrue(f.file.isFile)
        f.seedIds()
        val stale = f.preferences.all
        assertTrue(f.open().load(catalog).verified().runs.isEmpty())
        assertEquals(stale, f.preferences.all)
        assertTrue(f.open().remove(catalog, run).verified().runs.isEmpty())
    }

    @Test fun twoRunsKeepTheirOwnMarksAndLanguagesAcrossReorderAndRepeat() = runBlocking {
        f.examples.selectedLanguage = "fi"
        val first = f.open().start(catalog, a.id, UUID.randomUUID()).run(a)
        val paused = f.open().save(catalog, first, f.marked(a, "fi")).run(a)
        f.examples.selectedLanguage = "en"
        val second = f.open().start(catalog, b.id, UUID.randomUUID()).run(b)
        val next = f.marked(b).copy(currentStepId = b.steps[3].id)
        val saved = f.open().save(catalog, second, next).run(b)
        val reordered = RoutineCatalog(catalog.routines.reversed())
        val restored = f.open().load(reordered).verified()
        assertEquals(mapOf(a.id to paused, b.id to saved), restored.runs)
        assertEquals(f.marked(a, "fi"), paused.session)
        assertEquals(next, saved.session)
        val remaining = f.open().remove(reordered, saved).verified()
        assertEquals(mapOf(a.id to paused), remaining.runs)
        f.examples.selectedLanguage = "fi"
        val repeated = f.open().start(reordered, b.id, UUID.randomUUID()).run(b)
        assertTrue(repeated.session.statuses.isEmpty())
        assertEquals("fi", repeated.session.bundledContentLanguage)
        assertEquals(b.steps.first().id, repeated.session.currentStepId)
        assertNotEquals(saved.runId, repeated.runId)
        assertEquals(ProgressResult.Failure.Conflict, f.open().remove(reordered, saved))
        assertEquals(ProgressResult.Failure.Conflict, f.open().save(reordered, saved, next))
        assertEquals(ProgressResult.Failure.Conflict, f.open().start(reordered, b.id, saved.runId))
        assertEquals(mapOf(a.id to paused, b.id to repeated), f.open().load(catalog).verified().runs)
    }

    @Test fun staleActionsCannotUndoARevisionOrChangeIdentity() = runBlocking {
        val store = f.open()
        val initial = store.start(catalog, a.id, UUID.randomUUID()).run(a)
        val next = f.marked(a)
        val saved = store.save(catalog, initial, next).run(a)
        assertEquals(2L, saved.revision)
        val before = f.file.readBytes()
        assertEquals(saved, store.save(catalog, initial, next).run(a))
        assertEquals(saved, store.save(catalog, saved, next).run(a))
        assertEquals(ProgressResult.Failure.Conflict, store.remove(catalog, initial))
        assertEquals(ProgressResult.Failure.Conflict, store.save(catalog, initial, initial.session))
        assertEquals(ProgressResult.Failure.Conflict, store.start(catalog, b.id, initial.runId))
        for (invalid in listOf(
            f.marked(b), f.marked(a, "fi"), next.copy(currentStepId = "unknown"),
            next.copy(statuses = mapOf("unknown" to StepStatus.SKIPPED)),
        )) {
            assertEquals(ProgressResult.Failure.InvalidData, store.save(catalog, saved, invalid))
        }
        assertArrayEquals(before, f.file.readBytes())
        assertEquals(saved, f.open().load(catalog).run(a))
    }

    @Test fun concurrentSavesWithEqualNamesKeepBothIdsAndRejectTheLosingRevision() = runBlocking {
        val same = RoutineCatalog(listOf(a, b.copy(name = a.name)), setOf(a.id, b.id))
        val store = f.open()
        val starts = same.routines.map { routine ->
            async { store.start(same, routine.id, UUID.randomUUID()).run(routine) }
        }.awaitAll()
        val updates = starts.mapIndexed { index, run ->
            async { store.save(same, run, f.marked(same.routines[index], null)) }
        }.awaitAll()
        val expected = updates.mapIndexed { i, result -> result.run(same.routines[i]) }
        val both = f.open().load(same).verified()
        assertEquals(expected.toSet(), both.runs.values.toSet())
        val saved = both.runs.getValue(a.id)
        val race = listOf(2, 3).map { index ->
            async { store.save(same, saved, saved.session.copy(currentStepId = a.steps[index].id)) }
        }.awaitAll()
        assertEquals(1, race.count { it == ProgressResult.Failure.Conflict })
        val winner = race.single { it is ProgressResult.Verified }.run(a)
        val disk = f.open().load(same).verified()
        assertEquals(mapOf(a.id to winner, b.id to expected[1]), disk.runs)
    }

    @Test fun changingOneOfAThousandRunsPreservesEveryOtherRecord() = runBlocking {
        val routines = List(1_000) {
            val steps = List(20) { RoutineStep(UUID.randomUUID().toString(), "Step") }
            Routine(UUID.randomUUID().toString(), "Same name", steps)
        }
        val catalog = RoutineCatalog(routines, routines.mapTo(mutableSetOf()) { it.id })
        val runs = routines.associate { routine ->
            val marks = routine.steps.take(10).associate { it.id to StepStatus.DONE }
            routine.id to SavedRun(UUID.randomUUID(), 1, ActiveSession(routine.id, routine.steps[10].id, marks))
        }
        f.file.writeBytes(ProgressJson.encode(ProgressDocument(runs)))
        val routine = routines[501]
        val before = runs.getValue(routine.id)
        val next = before.session.copy(
            currentStepId = routine.steps[11].id,
            statuses = before.session.statuses + (routine.steps[10].id to StepStatus.SKIPPED),
        )
        val expected = runs + (routine.id to before.copy(revision = 2L, session = next))
        val store = f.open()
        assertEquals(runs, store.load(catalog).verified().runs)
        val result = store.save(catalog, before, next)
        assertEquals(expected, result.verified().runs)
        assertEquals(expected, f.open().load(catalog).verified().runs)
    }

    @Test fun unavailableRecordSurvivesUnrelatedWritesAndCannotBeOverwritten() = runBlocking {
        val saved = f.open().start(catalog, a.id, UUID.randomUUID()).run(a)
        val missing = RoutineCatalog(listOf(b))
        val loaded = f.open().load(missing).verified()
        assertEquals(setOf(a.id), loaded.unavailable)
        assertTrue(loaded.runs.isEmpty())
        assertEquals(ProgressResult.Failure.Unavailable, f.open().remove(missing, saved))
        assertEquals(ProgressResult.Failure.Unavailable, f.open().start(missing, a.id, UUID.randomUUID()))
        val other = f.open().start(missing, b.id, UUID.randomUUID()).run(b)
        assertEquals(mapOf(a.id to saved, b.id to other), f.open().load(catalog).verified().runs)
    }
}
