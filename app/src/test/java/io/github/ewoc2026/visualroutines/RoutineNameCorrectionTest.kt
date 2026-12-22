package io.github.ewoc2026.visualroutines

import androidx.compose.ui.text.input.TextFieldValue
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

/** Only a verified name transaction can remove a conflict. Reopen through a fresh repository. */
class RoutineNameCorrectionTest {
    private val first = id(1)
    private val second = id(2)
    private val third = id(3)
    private val disk = RecordingAtomicDocumentBackend()
    private fun id(number: Int) = UUID(1, number.toLong()).toString()
    private fun store() = JsonRoutineStore(AtomicDocumentIo(disk), "names")
    private fun repo() = JsonRoutineRepository(store(), emptyList())
    private fun fresh() = testState(FakeSessionStore(), repo())
    private val VisualRoutinesState.names get() = requireNotNull(personalNames)

    private fun seed(count: Int, title: String = "Aamutoimet"): StoredRoutineDocument {
        val document = StoredRoutineDocument(routines = (1..count).map { number ->
            StoredRoutine(id(number), title, listOf(StoredRoutineStep(
                id(1000 + number), "Step $number", "Note $number",
                StoredRoutineStepImage(StoredImageSource.IMPORTED, "asset-$number",
                    StoredImageSemanticRole.INFORMATIVE, "Picture $number"),
            )), RoutineReadingLanguage.Finnish)
        })
        store().update { document }
        return document
    }

    @Test fun twoThreeTenAndNinetyNineKeepTheirIdentitiesAndSaveOnceEvenOnRetry() {
        for (size in listOf(2, 3, 10, 99)) {
            val original = seed(size)
            val state = fresh()
            val writes = disk.startWriteCount
            val change = state.names.number(second) as RoutineNameChange
            assertEquals(size - 1, change.replacements.size)
            assertFalse(second in change.replacements)
            assertEquals(writes, disk.startWriteCount)
            assertEquals(NameSaveResult.Saved, state.saveNameCorrection(change))
            assertTrue(state.names.groups.isEmpty())
            assertEquals(NameSaveResult.Saved, fresh().saveNameCorrection(change))
            assertEquals(writes + 1, disk.startWriteCount)
            val expected = original.routines.mapIndexed { i, row ->
                if (row.id == second) row else row.copy(title = "Aamutoimet (${i + 1})")
            }
            assertEquals(expected, store().load().routines)
            assertTrue(fresh().names.groups.isEmpty())
        }
    }

