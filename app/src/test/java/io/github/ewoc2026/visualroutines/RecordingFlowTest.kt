package io.github.ewoc2026.visualroutines

import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A relaunch allocates new app state, progress and history owners over the same private files. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecordingFlowTest {
    private val app = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val f = ProgressFixture()
    private val clock = TestHistoryClock()
    private val one = personal(1)
    private val many = personal(3)
    private val file = File(app.filesDir, "history.json")
    private val settings = File(app.filesDir, "recording.json")
    private val store get() = HistoryStore(app.filesDir, clock)
    private fun personal(count: Int): String {
        val id = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(id, "Routine $count", (1..count).map { RoutineStepContent("Step $it") })
        return id
    }

    private fun fresh(
        history: HistoryStore = store,
        progress: RunStorage = f.open(content = app.bundledRoutineContent),
    ) = VisualRoutinesState(progress, app.routineRepository, SharedPreferencesSettingsStore(app), history) {
        runBlocking { it() }
    }

    private fun enable(id: String) = runBlocking { assertTrue(store.enable(id, 90)) }
    private fun history() = runBlocking { requireNotNull(store.load()) }
    private fun recorded() = requireNotNull(history().history).recorded
    private fun VisualRoutinesState.answer(yes: Boolean) = answerRecording(dialog as AppDialog.Record, yes)
    private fun VisualRoutinesState.result() = (recordingFinish as RecordingFinish.Attempt).result
    private fun VisualRoutinesState.recheckSettings() = resolveRecording(recordingFinish as RecordingFinish.Unavailable)

    private fun withUnreadableSettings(action: () -> Unit) {
        val original = settings.readBytes()
        val dates = file.readBytes()
        try {
            settings.writeText("damaged")
            action()
            assertEquals("damaged", settings.readText())
            assertArrayEquals(dates, file.readBytes())
        } finally {
            settings.writeBytes(original)
        }
    }

    @Test @Config(sdk = [23, 35])
    fun recoveredSettingsRecordTheOriginalFinishOnceAcrossMidnightAndIgnoreStaleRetries() {
        enable(one)
        with(fresh()) {
            startRoutine(one)
            val id = currentRun!!.id.toString()
            val original = app.savedRuns()
            withUnreadableSettings {
                done()
                val first = recordingFinish as RecordingFinish.Unavailable
                assertEquals(AppScreen.Complete(one), screen)
                assertNull(dialog)
                runAgain(one)
                assertSame(first, recordingFinish)
                recheckSettings()
                assertNotSame(first, recordingFinish)
                val latest = recordingFinish
                resolveRecording(first)
                assertSame(latest, recordingFinish)
                assertEquals(original, app.savedRuns())
            }
            clock.on("2024-02-01")
            val retry = recordingFinish as RecordingFinish.Unavailable
            recheckSettings()
            resolveRecording(retry)
            assertEquals(RecordingResult.Recorded, result())
            assertEquals(Completion(id, one, HistoryDay.of(2024, 1, 31)), recorded().single())
        }
        assertTrue(fresh().unfinishedRuns.isEmpty())
        assertTrue(history().recording.staged.isEmpty())
        assertEquals(1, recorded().size)
    }

    @Test fun recoveredSkippedStepsKeepTheNormalChoiceBackAndCorrection() {
        enable(many)
        with(fresh()) {
            updateAllowRoutineEditing(false)
            startRoutine(many)
            val id = currentRun!!.id
            skip()
            done()
            withUnreadableSettings { done() }
            recheckSettings()
            assertEquals(AppScreen.Runner, screen)
            val question = dialog as AppDialog.Record
            assertEquals(id, question.runId)
            assertTrue(recorded().isEmpty())
            assertTrue(app.savedRuns().getValue(many).session.awaitingRecordingChoice)
            dismissDialog()
            assertEquals(3, currentRun!!.session.statuses.size)
            previous()
            previous()
            done()
            done()
            done()
            assertNull(dialog)
            assertEquals(id.toString(), recorded().single().id)
        }
    }

    @Test fun recoveredFinalSkipWaitsForAnExplicitAnswerAndUsesItsDay() {
        enable(one)
        with(fresh()) {
            startRoutine(one)
            withUnreadableSettings { skip() }
            recheckSettings()
            assertTrue(dialog is AppDialog.Record)
            answer(false)
            assertEquals(RecordingFinish.Declined, recordingFinish)
            assertTrue(recorded().isEmpty())
            runAgain(one)
            val id = currentRun!!.id.toString()
            withUnreadableSettings { skip() }
            recheckSettings()
            clock.on("2024-02-01")
            answer(true)
            assertEquals(Completion(id, one, clock.today()), recorded().single())
        }
    }

    @Test fun recheckUsesTheActualPolicyAndRespectsAnExpiredAutomaticFinish() {
        enable(one)
        with(fresh()) {
            startRoutine(one)
            runBlocking { assertTrue(store.pause(one)) }
            withUnreadableSettings { skip() }
            recheckSettings()
            assertEquals(RecordingFinish.Off, recordingFinish)
            assertNull(dialog)
            enable(one)
            runAgain(one)
            withUnreadableSettings { done() }
            clock.on("2024-05-01")
            recheckSettings()
            assertEquals(RecordingResult.Expired, result())
            assertTrue(recorded().isEmpty())
            assertTrue(history().recording.staged.isEmpty())
        }
    }

    @Test fun leavingAfterAReadFailureRetiresOnlyThatRunAndDropsTheRetry() {
        enable(one)
        with(fresh()) {
            startRoutine(many)
            skip()
            confirmPause()
            val other = app.savedRuns()
            startRoutine(one)
            withUnreadableSettings { done() }
            val retry = recordingFinish as RecordingFinish.Unavailable
            backFromFinish()
            assertEquals(AppDialog.LeaveFinish, dialog)
            resolveRecording(retry)
            assertSame(retry, recordingFinish)
            completeToHome()
            assertEquals(AppScreen.Home, screen)
            assertNull(recordingFinish)
            assertNull(pendingNotice)
            resolveRecording(retry)
            assertEquals(other, app.savedRuns())
        }
        assertEquals(many, fresh().unfinishedRuns.single().routineId)
        assertTrue(recorded().isEmpty())
        assertTrue(history().recording.staged.isEmpty())
    }

    @Test fun unreadableSettingsNeverOfferRecoveryForAnExplicitlyUnsavedRun() {
        enable(one)
        val disk = RecordingAtomicDocumentBackend().apply { failSync = true }
        with(fresh(progress = f.open(disk))) {
            startRoutine(one)
            startWithoutSaving(dialog as AppDialog.StartFailed)
            withUnreadableSettings { skip() }
            assertEquals(RecordingFinish.Unsaved, recordingFinish)
            backFromFinish()
            assertEquals(AppScreen.Home, screen)
            assertTrue(recorded().isEmpty())
        }
    }

    @Test fun aColdStartAfterAnInterruptedReadKeepsOnlyThePreviouslySavedStep() {
        enable(many)
        with(fresh()) {
            startRoutine(many)
            done()
            done()
            val saved = currentRun!!.session
            withUnreadableSettings { done() }
            val restarted = fresh()
            assertNull(restarted.recordingFinish)
            assertEquals(saved, restarted.unfinishedRuns.single().session)
            assertTrue(history().recording.staged.isEmpty())
            assertTrue(recorded().isEmpty())
        }
    }

    @Test fun confirmingAnExitStillWarnsWhenTheOldResumePointCannotBeRemoved() {
        enable(one)
        val disk = RecordingAtomicDocumentBackend()
        with(fresh(progress = f.open(disk))) {
            startRoutine(one)
            withUnreadableSettings {
                done()
                disk.failSync = true
                backFromFinish()
                completeToHome()
            }
            assertEquals(AppScreen.Complete(one), screen)
            assertNull(dialog)
            assertTrue(showFinishWarning)
            assertEquals(RecordingFinish.Declined, recordingFinish)
            backFromFinish()
            assertEquals(AppScreen.Home, screen)
            assertTrue(recorded().isEmpty())
        }
    }

    private fun VisualRoutinesState.visit(): RoutineHistoryState {
        openRoutine(one)
        openHistory()
        return (screen as AppScreen.History).view
    }

    @Test @Config(sdk = [23, 35])
    fun historyControlsPersistTheChoiceAndCountsWithoutRetroactivelyRecordingPausedRuns() {
        val first = fresh()
        with(first.visit()) {
            choosePeriod()
            assertEquals(90, (page as HistoryPage.Picker).days)
            select(null)
            savePeriod(page as HistoryPage.Picker)
            back()
        }
        first.startRoutine(one)
        first.done()
        val second = fresh()
        with(second.visit()) {
            assertNull(records!!.suggestedDays)
            assertEquals(HistoryCounts(1, 0), records!!.counts(clock.today()))
            pause()
            assertTrue((page as HistoryPage.Confirm).justPaused)
        }
        val third = fresh()
        with(third.visit()) {
            assertFalse(records!!.enabled)
            assertEquals(1, records!!.recorded.size)
            back()
        }
        third.startRoutine(one)
        third.done()
        val fourth = fresh()
        with(fourth.visit()) {
            assertEquals(1, records!!.recorded.size)
            choosePeriod()
            assertNull((page as HistoryPage.Picker).days)
            select(30)
            savePeriod(page as HistoryPage.Picker)
            assertTrue(records!!.enabled)
            pause()
            confirm(page as HistoryPage.Confirm)
        }
        with(fresh().visit()) {
            assertFalse(records!!.enabled)
            assertTrue(records!!.recorded.isEmpty())
            choosePeriod()
            assertEquals(30, (page as HistoryPage.Picker).days)
        }
    }

    @Test fun anUnreadableHistoryDoesNotOfferMutationsOrReportAnEmptyList() {
        enable(one)
        val original = file.readBytes()
        file.writeText("damaged")
        val view = fresh().visit()
        assertNull(view.records)
        view.requestDeletion()
        view.choosePeriod()
        view.pause()
        assertTrue(view.page is HistoryPage.Overview)
        assertEquals("damaged", file.readText())
        file.writeBytes(original)
        view.refresh()
        assertTrue(view.records!!.enabled)
    }

    @Test @Config(sdk = [23, 35])
    fun productionViewModelFinishesOnceAndANewOwnerFindsOnlyTheRecordedEntry() {
        fun create() = VisualRoutinesViewModel.Factory(app).create(VisualRoutinesViewModel::class.java)
            .state.awaitProgress()
        runBlocking { assertTrue(app.historyStore.enable(one, 90)) }
        val state = create()
        with(state) {
            if (screen == AppScreen.ErrorLogIntroduction) completeErrorLogIntroduction(false)
            openRoutine(one)
            startRoutine(one)
            awaitProgress()
            val id = currentRun!!.id.toString()
            done()
            done()
            awaitProgress()
            assertEquals(AppScreen.Complete(one), screen)
            assertEquals(RecordingResult.Recorded, result())
            assertEquals(id, recorded().single().id)
        }
        assertTrue(create().unfinishedRuns.isEmpty())
        assertEquals(1, recorded().size)
        assertTrue(history().recording.staged.isEmpty())
    }

    @Test @Config(sdk = [23, 35])
    fun aFreshInstallIsOffAndTheSettingAtFinishWinsWithoutRetroactiveEntries() {
        with(fresh()) {
            startRoutine(one)
            skip()
            assertEquals(AppScreen.Complete(one), screen)
            assertNull(dialog)
            assertEquals(RecordingFinish.Off, recordingFinish)
            assertFalse(settings.exists())
            assertFalse(file.exists())
            runAgain(one)
            enable(one)
            done()
            assertEquals(RecordingResult.Recorded, result())
            val before = file.readBytes()
            runAgain(one)
            runBlocking { assertTrue(store.pause(one)) }
            skip()
            assertEquals(AppScreen.Complete(one), screen)
            assertNull(dialog)
            assertArrayEquals(before, file.readBytes())
            completeToHome()
            enable(one)
            startRoutine(many)
            repeat(3) { skip() }
            assertEquals(AppScreen.Complete(many), screen)
            assertArrayEquals(before, file.readBytes())
        }
        assertTrue(fresh().unfinishedRuns.isEmpty())
        assertEquals(1, recorded().size)
    }

    @Test fun workedExampleAfterRelaunchIncludesRealRepeatsButOpeningFinishAddsNothing() {
        enable(one)
        with(fresh()) {
            startRoutine(one)
            done()
            val first = recorded().single()
            assertEquals(HistoryDay.of(2024, 1, 31), first.date)
            done()
            skip()
            openComplete(one)
            assertEquals(listOf(first), recorded())
            runAgain(one)
            clock.on("2024-02-01")
            done()
            runAgain(one)
            skip()
            answer(true)
            runAgain(one)
            clock.on("2024-02-02")
            done()
            assertEquals(4, recorded().distinctBy { it.id }.size)
        }
        assertTrue(fresh().unfinishedRuns.isEmpty())
        val runs = requireNotNull(history().routine(one))
        fun february() = runs.month(2024, 2, clock.today())
        assertEquals(1, runs.month(2024, 1, clock.today()).total)
        assertEquals(3, february().total)
        assertEquals(2, february().byDate[HistoryDay.of(2024, 2, 1)])
        assertEquals(3, february().consecutiveDays)
        clock.on("2024-02-03")
        assertEquals(3, february().consecutiveDays)
        clock.on("2024-02-04")
        assertEquals(0, february().consecutiveDays)
        assertEquals(HistoryDay.of(2024, 2, 2), february().lastRecorded)
    }

    @Test fun finalSkipAndBothChoicesSurviveRestartWithoutEditingOrDuplicateAnswers() {
        enable(one)
        with(fresh()) {
            updateAllowRoutineEditing(false)
            startRoutine(one)
            skip()
            assertTrue(dialog is AppDialog.Record)
            assertTrue(recorded().isEmpty())
        }
        val run = app.savedRuns().getValue(one)
        assertTrue(run.session.awaitingRecordingChoice)
        assertEquals(StepStatus.SKIPPED, run.session.statuses.values.single())
        with(fresh()) {
            assertFalse(homeSettings.allowRoutineEditing)
            assertEquals(AppScreen.Home, screen)
            continueRoutine()
            assertTrue(dialog is AppDialog.Record)
            val old = dialog as AppDialog.Record
            answer(false)
            answerRecording(old, true)
            assertEquals(RecordingFinish.Declined, recordingFinish)
            assertEquals(AppScreen.Complete(one), screen)
            assertTrue(recorded().isEmpty())
        }
        with(fresh()) {
            assertTrue(unfinishedRuns.isEmpty())
            startRoutine(one)
            skip()
            val current = dialog as AppDialog.Record
            answer(true)
            answerRecording(current, true)
            assertEquals(current.runId.toString(), recorded().single().id)
            assertNotEquals(run.runId, current.runId)
        }
        assertTrue(fresh().unfinishedRuns.isEmpty())
        assertEquals(1, recorded().size)
    }

    @Test fun backPreservesAllMarksAndOnlyTheFinalMarksDecideWhetherToAsk() {
        enable(many)
        with(fresh()) {
            startRoutine(many)
            skip()
            done()
            done()
            val first = dialog as AppDialog.Record
            dismissDialog()
            assertNull(dialog)
            val saved = app.savedRuns().getValue(many)
            assertFalse(saved.session.awaitingRecordingChoice)
            assertEquals(saved.session, currentRun?.session)
            assertEquals(3, saved.session.statuses.size)
            assertTrue(recorded().isEmpty())
            previous()
            previous()
            done()
            done()
            skip()
            answerRecording(first, true)
            assertTrue(dialog is AppDialog.Record)
            dismissDialog()
            done()
            assertEquals(RecordingResult.Recorded, result())
            assertEquals(first.runId.toString(), recorded().single().id)
        }
    }

    @Test fun pausedRunUsesTheNewSettingAndTheChoiceEndsTheRunOnTheDayItIsAnswered() {
        with(fresh()) {
            startRoutine(many)
            skip()
            requestPause()
            confirmPause()
        }
        enable(many)
        with(fresh()) {
            continueRoutine()
            done()
            done()
            assertTrue(dialog is AppDialog.Record)
        }
        clock.on("2024-02-01")
        with(fresh()) {
            continueRoutine()
            answer(true)
            assertEquals(clock.today(), recorded().single().date)
        }
    }

    @Test fun migratedRunAndOtherPausedRunKeepTheirOwnMarksAndLanguage() {
        f.seedIds()
        enable(f.first.id)
        with(fresh()) {
            assertEquals(f.marked(f.first), unfinishedRuns.single().session)
            startRoutine(many)
            skip()
            done()
            requestPause()
            confirmPause()
        }
        val before = app.savedRuns()
        with(fresh()) {
            continueRoutine(unfinishedRuns.single { it.routineId == f.first.id })
            assertEquals("en", currentRun?.session?.bundledContentLanguage)
            repeat(f.first.steps.size - 1) { done() }
            assertEquals(RecordingResult.Recorded, result())
            assertEquals(before.getValue(f.first.id).runId.toString(), recorded().single().id)
        }
        assertEquals(before - f.first.id, app.savedRuns())
        assertEquals(before.getValue(many).session, fresh().unfinishedRuns.single().session)
    }

    @Test fun aRunExplicitlyStartedWithoutSavingNeverRecordsEvenAfterStorageRecovers() {
        enable(one)
        val disk = RecordingAtomicDocumentBackend().apply { failSync = true }
        with(fresh(progress = f.open(disk))) {
            startRoutine(one)
            startWithoutSaving(dialog as AppDialog.StartFailed)
            disk.failSync = false
            skip()
            assertEquals(RecordingFinish.Unsaved, recordingFinish)
            assertTrue(recorded().isEmpty())
            assertTrue(history().recording.staged.isEmpty())
            runAgain(one)
            done()
            assertEquals(RecordingResult.Recorded, result())
        }
    }

    @Test fun interruptionAfterRecordingBeforeRemovalReconcilesOnlyThatRunAcrossMidnight() {
        enable(one)
        with(fresh()) {
            startRoutine(many)
            skip()
            done()
            requestPause()
            confirmPause()
            startRoutine(one)
            skip()
        }
        val before = app.savedRuns()
        val actual = f.open(content = app.bundledRoutineContent)
        val interrupt = object : RunStorage by actual {
            override suspend fun remove(catalog: RoutineCatalog, expected: SavedRun): ProgressResult {
                throw InterruptedException("Process stopped before progress removal")
            }
        }
        clock.instant = Instant.parse("2024-01-31T23:59:59Z")
        with(fresh(progress = interrupt)) {
            continueRoutine(unfinishedRuns.single { it.routineId == one })
            assertThrows(InterruptedException::class.java) { answer(true) }
        }
        val entry = recorded().single()
        assertEquals(before.getValue(one).runId.toString(), entry.id)
        assertEquals(entry, history().recording.staged.single())
        assertEquals(before, app.savedRuns())
        clock.instant = clock.instant.plusSeconds(2)
        with(fresh()) {
            assertEquals(before.getValue(many).session, unfinishedRuns.single().session)
            assertEquals(before - one, app.savedRuns())
            assertTrue(history().recording.staged.isEmpty())
            assertEquals(RecordingResult.Recorded, runBlocking { store.retry(entry) })
            assertEquals(HistoryDay.of(2024, 1, 31), recorded().single().date)
            startRoutine(one)
            done()
            assertEquals(listOf(entry.date, clock.today()), recorded().map { it.date })
        }
        assertEquals(before - one, app.savedRuns())
    }

    @Test fun aFailedCleanupCannotResurrectAnEndedRunOrRemoveALaterRepeat() {
        enable(one)
        val disk = RecordingAtomicDocumentBackend()
        with(fresh(progress = f.open(disk))) {
            startRoutine(one)
            disk.failSync = true
            done()
            assertTrue(showFinishWarning)
            assertEquals(RecordingResult.Recorded, result())
        }
        val first = recorded().single()
        assertEquals(first, history().recording.staged.single())
        with(fresh(progress = f.open(disk))) {
            assertTrue(unfinishedRuns.isEmpty())
            disk.failSync = false
            startRoutine(one)
            assertNotEquals(first.id, currentRun!!.id.toString())
        }
        with(fresh(progress = f.open(disk))) {
            assertEquals(one, unfinishedRuns.single().routineId)
            assertTrue(history().recording.staged.isEmpty())
            assertEquals(RecordingResult.Recorded, runBlocking { store.retry(first) })
            continueRoutine()
            done()
            assertEquals(2, recorded().size)
        }
    }

    @Test @Config(sdk = [23, 35])
    fun retryingTheSettingsReadRetiresOnlyTheCompletedRun() {
        enable(one)
        val disk = RecordingAtomicDocumentBackend()
        fun reopen(history: HistoryStore = store) =
            fresh(history, f.open(disk, content = app.bundledRoutineContent))
        val first = reopen()
        val other = with(first) {
            startRoutine(many)
            skip()
            requestPause()
            confirmPause()
            unfinishedRuns.single()
        }
        first.startRoutine(one)
        disk.failSync = true
        first.done()
        assertTrue(first.showFinishWarning)
        val entry = recorded().single()
        assertEquals(entry, history().recording.staged.single())

        disk.failSync = false
        clock.on("2024-02-01")
        var blocked = true
        val source = AndroidXAtomicDocumentBackend(settings)
        val interrupted = object : AtomicDocumentBackend by source {
            override fun readFully(): ByteArray {
                if (blocked) throw java.io.IOException("Recording settings unavailable")
                return source.readFully()
            }
        }
        val home = reopen(HistoryStore(AtomicDocumentIo(interrupted), AtomicDocumentIo(file), clock))
        assertTrue(home.progress.historyUnavailable)
        blocked = false
        home.reloadProgress()
        assertFalse(home.progress.historyUnavailable)
        assertEquals(listOf(other), home.unfinishedRuns)
        assertEquals(listOf(other), reopen().unfinishedRuns)
        assertEquals(listOf(entry), recorded())
        assertTrue(history().recording.staged.isEmpty())
    }

    @Test fun deletionMustNotUncoverAFinishedRunWhoseResumePointCouldNotBeRemoved() {
        enable(one)
        val disk = RecordingAtomicDocumentBackend()
        fun reopen() = fresh(progress = f.open(disk))
        with(reopen()) {
            startRoutine(one)
            disk.failSync = true
            done()
            assertTrue(showFinishWarning)
        }
        val view = reopen().visit()
        view.requestDeletion()
        view.confirm(view.page as HistoryPage.Confirm)
        val failure = view.page as HistoryPage.Problem
        assertFalse(failure.uncertain)
        assertEquals(recorded(), history().recording.staged)
        assertEquals(1, recorded().size)
        assertTrue(reopen().unfinishedRuns.isEmpty())
        disk.failSync = false
        view.resolve(failure)
        assertTrue(recorded().isEmpty())
        assertTrue(history().recording.staged.isEmpty())
        assertTrue(reopen().unfinishedRuns.isEmpty())
    }

    @Test @Config(sdk = [23, 35])
    fun realPrivateFilesSurvivePendingFinishHomeRestartRetryAndAnotherRestart() {
        enable(one)
        val failing = object : AtomicDocumentBackend by AndroidXAtomicDocumentBackend(file) {
            override fun startWrite(): AtomicDocumentPendingWrite = throw java.io.IOException("No history write")
        }
        val blocked = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(failing), clock)
        with(fresh(history = blocked)) {
            startRoutine(one)
            done()
            assertEquals(RecordingResult.Pending, result())
            completeToHome()
        }
        val original = history().pending(clock.today())!!.single()
        val before = settings.readBytes()
        val dates = file.readBytes()
        clock.on("2024-02-01")
        val view = fresh().apply { updateAllowRoutineEditing(false) }.pendingVisit()
        assertArrayEquals(before, settings.readBytes())
        assertArrayEquals(dates, file.readBytes())
        view.start(view.page)
        assertEquals(listOf(original), recorded())
        assertEquals(HistoryDay.of(2024, 1, 31), original.date)
        assertTrue(history().recording.staged.isEmpty())
        val next = fresh()
        next.openPending()
        assertEquals(AppScreen.Home, next.screen)
        assertTrue(next.unfinishedRuns.isEmpty())
    }

    @Test fun pendingDeletionCannotUncoverAnEndedRunWhenProgressCleanupFailed() {
        val pending = PendingFixture(listOf(0))
        val disk = RecordingAtomicDocumentBackend()
        fun reopen() = pending.fresh(progress = f.open(disk, content = BundledRoutineRepository(pending.routines).bundledContent))
        pending.reject = setOf(1)
        with(reopen()) {
            startRoutine("r0")
            disk.failSync = true
            done()
            assertTrue(showFinishWarning)
        }
        val view = reopen().pendingVisit()
        view.requestDeletion(view.page)
        view.delete(view.page)
        assertTrue(view.page is PendingPage.DeleteFailed)
        assertEquals(1, pending.waiting().size)
        assertTrue(reopen().unfinishedRuns.isEmpty())
        disk.failSync = false
        view.delete(view.page)
        assertTrue(pending.waiting().isEmpty())
        assertTrue(reopen().unfinishedRuns.isEmpty())
    }

    @Test fun losingTheFinishScreenBeforePreservationLeavesNoPendingOrRecordedEntry() {
        enable(one)
        val before = settings.readBytes()
        val blocked = object : AtomicDocumentBackend by AndroidXAtomicDocumentBackend(settings) {
            override fun startWrite(): AtomicDocumentPendingWrite = throw java.io.IOException("No receipt write")
        }
        with(fresh(HistoryStore(AtomicDocumentIo(blocked), AtomicDocumentIo(file), clock))) {
            startRoutine(one)
            done()
            val attempt = recordingFinish as RecordingFinish.Attempt
            assertEquals(RecordingResult.NotSaved, attempt.result)
            assertTrue(attempt.atRisk)
            backFromFinish()
            assertEquals(AppDialog.LeaveFinish, dialog)
            assertNull(pendingNotice)
        }

        val reopened = fresh()
        assertTrue(reopened.unfinishedRuns.isEmpty())
        assertNull(reopened.recordingFinish)
        assertArrayEquals(before, settings.readBytes())
        assertTrue(history().pending(clock.today())!!.isEmpty())
        assertTrue(recorded().isEmpty())
    }

    @Test fun restartResolvesAnUnknownRecordingAndFailedProgressRemovalWithoutCountingTwice() {
        for (committed in listOf(false, true)) {
            val data = PendingFixture(listOf(0, 0))
            val disk = RecordingAtomicDocumentBackend()
            val content = BundledRoutineRepository(data.routines).bundledContent
            fun reopen() = data.fresh(editable = false, progress = f.open(disk, content = content))

            val state = reopen()
            state.startRoutine("r1")
            state.requestPause()
            state.confirmPause()
            val other = state.unfinishedRuns.single()
            state.startRoutine("r0")
            val entry = Completion(requireNotNull(state.currentRun).id.toString(), "r0", data.clock.today())
            disk.failSync = true
            data.dates.applyCommit = committed
            data.dates.readFailuresAfterCommit = 3
            state.done()
            assertTrue(state.showFinishWarning)
            val attempt = state.recordingFinish as RecordingFinish.Attempt
            assertEquals(RecordingResult.Uncertain, attempt.result)
            assertTrue(attempt.preserved)

            disk.failSync = false
            data.dates.applyCommit = true
            data.dates.readFailuresAfterCommit = 0
            data.clock.on("2024-02-01")
            val writes = data.dates.startWriteCount
            val restarted = reopen()
            assertEquals(listOf(other), restarted.unfinishedRuns)
            assertEquals(writes, data.dates.startWriteCount)
            if (committed) {
                assertEquals(listOf(entry), data.recorded())
                assertTrue(data.waiting().isEmpty())
            } else {
                assertTrue(data.recorded().isEmpty())
                assertEquals(listOf(entry), data.waiting())
                val retry = restarted.pendingVisit()
                retry.start(retry.page)
            }
            assertEquals(listOf(other), reopen().unfinishedRuns)
            assertEquals(listOf(entry), data.recorded())
            assertTrue(data.waiting().isEmpty())
            assertEquals(if (committed) writes else writes + 1, data.dates.startWriteCount)
        }
    }

    @Test fun aRestartAfterStagingDoesNotStartAnotherWriteAndRetryUsesTheOriginalDay() {
        val entries = RecordingAtomicDocumentBackend()
        val policies = RecordingAtomicDocumentBackend()
        fun reopen() = HistoryStore(AtomicDocumentIo(policies), AtomicDocumentIo(entries), clock)
        runBlocking { assertTrue(reopen().enable(one, 90)) }
        val actual = f.open(content = app.bundledRoutineContent)
        val interrupt = object : RunStorage by actual {
            override suspend fun remove(catalog: RoutineCatalog, expected: SavedRun): ProgressResult {
                throw InterruptedException("Process stopped after a failed history write")
            }
        }
        with(fresh(reopen(), interrupt)) {
            startRoutine(one)
            entries.failSync = true
            assertThrows(InterruptedException::class.java) { done() }
        }
        val saved = app.savedRuns().getValue(one)
        entries.failSync = false
        val writes = entries.startWriteCount
        clock.on("2024-02-02")
        val restored = reopen()
        assertTrue(fresh(restored).unfinishedRuns.isEmpty())
        assertTrue(app.savedRuns().isEmpty())
        runBlocking {
            val pending = restored.load()!!.pending(clock.today())!!.single()
            assertEquals(Completion(saved.runId.toString(), one, HistoryDay.of(2024, 1, 31)), pending)
            assertEquals(writes, entries.startWriteCount)
            assertEquals(RecordingResult.Recorded, restored.retry(pending))
            assertEquals(listOf(pending), restored.load()!!.history!!.recorded)
        }
    }

    @Test fun missingOrBrokenHistoryCannotOverwriteTheSourceOrStopUnrelatedProgress() {
        enable(one)
        with(fresh()) {
            startRoutine(one)
            done()
            completeToHome()
            startRoutine(many)
            skip()
        }
        val original = file.readBytes()
        val paused = app.savedRuns().getValue(many)
        assertTrue(file.delete())
        with(fresh()) {
            assertTrue(progress.historyUnavailable)
            assertNull(history().routine(one))
            assertEquals(paused.session, unfinishedRuns.single().session)
            startRoutine(one)
            done()
            assertEquals(RecordingResult.Uncertain, result())
            assertFalse(file.exists())
        }
        val bytes = original.copyOf(original.size / 2)
        file.writeBytes(bytes)
        with(fresh()) {
            assertTrue(progress.historyUnavailable)
            assertEquals(paused.session, unfinishedRuns.single().session)
            continueRoutine()
            done()
            done()
            assertEquals(AppScreen.Complete(many), screen)
            assertArrayEquals(bytes, file.readBytes())
            file.writeBytes(original)
            reloadProgress()
            assertFalse(progress.historyUnavailable)
        }
        val pending = history().pending(clock.today())!!.single()
        assertEquals(RecordingResult.Recorded, runBlocking { store.retry(pending) })
        assertEquals(2, recorded().size)
    }
}
