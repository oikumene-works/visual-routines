package io.github.ewoc2026.visualroutines

import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class PersonalRoutineNamesTest {
    private fun names(vararg titles: String): PersonalRoutineNames {
        val routines = titles.mapIndexed { i, name -> Routine("r$i", name, emptyList()) }
        return requireNotNull(PersonalRoutineNames.from(RoutineCatalog(routines, routines.map { it.id }.toSet())))
    }

    @Test fun comparisonHandlesPasteCaseAndCanonicalEquivalenceWithoutFoldingDistinctLettersOrJoiners() {
        val taken = names("Kävely tänään", "Straße", "☀", "ΟΣ")
        for (alias in listOf(" KÄVELY  TÄNÄÄN ", "Ka\u0308ve\u200bly\u00a0\n\ttänään", "straße", "STRASSE", "οσ", "ος")) {
            assertEquals(alias, RoutineNameProblem.Taken, taken.problem(null, alias))
        }
        assertNull(taken.problem(null, "Kavely tänään"))
        assertNull(taken.problem("r0", "KÄVELY TÄNÄÄN"))
        assertNotEquals(routineNameKey("👩‍🔬"), routineNameKey("👩🔬"))
        assertNotEquals(routineNameKey("a\u200cb"), routineNameKey("ab"))
        assertNotEquals(routineNameKey("I"), routineNameKey("ı"))
    }

    @Test fun canonicalOrderPrecedesFoldingEvenForMarksNewerThanThePlatform() {
        assertEquals(routineNameKey("\u1f82"), routineNameKey("\u1f00\u0345\u0340"))
        assertEquals(routineNameKey("\u00e0\u05ae\u1ad5\u0315b"), routineNameKey("a\u0315\u0300\u05ae\u1ad5b"))
        fun character(code: Int) = String(Character.toChars(code))
        assertEquals(routineNameKey(character(0x105c9)), routineNameKey(character(0x105d2) + "\u0307"))
    }

    @Test fun invisibleInputCannotBeSavedButSymbolsAreValid() {
        val empty = names()
        for (hidden in listOf("", " \t\u00a0", "\u200b\u200c\u200d", "\u2060\ufeff\u200f", "\u2800", "\ufe0f", "\u0308", "a\ud83d")) {
            assertEquals(RoutineNameProblem.NotVisible, empty.problem(null, hidden))
        }
        for (visible in listOf("☀", "✅", "♪", "!", "1", "🐕‍🦺", "ن")) assertNull(empty.problem(null, visible))
    }

    @Test fun countsExtendedGraphemesAndReportsExactExcess() {
        val empty = names()
        for (unit in listOf("a", "a\u0308", "🧑🏽‍🚀", "🇫🇮", "1️⃣", "👩‍👩‍👧‍👧", "क्ष", "각", "한")) {
            assertEquals(unit, 1, routineNameLength(unit))
            assertNull(unit, empty.problem(null, unit.repeat(60)))
            assertEquals(unit, RoutineNameProblem.TooLong(3), empty.problem(null, unit.repeat(63)))
        }
        assertEquals(2, routineNameLength("🇫🇮🇸"))
        assertEquals(2, routineNameLength("a\u200db"))
        assertEquals(1, routineNameLength("\r\n"))
    }

    @Test fun onlyPersonalIdsCountOnceAndLoadFailureCannotReportACompleteList() {
        val first = Routine("a", " KÄVELY", emptyList())
        val second = Routine("b", "Kävely", emptyList())
        val example = Routine("example", "Kävely", emptyList())
        val catalog = RoutineCatalog(listOf(first, first, example, second), setOf("a", "b"))
        val group = PersonalRoutineNames.from(catalog)!!.groups.single()
        assertEquals(listOf(MatchingRoutine("a", " KÄVELY", 1), MatchingRoutine("b", "Kävely", 2)), group)
        assertTrue(PersonalRoutineNames.from(catalog.copy(userRoutineIds = setOf("a")))!!.groups.isEmpty())
        assertNull(PersonalRoutineNames.from(catalog.copy(userRoutineLoadError = RoutineStoreException("test"))))
        assertNull(PersonalRoutineNames.from(catalog.copy(userRoutineIds = setOf("missing"))))
    }

    @Test fun previewReservesNamesAcrossGroupsWithoutRenumberingUnrelatedRows() {
        val names = names("Aamutoimet", "aamutoimet", "AAMUTOIMET", " Aamutoimet\u00a0(2) ", "AAMUTOIMET (4)", "B", "B")
        assertEquals(2, names.groups.size)
        val change = names.number("r0") as RoutineNameChange
        assertEquals(mapOf("r1" to "aamutoimet (5)", "r2" to "AAMUTOIMET (3)"), change.replacements)
        assertEquals(RoutineNameProblem.Taken, names.rename("r2", "Aamutoimet (2)"))
        assertEquals(RoutineNameProblem.Taken, names.rename("r1", "Aamutoimet"))
        assertEquals(RoutineNameProblem.Stale, names.number("r3"))
        assertEquals(RoutineNameProblem.Stale, names.rename("example", "A"))
    }

    @Test fun aLongGroupNeedsOneShorterBaseAndNeverShortensTheKeptTitle() {
        val long = "👩‍🚒".repeat(62)
        val names = names(*Array(10) { long })
        assertEquals(RoutineNameProblem.TooLong(7), names.number("r1"))
        assertEquals(RoutineNameProblem.NotVisible, names.number("r1", "\u200b"))
        assertEquals(RoutineNameProblem.TooLong(1), names.number("r1", "A".repeat(56)))
        val preview = names.number("r1", "A".repeat(55)) as RoutineNameChange
        assertEquals(long, preview.group[1].name)
        assertFalse("r1" in preview.replacements)
        assertEquals("A".repeat(55) + " (10)", preview.replacements["r9"])
    }

    @Test fun copySuggestionsUseTheFirstFreeSuffixWithTheSameComparisonAsSave() {
        val taken = names("KA\u0308VELY\u00a0(KOPIO)", "Käve\u200bly (kopio  2)", "Kävely (kopio 4)")
        assertEquals("Kävely (kopio 3)", taken.suggestCopyName("Kävely", "kopio"))
        assertEquals("Kävely (copy)", taken.suggestCopyName("Kävely", "copy"))
        assertEquals("Kavely (kopio)", taken.suggestCopyName("Kavely", "kopio"))
        assertEquals("Morning (copy 2)", names("Morning (copy)").suggestCopyName("Morning", "copy"))
    }

    @Test fun copySuffixAndItsDigitsAlwaysFitAfterShorteningWholeGraphemes() {
        for (unit in listOf("a\u0308", "🧑🏽‍🚀", "🇫🇮", "क्ष")) {
            val source = unit.repeat(67)
            val taken = names(*(1..99).map { number ->
                when {
                    number == 1 -> unit.repeat(52) + " (kopio)"
                    number < 10 -> unit.repeat(50) + " (kopio $number)"
                    else -> unit.repeat(49) + " (kopio $number)"
                }
            }.toTypedArray())
            val suggestion = taken.suggestCopyName(source, "kopio")
            assertEquals(unit.repeat(48) + " (kopio 100)", suggestion)
            assertEquals(60, routineNameLength(suggestion))
            assertNull(taken.problem(null, suggestion))
        }
        val words = "A".repeat(51)
        assertEquals("$words (kopio)", names().suggestCopyName("$words next word", "kopio"))
    }

    @Test fun exampleCopyAndOrdinaryDraftUseTheSameCheckAndAllowRetryWithOriginalDraftId() {
        val backend = RecordingAtomicDocumentBackend()
        val repository = JsonRoutineRepository(JsonRoutineStore(AtomicDocumentIo(backend), "names"), TestBundledLanguages())
        val state = testState(FakeSessionStore(), repository)
        val example = state.exampleRoutines.first()
        val steps = listOf(RoutineStepContent("Go"))
        assertTrue(state.createRoutine(example.name, steps))
        val first = state.userRoutineIds.single()
        state.openRoutineCopy(example.id)
        val screen = state.screen as AppScreen.CreateRoutine
        assertFalse(state.createRoutine("  " + example.name.uppercase(), screen.draft.steps))
        assertEquals(RoutineNameProblem.Taken, state.nameProblem)
        assertSame(screen, state.screen)
        assertNull(state.userRoutineLoadError)
        assertEquals(1, backend.startWriteCount)
        assertTrue(state.createRoutine("Oma  Kävely", screen.draft.steps))
        assertEquals(setOf(first, screen.routineId), state.userRoutineIds)
        assertEquals("Oma  Kävely", state.routine(screen.routineId).name)
        state.openEditRoutine(first)
        assertFalse(state.updateRoutine(first, "Oma kävely", steps))
        assertEquals(RoutineNameProblem.Taken, state.nameProblem)
        assertTrue(state.screen is AppScreen.EditRoutine)
        assertTrue(state.updateRoutine(first, example.name.uppercase(), steps))
        assertNull(state.nameProblem)
        state.openCreateRoutine()
        assertFalse(state.createRoutine("A".repeat(61), steps))
        assertEquals(RoutineNameProblem.TooLong(1), state.nameProblem)
        assertFalse(state.createRoutine("\u200b", steps))
        assertEquals(RoutineNameProblem.NotVisible, state.nameProblem)
        assertEquals(3, backend.startWriteCount)
    }

    @Test fun freshDiskCheckCatchesAConflictAfterOpeningADraftAndExcludesTheSameIdOnRetry() {
        val backend = RecordingAtomicDocumentBackend()
        val repository = JsonRoutineRepository(JsonRoutineStore(AtomicDocumentIo(backend), "names"), emptyList())
        val state = testState(FakeSessionStore(), repository)
        state.openCreateRoutine()
        val steps = listOf(RoutineStepContent("Go"))
        val id = UUID.randomUUID().toString()
        repository.createRoutine(id, "Taken", steps)
        repository.createRoutine(id, "Taken", steps)
        assertFalse(state.createRoutine("TAKEN", steps))
        assertEquals(RoutineNameProblem.Taken, state.nameProblem)
        assertNull(state.userRoutineLoadError)
        assertEquals(1, backend.startWriteCount)
        assertTrue(state.createRoutine("Other", steps))
        assertThrows(NameRejected::class.java) { repository.updateRoutine(id, "other", steps) }
        assertEquals(2, backend.startWriteCount)
    }
}
