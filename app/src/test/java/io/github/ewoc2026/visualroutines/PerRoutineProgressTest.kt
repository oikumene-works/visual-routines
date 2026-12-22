package io.github.ewoc2026.visualroutines

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Integration between the screen state, the actual store, and the per-run recovery choices. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PerRoutineProgressTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val bus = UUID.randomUUID().toString()
    private val workout = UUID.randomUUID().toString()
    private val steps = (1..5).map { RoutineStepContent("Instruction $it") }
    private val f = ProgressFixture()
    private val disk = RecordingAtomicDocumentBackend()
    private val first = f.first.id
    private val second = f.second.id

    private fun fresh() = VisualRoutinesViewModel.Factory(app).create(VisualRoutinesViewModel::class.java)
        .state.awaitProgress()
    private fun simulated() = testState(f.open(disk), BundledRoutineRepository(f.examples))
    private fun stored() = runBlocking { f.open(disk).load(f.catalog).verified().runs }
    private fun VisualRoutinesState.card(id: String) = unfinishedRuns.single { it.routineId == id }
    private fun VisualRoutinesState.discard(id: String) {
        requestReset(card(id))
        confirmReset(dialog as AppDialog.Reset)
        awaitProgress()
    }

    private fun twoPersonalRuns() {
        app.routineRepository.createRoutine(bus, "Bussille", steps)
        app.routineRepository.createRoutine(workout, "Workout", steps)
        with(fresh()) {
            updateAllowRoutineEditing(false)
            openRoutine(bus)
            backHome()
            assertFalse(f.file.exists())
            startRoutine(bus)
            awaitProgress()
            done()
            awaitProgress()
            skip()
            awaitProgress()
            previous()
            awaitProgress()
            requestPause()
            confirmPause()
            startRoutine(workout)
            awaitProgress()
            repeat(3) { done(); awaitProgress() }
            requestPause()
            confirmPause()
        }
    }

    @Test fun twoPersonalRunsReopenIndependentlyAndFinishRepeatAndDiscardWithEditingOff() {
        twoPersonalRuns()
        val saved = app.savedRuns()
        assertEquals(setOf(bus, workout), saved.keys)
        with(fresh()) {
            assertFalse(homeSettings.allowRoutineEditing)
            val a = routine(bus)
            val b = routine(workout)
            assertEquals(f.marked(a, null), card(bus).session)
            assertEquals(b.steps[3].id, card(workout).session.currentStepId)
            assertEquals(b.steps.take(3).associate { it.id to StepStatus.DONE }, card(workout).session.statuses)
            assertTrue(startChoices.none { it.id == bus || it.id == workout })
            requestReset(card(workout))
            val cancelled = dialog as AppDialog.Reset
            dismissDialog()
            assertEquals(saved, app.savedRuns())
            continueRoutine(card(workout))
            repeat(2) { done(); awaitProgress() }
            assertEquals(AppScreen.Complete(workout), screen)
            assertEquals(saved - workout, app.savedRuns())
            runAgain(workout)
            awaitProgress()
            assertEquals(ActiveSession(workout, b.steps.first().id), currentRun?.session)
            assertNotEquals(saved.getValue(workout).runId, currentRun?.id)
            confirmPause()
            requestReset(card(workout))
            val confirmed = dialog as AppDialog.Reset
            confirmReset(cancelled)
            assertEquals(confirmed, dialog)
            assertEquals(2, app.savedRuns().size)
            confirmReset(confirmed)
            awaitProgress()
            assertEquals(saved - workout, app.savedRuns())
        }
        with(fresh()) {
            continueRoutine(card(bus))
            assertEquals(saved.getValue(bus).session, currentRun?.session)
            assertEquals(AppScreen.Runner, screen)
        }
    }

    @Test @Config(sdk = [23, 35], qualifiers = "fi")
    fun aFreshActivityRestoresAPublishedEnglishRunBesideANewFinnishRun() {
        enableSeparateActivityResources()
        f.seedIds()
        val old = f.marked(f.first)
        val newId = "change-bed-linen"
        fun MainActivity.screenState() = ViewModelProvider(this)[VisualRoutinesViewModel::class.java].state.awaitProgress()
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            with(activity.get().screenState()) {
                assertEquals(AppScreen.Home, screen)
                assertEquals(old, card(first).session)
                assertTrue(f.preferences.all.isEmpty())
                openRoutine(newId)
                startRoutine(newId)
                awaitProgress()
                done()
                awaitProgress()
                skip()
                awaitProgress()
                previous()
                awaitProgress()
                requestPause()
                confirmPause()
                assertEquals(f.marked(routine(newId), "fi"), card(newId).session)
            }
        }
        val diskSnapshot = app.savedRuns()
        assertEquals(setOf(newId, first), diskSnapshot.keys)
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            val state = activity.get().screenState()
            assertEquals(diskSnapshot, state.unfinishedRuns.associate { it.routineId to it.saved })
            state.continueRoutine(state.card(first))
            assertEquals(old, state.currentRun?.session)
            assertEquals(f.first.name, state.routine(first).name)
            activity.recreate()
            assertSame(state, activity.get().screenState())
            assertEquals(AppScreen.Runner, state.screen)
            assertEquals(diskSnapshot, app.savedRuns())
        }
    }

    @Test fun allPausedPersonalRoutinesStayProtectedEvenAfterReorderingOrAStaleSave() {
        twoPersonalRuns()
        val saved = app.savedRuns()
        with(fresh()) {
            updateAllowRoutineEditing(true)
            openManageRoutines()
            for (id in saved.keys) {
                assertFalse(canEdit(id))
                openEditRoutine(id)
                assertEquals(AppScreen.ManageRoutines, screen)
                assertFalse(updateRoutine(id, "Stale editor", steps))
                requestDeleteRoutine(id)
                assertNull(dialog)
                openCreateRoutine(routineId = id)
                assertFalse(createRoutine("Stale draft", steps))
                openManageRoutines()
            }
            val ids = unfinishedRuns.map { it.routineId }
            assertEquals(RoutineMoveResult.Moved, moveUserRoutine(ids.last(), -1))
            assertEquals(ids.reversed(), fresh().unfinishedRuns.map { it.routineId })
            assertEquals(saved, app.savedRuns())
            backHome()
            discard(bus)
            assertTrue(canEdit(bus))
            assertFalse(canEdit(workout))
        }
    }

    @Test fun hiddenExamplesKeepDifferentLanguagesAndRepeatUsesTheCurrentLanguage() {
        with(simulated()) {
            startRoutine(first)
            done()
            confirmPause()
            f.examples.selectedLanguage = "fi"
            refreshBundledContent()
            startRoutine(second)
            done()
            confirmPause()
        }
        with(simulated()) {
            updateShowExampleRoutines(false)
            assertTrue(startChoices.isEmpty())
            assertEquals(listOf(first, second), unfinishedRuns.map { it.routineId })
            assertEquals(f.first, routine(first))
            assertEquals(f.examples.finnish[1], routine(second))
            continueRoutine(card(first))
            repeat(f.first.steps.size - 1) { skip() }
            assertEquals(f.first, routine(first))
            runAgain(first)
            assertEquals(f.examples.finnish.first(), routine(first))
            assertEquals("fi", stored().getValue(first).session.bundledContentLanguage)
            assertEquals("fi", card(second).session.bundledContentLanguage)
        }
    }

    @Test fun cancelledStartAndVolatileRunNeverWriteEvenWhenADifferentRunSaves() {
        with(simulated()) {
            disk.failSync = true
            startRoutine(first)
            dismissDialog()
            assertEquals(AppScreen.RoutineStart(first), screen)
            assertTrue(unfinishedRuns.isEmpty())
            startRoutine(first)
            val choice = dialog as AppDialog.StartFailed
            assertFalse(choice.uncertain)
            startWithoutSaving(choice)
            disk.failSync = false
            val attempts = disk.startWriteCount
            skip()
            requestPause()
            confirmPause()
            assertEquals(attempts, disk.startWriteCount)
            val unsaved = card(first)
            assertTrue(unsaved.withoutSaving)
            assertTrue(simulated().unfinishedRuns.isEmpty())
            startRoutine(second)
            done()
            confirmPause()
            reloadProgress()
            assertEquals(unsaved, card(first))
            assertEquals(setOf(second), stored().keys)
            continueRoutine(unsaved)
            repeat(f.first.steps.size - 1) { done() }
            assertEquals(AppScreen.Complete(first), screen)
            assertFalse(progress.finishUnconfirmed(first))
            assertEquals(setOf(second), stored().keys)
            runAgain(first)
            assertEquals(setOf(first, second), stored().keys)
        }
    }

    @Test fun retryAfterARejectedStartSavesStepOneOnceBesideTheOtherRun() {
        with(simulated()) {
            startRoutine(second)
            done()
            requestPause()
            confirmPause()
            val other = stored().getValue(second)
            disk.failSync = true
            startRoutine(first)
            val choice = dialog as AppDialog.StartFailed
            assertFalse(choice.uncertain)
            assertNull(currentRun)
            assertEquals(mapOf(second to other), stored())

            val writes = disk.startWriteCount
            disk.failSync = false
            retryStart(choice)
            retryStart(choice) // A second tap carries the old dialog.
            assertEquals(AppScreen.Runner, screen)
            assertNull(dialog)
            val saved = stored()
            val started = saved.getValue(first)
            assertEquals(choice.token, started.runId)
            assertEquals(1L, started.revision)
            assertEquals(f.first.steps.first().id, started.session.currentStepId)
            assertTrue(started.session.statuses.isEmpty())
            assertEquals(writes + 1, disk.startWriteCount)
            assertEquals(other, saved[second])
            assertEquals(started, simulated().card(first).saved)
        }
    }

    @Test fun aLostInitialAcknowledgementMustBeCheckedBeforeRetryingOrOfferingNoSave() {
        with(simulated()) {
            disk.readFailuresAfterCommit = 3
            startRoutine(first)
            val choice = dialog as AppDialog.StartFailed
            assertTrue(choice.uncertain)
            assertNull(currentRun)
            startWithoutSaving(choice)
            assertNull(currentRun)
            disk.readFailuresAfterCommit = 0
            retryStart(choice)
            assertEquals(choice.token, currentRun?.id)
            assertEquals(1, disk.startWriteCount)
            assertEquals(1L, stored().getValue(first).revision)
        }
    }

    @Test fun returningHomeAfterAnUncertainStartRevealsAnySavedCard() {
        with(simulated()) {
            disk.readFailuresAfterCommit = 3
            startRoutine(first)
            assertTrue((dialog as AppDialog.StartFailed).uncertain)
            dismissDialog()
            assertEquals(AppScreen.Home, screen)
            assertEquals(stored().getValue(first), card(first).saved)
            assertTrue(startChoices.none { it.id == first })
        }
    }

    @Test fun laterWritesToOneRunCannotSaveAnothersUnverifiedProgress() {
        with(simulated()) {
            startRoutine(first)
            done()
            val old = stored().getValue(first)
            disk.failSync = true
            skip()
            assertTrue(requireNotNull(currentRun).saveFailed)
            val attempts = disk.startWriteCount
            requestPause()
            assertEquals(attempts + 1, disk.startWriteCount)
            assertEquals(old, currentRun?.saved)
            confirmPause()
            val local = card(first)
            assertEquals(f.first.steps[2].id, local.session.currentStepId)
            disk.failSync = false
            startRoutine(second)
            done()
            confirmPause()
            reloadProgress()
            assertEquals(old, stored()[first])
            assertEquals(old.session, simulated().card(first).session)
            assertEquals(local, card(first))
            continueRoutine(local)
            previous()
            assertNotNull(recoveredAt)
            assertEquals(f.marked(f.first), stored().getValue(first).session)
            assertFalse(card(first).saveFailed)
        }
    }

    @Test fun pauseRetriesAllUnsavedMarksAndReopensAtTheLatestStep() {
        with(simulated()) {
            startRoutine(first)
            val initial = stored().getValue(first)
            disk.failSync = true
            done()
            skip()
            assertEquals(initial, stored()[first])
            assertTrue(requireNotNull(currentRun).saveFailed)

            disk.failSync = false
            requestPause()
            assertEquals(AppDialog.Pause, dialog)
            assertFalse(requireNotNull(currentRun).saveFailed)
            assertNotNull(recoveredAt)
            val expected = f.marked(f.first).copy(currentStepId = f.first.steps[2].id)
            val saved = initial.copy(revision = initial.revision + 1, session = expected)
            assertEquals(saved, stored()[first])
            confirmPause()
            assertEquals(OpenRun(saved), card(first))
            assertEquals(OpenRun(saved), simulated().card(first))
        }
    }

    @Test fun aRestartAfterAnUnconfirmedStepUsesOnlyTheRevisionThatReachedStorage() {
        for (committed in listOf(false, true)) {
            with(simulated()) {
                startRoutine(first)
                done()
                val old = stored().getValue(first)
                disk.applyCommit = committed
                disk.readFailuresAfterCommit = 3
                skip()
                val attempted = requireNotNull(currentRun?.pending)
                assertTrue(requireNotNull(currentRun).saveFailed)
                assertEquals(f.first.steps[2].id, attempted.session.currentStepId)
                assertEquals(f.marked(f.first).statuses, attempted.session.statuses)

                disk.applyCommit = true
                disk.readFailuresAfterCommit = 0
                val writes = disk.startWriteCount
                val reopened = simulated()
                assertEquals(OpenRun(if (committed) attempted else old), reopened.card(first))
                assertEquals(writes, disk.startWriteCount)
                reopened.discard(first)
            }
        }
    }

    @Test fun lostAcknowledgementFollowedByAnotherStepReconcilesEitherSavedRevision() {
        for (committed in listOf(true, false)) {
            with(simulated()) {
                startRoutine(first)
                disk.applyCommit = committed
                disk.readFailuresAfterCommit = 3
                done()
                assertNotNull(currentRun?.pending)
                disk.applyCommit = true
                disk.readFailuresAfterCommit = 0
                skip()
                assertNotNull(recoveredAt)
                val latest = stored().getValue(first)
                assertEquals(f.first.steps[2].id, latest.session.currentStepId)
                assertEquals(f.marked(f.first).statuses, latest.session.statuses)
                assertEquals(if (committed) 3L else 2L, latest.revision)
                confirmPause()
                discard(first)
            }
        }
    }

    @Test fun discardDistinguishesFailedAndUnknownAndRetriesAnAbsentRunWithoutWriting() {
        with(simulated()) {
            startRoutine(second)
            confirmPause()
            val untouched = card(second)
            startRoutine(first)
            confirmPause()
            disk.applyCommit = false
            discard(first)
            assertEquals(DiscardIssue(false, 1), card(first).discard)
            disk.applyCommit = true
            disk.readFailuresAfterCommit = 3
            retryDiscard(card(first))
            assertEquals(DiscardIssue(true, 2), card(first).discard)
            val attempts = disk.startWriteCount
            retryDiscard(card(first))
            assertEquals(attempts, disk.startWriteCount)
            assertEquals(listOf(untouched), unfinishedRuns)
            assertEquals(untouched.saved, stored()[second])
        }
    }

    @Test fun continuingAnUnconfirmedDiscardRechecksBeforeShowingAStalePosition() {
        for (committed in listOf(true, false)) {
            with(simulated()) {
                startRoutine(first)
                done()
                confirmPause()
                disk.readFailuresAfterCommit = 3
                disk.applyCommit = committed
                discard(first)
                val unverified = card(first)
                assertTrue(requireNotNull(unverified.discard).uncertain)
                disk.readFailuresAfterCommit = 0
                disk.applyCommit = true
                continueRoutine(unverified)
                if (committed) {
                    assertEquals(AppScreen.Home, screen)
                    assertTrue(unfinishedRuns.isEmpty())
                } else {
                    assertEquals(AppScreen.Runner, screen)
                    assertEquals(unverified.session, currentRun?.session)
                    assertNull(currentRun?.discard)
                }
            }
        }
    }

    @Test fun aMissingFileAfterAnErrorDoesNotProveTheOldRunsAreGone() {
        with(testState(f.open(), BundledRoutineRepository(f.examples))) {
            openHomeWithPausedSession(first, 3)
            val old = card(first)
            val original = f.file.readBytes()
            f.file.writeText("{")
            reloadProgress()
            assertTrue(progress.unreadable)
            assertTrue(f.file.delete())
            reloadProgress()
            assertTrue(progress.unreadable)
            assertEquals(old, card(first))
            assertTrue(startChoices.isEmpty())
            assertFalse(f.file.exists())
            f.file.writeBytes(original)
            reloadProgress()
            assertFalse(progress.readProblem)
            assertEquals(old, card(first))
        }
    }

    @Test fun aFailedInitialReadFollowedByAbsenceDoesNotAuthorizeAFreshDocument() {
        val missing = object : AtomicDocumentBackend by disk {
            var present = true
            override fun hasReadableData() = present
            override fun readFully(): ByteArray = throw IOException("Access unavailable")
        }
        with(testState(f.open(missing), BundledRoutineRepository(f.examples))) {
            assertTrue(progress.unreadable)
            missing.present = false
            reloadProgress()
            assertTrue(progress.unreadable)
            assertTrue(startChoices.isEmpty())
            assertEquals(0, disk.startWriteCount)
        }
    }

    @Test fun aReadErrorBetweenPreviewAndStartDoesNotClaimAnUncertainWrite() {
        with(simulated()) {
            openRoutine(first)
            AtomicDocumentIo(disk).replace(byteArrayOf(123))
            val attempts = disk.startWriteCount
            startRoutine(first)
            assertEquals(AppScreen.Home, screen)
            assertTrue(progress.unreadable)
            assertNull(dialog)
            assertEquals(attempts, disk.startWriteCount)
            assertTrue(temporaryChoices.any { it.id == first })
        }
    }

    @Test fun staleDiscardRetryCannotRemoveANewerRevisionOrRepeat() {
        for (repeat in listOf(false, true)) {
            with(simulated()) {
                startRoutine(first)
                confirmPause()
                disk.failSync = true
                discard(first)
                val stale = card(first)
                disk.failSync = false
                val other = simulated()
                if (repeat) {
                    other.discard(first)
                    other.startRoutine(first)
                } else {
                    other.continueRoutine(other.card(first))
                    other.skip()
                }
                val newer = stored()
                retryDiscard(stale)
                assertEquals(newer, stored())
                assertEquals(newer[first], card(first).saved)
                assertNull(card(first).discard)
                discard(first)
            }
        }
    }

    @Test fun failedFinishStaysFinishedForThisVisitAndRepeatRestartsAtStepOne() {
        with(simulated()) {
            startRoutine(second)
            confirmPause()
            val untouched = card(second)
            startRoutine(first)
            repeat(f.first.steps.size - 1) { done() }
            val old = card(first)
            disk.failSync = true
            skip()
            assertEquals(AppScreen.Complete(first), screen)
            assertTrue(progress.finishUnconfirmed(first))
            completeToHome()
            reloadProgress()
            assertEquals(listOf(untouched), unfinishedRuns)
            assertEquals(old, simulated().card(first))
            disk.failSync = false
            startRoutine(first)
            assertNotEquals(old.id, currentRun?.id)
            assertEquals(f.first.steps.first().id, currentRun?.session?.currentStepId)
            assertTrue(requireNotNull(currentRun).session.statuses.isEmpty())
            assertEquals(untouched.saved, stored()[second])
        }
    }

    @Test fun temporaryRunsNeverTouchTheUnreadableDocumentAndStaySeparateAfterRecovery() {
        with(simulated()) {
            openHomeWithPausedSession(first, 4)
            openHomeWithPausedSession(second, 2)
        }
        val original = stored()
        val bytes = disk.committedBytes()
        val attempts = disk.startWriteCount
        var inaccessible = true
        val backend = object : AtomicDocumentBackend by disk {
            override fun readFully(): ByteArray {
                if (inaccessible) throw IOException("Access unavailable")
                return disk.readFully()
            }
        }
        f.examples.selectedLanguage = "fi"
        val state = testState(f.open(backend), BundledRoutineRepository(f.examples))
        with(state) {
            assertTrue(progress.unreadable)
            assertTrue(startChoices.isEmpty())
            updateAllowRoutineEditing(false)
            chooseTemporaryRoutine()
            assertEquals(AppScreen.ChooseTemporary, screen)
            previewTemporary(first)
            leaveStart()
            assertEquals(AppScreen.ChooseTemporary, screen)
            for (id in listOf(first, second)) {
                if (screen == AppScreen.Home) chooseTemporaryRoutine()
                previewTemporary(id)
                startTemporary(id)
                assertTrue(requireNotNull(currentRun).withoutSaving)
                assertEquals("fi", currentRun?.session?.bundledContentLanguage)
                assertTrue(requireNotNull(currentRun).session.statuses.isEmpty())
                skip()
                requestPause()
                confirmPause()
                assertFalse(temporaryChoices.any { it.id == id })
            }
            val temporary = unfinishedRuns
            repeat(2) { reloadProgress() }
            assertTrue(progress.unreadable)
            assertEquals(temporary, unfinishedRuns)
            assertEquals(attempts, disk.startWriteCount)
            inaccessible = false
            reloadProgress()
            assertFalse(progress.readProblem)
            assertEquals(temporary, unfinishedRuns)
            assertEquals(f.examples.finnish.first(), routine(first))
            discard(first)
            assertEquals(original.getValue(first), card(first).saved)
            assertEquals(f.first, routine(first))
            assertTrue(card(second).withoutSaving)
            continueRoutine(card(second))
            repeat(f.second.steps.size - 1) { done() }
            assertEquals(AppScreen.Complete(second), screen)
            assertEquals(f.examples.finnish[1], routine(second))
            assertFalse(showFinishWarning)
            runAgain(second)
            assertEquals(AppScreen.Complete(second), screen)
            completeToHome()
            assertEquals(f.second, routine(second))
            assertEquals(original.getValue(second), card(second).saved)
            assertEquals(attempts, disk.startWriteCount)
            assertArrayEquals(bytes, disk.committedBytes())
        }
    }

    @Test fun permanentlyDamagedDataStillAllowsTemporaryCompletionAndAnotherTemporaryStart() {
        val damaged = byteArrayOf(123)
        val broken = RecordingAtomicDocumentBackend(damaged)
        with(testState(f.open(broken), BundledRoutineRepository(f.examples))) {
            chooseTemporaryRoutine()
            previewTemporary(first)
            startTemporary(first)
            repeat(f.first.steps.size) { done() }
            assertEquals(AppScreen.Complete(first), screen)
            runAgain(first)
            assertEquals(AppScreen.RoutineStart(first, temporary = true), screen)
            startTemporary(first)
            assertTrue(requireNotNull(currentRun).withoutSaving)
            assertTrue(requireNotNull(currentRun).session.statuses.isEmpty())
            confirmPause()
            discard(first)
            assertTrue(unfinishedRuns.isEmpty())
            assertTrue(progress.unreadable)
            assertEquals(0, broken.startWriteCount)
            assertArrayEquals(damaged, broken.committedBytes())
        }
    }

    @Test fun uncertaintyDoesNotBecomeADefiniteFailureWhenAnIdenticalRetryStillCannotRead() {
        with(simulated()) {
            disk.readFailuresAfterCommit = 5
            startRoutine(first)
            val notice = dialog as AppDialog.StartFailed
            retryStart(notice)
            val secondNotice = dialog as AppDialog.StartFailed
            assertTrue(secondNotice.uncertain)
            assertEquals(notice.token, secondNotice.token)
            startWithoutSaving(secondNotice)
            assertNull(currentRun)
            dismissDialog()
            assertTrue(progress.unreadable)
            assertEquals(1, disk.startWriteCount)
            reloadProgress()
            assertFalse(progress.unreadable)
            assertEquals(notice.token, card(first).id)
        }
    }

    @Test fun aSecondTapCannotAdvanceBeforeTheInitialOrPreviousWriteReturns() {
        val queue = ArrayDeque<suspend () -> Unit>()
        val state = VisualRoutinesState(f.open(disk), BundledRoutineRepository(f.examples)) { queue.add(it) }
        fun complete() { runBlocking { queue.removeFirst().invoke() } }
        assertFalse(state.progressReady)
        complete()
        state.openRoutine(first)
        state.startRoutine(first)
        state.startRoutine(first)
        assertEquals(1, queue.size)
        assertNull(state.currentRun)
        assertEquals(AppScreen.RoutineStart(first), state.screen)
        complete()
        state.done()
        state.done()
        state.requestPause()
        assertEquals(1, queue.size)
        complete()
        assertEquals(AppDialog.Pause, state.dialog)
        assertEquals(f.first.steps[1].id, state.currentRun?.session?.currentStepId)
        assertEquals(2L, stored().getValue(first).revision)
        assertTrue(queue.isEmpty())
    }

    @Test fun unreadableProgressBlocksReplacementUntilAnExplicitReadSucceeds() {
        val prior = simulated().apply { startRoutine(first) }.card(first)
        val damaged = byteArrayOf(123)
        val broken = RecordingAtomicDocumentBackend(damaged)
        val state = testState(f.open(broken), BundledRoutineRepository(f.examples))
        assertTrue(state.progress.readProblem)
        assertTrue(state.startChoices.isEmpty())
        state.startRoutine(first)
        assertNull(state.currentRun)
        assertEquals(0, broken.startWriteCount)
        assertArrayEquals(damaged, broken.committedBytes())
        AtomicDocumentIo(broken).replace(requireNotNull(disk.committedBytes()))
        state.reloadProgress()
        assertFalse(state.progress.readProblem)
        assertEquals(prior, state.card(first))
    }
}
