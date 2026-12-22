package io.github.ewoc2026.visualroutines

import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

/** Exercise the shared copy command before connecting it to the chooser. */
class RoutineCopyStateTest {
    private val disk = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(disk), "routine copies")
    private val languages = TestBundledLanguages().apply { selectedLanguage = "fi" }
    private val repository = JsonRoutineRepository(store, languages)
    private val source = UUID.randomUUID().toString()
    private val steps = listOf(RoutineStepContent("Stand up.", "Use the chair."), RoutineStepContent("Stretch."))

    init {
        repository.createRoutine(source, "Aamutoimet", steps, RoutineReadingLanguage.English)
    }

    private fun fresh() = testState(FakeSessionStore(), repository)

    private fun VisualRoutinesState.draftFrom(id: String): AppScreen.CreateRoutine {
        openRoutineCopy(id)
        return screen as AppScreen.CreateRoutine
    }

    @Test fun cancellingWritesNothingAndAnotherDraftHasFreshIds() {
        val state = fresh()
        val before = disk.committedBytes()
        val first = state.draftFrom(source)
        assertEquals("Aamutoimet (kopio)", first.draft.title)
        assertEquals(RoutineReadingLanguage.English, first.draft.readingLanguage)
        state.cancelCreateRoutine()
        assertArrayEquals(before, disk.committedBytes())
        assertEquals(setOf(source), fresh().userRoutineIds)
        val second = state.draftFrom(source)
        assertNotEquals(first.routineId, second.routineId)
        assertEquals(4, (first.draft.steps + second.draft.steps).mapNotNull { it.id }.distinct().size)
        assertTrue(state.createRoutine("Viikonloppu", second.draft.steps.reversed()))
        assertEquals("Stretch.", fresh().routine(second.routineId).steps.first().instruction)
        assertEquals("Stand up.", fresh().routine(source).steps.first().instruction)
    }

    @Test fun onlyTheSuggestionIsShortenedWhenCopyingAnOverlongLegacyName() {
        val id = UUID.randomUUID().toString()
        val name = "👩‍🚒".repeat(75)
        store.seedLegacyRoutine(id, name, steps)
        val state = fresh()
        val screen = state.draftFrom(id)
        assertEquals("👩‍🚒".repeat(52) + " (kopio)", screen.draft.title)
        assertFalse(state.createRoutine("K".repeat(61), screen.draft.steps))
        assertEquals(RoutineNameProblem.TooLong(1), state.nameProblem)
        assertSame(screen, state.screen)
        assertTrue(state.createRoutine(screen.draft.title, screen.draft.steps))
        assertEquals(name, fresh().routine(id).name)
        assertEquals(screen.draft.title, fresh().routine(screen.routineId).name)
    }

    @Test fun permissionIsRequiredBothWhenOpeningAndWhenSaving() {
        val state = fresh()
        state.openRoutineCopy("missing")
        assertEquals(AppScreen.Home, state.screen)
        state.updateAllowRoutineEditing(false)
        state.openRoutineCopy(source)
        assertEquals(AppScreen.Home, state.screen)
        state.updateAllowRoutineEditing(true)
        val screen = state.draftFrom(source)
        state.updateAllowRoutineEditing(false)
        assertFalse(state.createRoutine(screen.draft.title, screen.draft.steps))
        assertSame(screen, state.screen)
        assertEquals(1, disk.startWriteCount)
    }

    @Test fun matchingSourcesRequireCorrectionButAnUnrelatedSourceRemainsAvailable() {
        val other = UUID.randomUUID().toString()
        store.seedLegacyRoutine(UUID.randomUUID().toString(), "AAMUTOIMET", steps)
        store.seedLegacyRoutine(other, "Ilta", steps)
        val state = fresh()
        state.backHome()
        state.openRoutineCopy(source)
        assertTrue(state.screen is AppScreen.CorrectNames)
        state.backHome()
        val copy = state.draftFrom(other)
        assertEquals(RoutineReadingLanguage.TalkBackDefault, copy.draft.readingLanguage)
        assertTrue(state.createRoutine(copy.draft.title, copy.draft.steps))
        assertEquals(2, fresh().personalNames!!.groups.single().size)
    }

    @Test fun failedCatalogReadCannotOfferAnUncheckedSuggestionEvenForAnExample() {
        AtomicDocumentIo(disk).replace("invalid".encodeToByteArray())
        val state = fresh()
        val initial = state.screen
        state.openRoutineCopy(languages.finnish.first().id)
        assertSame(initial, state.screen)
        assertNull(state.personalNames)
    }

    @Test fun conflictAfterOpeningKeepsDraftAndAcceptsAnEditedNameWithoutOverwritingAnything() {
        val state = fresh()
        val screen = state.draftFrom(source)
        val other = UUID.randomUUID().toString()
        repository.createRoutine(other, "AAMUTOIMET (KOPIO)", listOf(RoutineStepContent("Other")))
        val before = disk.committedBytes()
        assertFalse(state.createRoutine(screen.draft.title, screen.draft.steps))
        assertEquals(RoutineNameProblem.Taken, state.nameProblem)
        assertSame(screen, state.screen)
        assertArrayEquals(before, disk.committedBytes())
        assertTrue(state.createRoutine("Aamutoimet arkipäivinä", screen.draft.steps))
        assertEquals("Other", fresh().routine(other).steps.single().instruction)
        assertEquals("Aamutoimet arkipäivinä", fresh().routine(screen.routineId).name)
    }

    @Test fun retryAfterWriteFailureAndRestorationAfterLostAcknowledgementUseOneCopyIdentity() {
        val state = fresh()
        val screen = state.draftFrom(source)
        val draft = screen.draft
        val before = disk.committedBytes()
        disk.failSync = true
        assertFalse(state.createRoutine(draft.title, draft.steps))
        assertSame(screen, state.screen)
        assertArrayEquals(before, disk.committedBytes())
        disk.failSync = false
        disk.readFailuresAfterCommit = 2
        assertFalse(state.createRoutine(draft.title, draft.steps))
        assertTrue(state.userRoutineLoadError!!.mayHaveCommitted)
        assertSame(screen, state.screen)
        val encoded = encodeEditorScreen(screen.restorableEditorScreenOrNull()!!)
        val restored = decodeEditorScreen(encoded) as RestorableEditorScreen.Create
        disk.readFailuresAfterCommit = 0
        languages.selectedLanguage = "en"
        val restarted = fresh()
        restarted.openCreateRoutine(restored.draft, restored.returnDestination, restored.routineId)
        assertEquals(screen, restarted.screen)
        assertTrue(restarted.createRoutine(restored.draft.title, restored.draft.steps))
        assertEquals(2, disk.commitCount)
        assertEquals(listOf(source, screen.routineId), store.load().routines.map { it.id })
        val copy = fresh().routine(screen.routineId)
        assertEquals("Aamutoimet (kopio)", copy.name)
        assertEquals(draft.steps.map { it.id }, copy.steps.map { it.id })
        assertEquals(state.routine(source), fresh().routine(source))
    }
}