    @Test fun manualThenNumberedCorrectionKeepsNumbersTwoAndThree() {
        seed(3)
        val state = fresh()
        val manual = state.names.rename(first, "Aamutoimet arkipäivinä") as RoutineNameChange
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(manual))
        assertEquals(listOf(2, 3), state.names.groups.single().map { it.number })
        assertEquals(listOf(second, third), fresh().names.groups.single().map { it.id })
        assertEquals(RoutineNameProblem.Stale, state.names.rename(first, "Changed"))
        val rest = state.names.number(second) as RoutineNameChange
        assertEquals(mapOf(third to "Aamutoimet (3)"), rest.replacements)
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(rest))
        assertEquals(listOf("Aamutoimet arkipäivinä", "Aamutoimet", "Aamutoimet (3)"),
            fresh().routines.map { it.name })
    }

    @Test fun changedKeeperMissingMemberNewDuplicateAndOccupiedTargetInvalidateThePreview() {
        val original = seed(3)
        val firstRow = original.routines.first()
        for (rows in listOf(
            original.routines.dropLast(1),
            listOf(firstRow.copy(title = "Uusi")) + original.routines.drop(1),
            original.routines + firstRow.copy(id = id(4), title = " AamuTOIMET "),
            original.routines + firstRow.copy(id = id(4), title = "aamutoimet\u00a0(2)"),
        )) {
            store().update { original }
            val state = fresh()
            val preview = state.names.number(first) as RoutineNameChange
            store().update { it.copy(routines = rows) }
            val writes = disk.startWriteCount
            assertEquals(NameSaveResult.Stale, state.saveNameCorrection(preview))
            assertEquals(writes, disk.startWriteCount)
            assertEquals(rows, store().load().routines)
            assertEquals(rows.map { it.id to it.title }, state.routines.map { it.id to it.name })
        }
    }

    @Test fun changingPreviewInputsCannotChangeTheApprovedTargetsOrNames() {
        seed(2)
        val state = fresh()
        val rows = state.names.groups.single().toMutableList()
        val targets = mutableMapOf(second to "Aamutoimet (2)")
        val preview = RoutineNameChange(rows, targets)
        targets[first] = "Changed keeper"
        targets[second] = "Changed name"
        rows.clear()
        assertEquals(2, preview.group.size)
        assertEquals(mapOf(second to "Aamutoimet (2)"), preview.replacements)
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(preview))
        assertEquals(listOf("Aamutoimet", "Aamutoimet (2)"), fresh().routines.map { it.name })
    }

    @Test fun correctionOnlyWritesTitlesAndPreservesCurrentDiskOrderAndUnrelatedConflicts() {
        val original = seed(2)
        val state = fresh()
        val preview = state.names.rename(second, "Ilta") as RoutineNameChange
        val latest = listOf(
            original.routines.last().copy(steps = original.routines.first().steps),
            original.routines.first(), original.routines.first().copy(id = third, title = "B"),
            original.routines.first().copy(id = id(4), title = "b"),
        )
        store().update { it.copy(routines = latest) }
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(preview))
        assertEquals(listOf(latest.first().copy(title = "Ilta")) + latest.drop(1), store().load().routines)
        assertEquals(listOf(third, id(4)), state.names.groups.single().map { it.id })
    }

    @Test fun interruptedBatchAndLostWriteKeepTheWholeOriginalUntilVerifiedRetry() {
        val original = seed(99)
        val state = fresh()
        val change = state.names.number(first) as RoutineNameChange
        disk.failSync = true
        assertEquals(NameSaveResult.NotSaved, state.saveNameCorrection(change))
        assertEquals(1, disk.abortCount)
        assertEquals(original, store().load())
        assertEquals(99, fresh().names.groups.single().size)
        disk.failSync = false
        disk.applyCommit = false
        assertEquals(NameSaveResult.Unconfirmed, state.saveNameCorrection(change))
        assertEquals(99, state.names.groups.single().size)
        assertEquals(original, store().load())
        disk.applyCommit = true
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(change))
        assertTrue(fresh().names.groups.isEmpty())
    }

    @Test fun lostAcknowledgementNeverAddsANumberTwice() {
        for (failures in 1..2) {
            disk.readFailuresAfterCommit = 0
            seed(10)
            val state = fresh()
            val change = state.names.number(first) as RoutineNameChange
            disk.readFailuresAfterCommit = failures
            val writes = disk.startWriteCount
            val result = state.saveNameCorrection(change)
            if (failures == 1) {
                assertEquals(NameSaveResult.Saved, result)
            } else {
                assertEquals(NameSaveResult.Unconfirmed, result)
                assertEquals(10, state.names.groups.single().size)
                assertTrue(fresh().names.groups.isEmpty())
                assertEquals(NameSaveResult.Saved, state.saveNameCorrection(change))
            }
            assertEquals(writes + 1, disk.startWriteCount)
            assertEquals("Aamutoimet (10)", fresh().routine(id(10)).name)
            assertTrue(state.names.groups.isEmpty())
        }
    }

    @Test fun detectionWaitsForACompleteCatalogAndRechecksOnRetry() {
        seed(2)
        val original = requireNotNull(disk.committedBytes())
        AtomicDocumentIo(disk).replace("invalid".encodeToByteArray())
        val state = fresh()
        assertNull(state.personalNames)
        AtomicDocumentIo(disk).replace(original)
        state.retryRoutineLoad()
        assertTrue(state.screen is AppScreen.CorrectNames)
        assertEquals(listOf(first, second), state.names.groups.single().map { it.id })
    }

    @Test fun unchangedLongTitleSurvivesStepEditAndNumberingKeepsTheEntireOriginal() {
        val title = "  " + "A".repeat(75) + "  "
        seed(2, title)
        val state = fresh()
        val change = state.names.number(first, "Lyhyt") as RoutineNameChange
        assertEquals(NameSaveResult.Saved, state.saveNameCorrection(change))
        assertEquals(title, state.routine(first).name)
        assertEquals("Lyhyt (2)", state.routine(second).name)
        val steps = listOf(RoutineStepContent("Changed step"))
        assertTrue(state.updateRoutine(first, title, steps))
        assertEquals(title, fresh().routine(first).name)
        assertFalse(state.updateRoutine(first, "B".repeat(74), steps))
        assertEquals(RoutineNameProblem.TooLong(14), state.nameProblem)
        assertTrue(state.updateRoutine(first, "Short", steps))
        assertEquals("Short", fresh().routine(first).name)
    }

    @Test fun cancellingOrLosingPermissionCannotApplyAStaleConfirmation() {
        val original = seed(2)
        val state = fresh()
        val view = (state.screen as AppScreen.CorrectNames).view
        view.choose()
        view.select(view.rows.first())
        state.updateAllowRoutineEditing(false)
        state.updateAllowRoutineEditing(true)
        view.confirm()
        assertEquals(NamePage.Compare, view.page)
        assertEquals(original, store().load())
        view.choose()
        view.select(view.rows.last())
        view.back()
        view.confirm()
        assertEquals(original, store().load())
        view.edit(view.rows.first())
        view.type(TextFieldValue("Arki"))
        view.saveManual()
        view.saveManual()
        assertEquals(NamePage.Complete, view.page)
        assertEquals(2, disk.startWriteCount)
        assertEquals(listOf("Arki", "Aamutoimet"), fresh().homeRoutines.map { it.name })
        assertEquals(AppScreen.Home, fresh().screen)
    }

    @Test fun unrelatedRoutinesCanMoveAndRunWhileTwoGroupsWaitForCorrection() {
        seed(2)
        val steps = listOf(RoutineStepContent("Go"))
        for ((key, title) in listOf(third to "Arki", id(4) to "Ilta", id(5) to "ILTA", id(6) to "Yö")) {
            store().seedLegacyRoutine(key, title, steps)
        }
        val state = fresh()
        state.backHome()
        assertEquals(listOf("Arki", "Yö"), state.startChoices.map { it.name })
        assertEquals(RoutineMoveResult.Moved, state.moveUserRoutine(third, 1))
        assertEquals(listOf(first, second, id(6), id(4), id(5), third), state.routines.map { it.id })
        state.openManageRoutines()
        assertEquals(RoutineMoveResult.Ignored, state.moveUserRoutine(id(5), 1))
        val secondGroup = (state.screen as AppScreen.CorrectNames).view
        secondGroup.choose()
        secondGroup.select(secondGroup.rows.last())
        secondGroup.confirm()
        secondGroup.home()
        assertEquals(listOf("Yö", "Ilta (1)", "ILTA", "Arki"), state.startChoices.map { it.name })
        assertEquals(1, fresh().names.groups.size)
        state.openRoutine(third)
        state.startRoutine(third)
        assertEquals(third, state.currentRun!!.routineId)
    }

    @Test fun occupiedTargetAndUnknownAcknowledgementHaveSafeExits() {
        seed(2)
        val state = fresh()
        val view = (state.screen as AppScreen.CorrectNames).view
        view.choose()
        view.select(view.rows.first())
        store().seedLegacyRoutine(third, "AAMUTOIMET (2)", listOf(RoutineStepContent("Go")))
        view.confirm()
        assertEquals(NamePage.Changed, view.page)
        view.back()
        assertEquals(listOf(third), state.startChoices.map { it.id })
        assertTrue(state.redirectMatchingName(first))
        val retry = (state.screen as AppScreen.CorrectNames).view
        retry.choose()
        retry.select(retry.rows.first())
        disk.readFailuresAfterCommit = 2
        retry.confirm()
        assertEquals(NamePage.Unconfirmed, retry.page)
        assertTrue(state.needsName(first))
        val writes = disk.startWriteCount
        retry.home()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals("Aamutoimet (3)", state.routine(second).name)
        assertFalse(state.needsName(first))
        assertEquals(writes, disk.startWriteCount)
    }
}
