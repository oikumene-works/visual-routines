package io.github.ewoc2026.visualroutines

import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

/** Reopen the private documents on Tuesday after Monday's progress cleanup was interrupted. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunRecoveryScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private val disk = RecordingAtomicDocumentBackend()
    private val policies = RecordingAtomicDocumentBackend()
    private val dates = RecordingAtomicDocumentBackend()
    private val clock = TestHistoryClock().apply { on("2026-12-14") }
    private val progress = ProgressFixture()
    private lateinit var host: View
    private var failures = 0
    private var failedReads = 0
    private val settings = object : AtomicDocumentBackend by policies {
        override fun readFully(): ByteArray {
            if (failures > 0) {
                failures--
                failedReads++
                throw IOException("Recording settings temporarily unavailable")
            }
            return policies.readFully()
        }
    }

    private fun store() = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(dates), clock)
    private fun snapshot() = runBlocking { requireNotNull(store().load()) }
    private fun fresh() = testState(
        progress.open(disk, content = app.bundledRoutineContent), app.routineRepository,
        InMemorySettingsStore(HomeSettings(allowRoutineEditing = false)), store(),
    )

    private fun prepare() {
        app.routineRepository.createRoutine(id, "Bussille", listOf(RoutineStepContent("Ota avain.")))
        runBlocking { assertTrue(store().enable(id, 90)) }
    }

    private fun finishMonday(pending: Boolean = false): Completion {
        prepare()
        val first = fresh()
        first.startRoutine(id)
        disk.failSync = true
        dates.failSync = pending
        first.done()
        assertTrue(first.showFinishWarning)
        disk.failSync = false
        dates.failSync = false
        return snapshot().recording.staged.single()
    }

    private fun launch(fail: Int): VisualRoutinesState {
        if (Build.VERSION.SDK_INT == 23) {
            // Robolectric 23 omits AndroidX Core's own signature grant for the date receiver.
            shadowOf(app).grantPermissions(app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        }
        clock.on("2026-12-15")
        failures = fail
        val home = fresh()
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent {
            host = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(home)
            }
        }
        return home
    }

    private fun text(resource: Int, vararg args: Any) = compose.onNodeWithText(app.getString(resource, *args))
    private fun retry() = text(R.string.retry_read_routines_action).performScrollTo()
        .assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
    private fun alert(resource: Int) = text(resource).performScrollTo().assertIsDisplayed()
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    private fun writes() = listOf(disk.startWriteCount, policies.startWriteCount, dates.startWriteCount)

    private fun result(name: String, message: String) =
        compose.onNodeWithContentDescription("$name\n$message")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))

    private fun assertResultVisible(message: String) {
        // Scrolling to the result here would hide a stale Home scroll position.
        val bounds = result("Bussille", message).getUnclippedBoundsInRoot()
        val inResult = hasParent(hasContentDescription("Bussille\n$message"))
        compose.onNode(inResult and hasText("Bussille"), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(inResult and hasText(message), useUnmergedTree = true).assertIsDisplayed()
        val viewport = compose.onNodeWithTag("home-routines").getUnclippedBoundsInRoot()
        assertTrue("Result $bounds, viewport $viewport",
            bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
    }

    @Test fun oneAutomaticRetryResolvesTheRunSilently() {
        val original = finishMonday()
        val home = launch(1)
        assertEquals(1, failedReads)
        assertTrue(home.runsToCheck.isEmpty() && home.unfinishedRuns.isEmpty() && home.checkedFinishes.isEmpty())
        text(R.string.finish_check_needed).assertDoesNotExist()
        text(R.string.retry_read_routines_action).assertDoesNotExist()
        compose.onNodeWithText("Bussille").assertHasClickAction().assertIsDisplayed()
        assertEquals(listOf(original), snapshot().history!!.recorded)
    }

    @Test @Config(sdk = [23, 35])
    fun repeatedFailuresProtectTheRunAndManualRecoveryAllowsANewTuesdayCompletion() {
        val original = finishMonday()
        val before = writes()
        val home = launch(4)
        assertEquals(2, failedReads)
        alert(R.string.finish_check_needed)
        text(R.string.history_unavailable).assertDoesNotExist()
        text(R.string.discard_run_action).assertDoesNotExist()
        text(R.string.resume_from_step, 1).assertDoesNotExist()
        val blocked = home.runsToCheck.single()
        compose.runOnIdle {
            home.requestReset(blocked)
            home.continueRoutine(blocked)
            home.startRoutine(id)
        }
        assertNull(home.dialog)
        assertEquals(AppScreen.Home, home.screen)
        assertNull(home.currentRun)
        assertTrue(home.unfinishedRuns.isEmpty())
        assertFalse(home.startChoices.any { it.id == id })
        compose.onNodeWithContentDescription(app.getString(R.string.settings_title)).assertHasClickAction()
        compose.onNodeWithContentDescription(app.getString(R.string.home_history_accessibility_label)).assertHasClickAction()
        compose.onNodeWithText("Liinavaatteiden vaihto").performScrollTo().assertHasClickAction()
        retry()
        val first = alert(R.string.finish_check_failed).fetchSemanticsNode().id
        retry()
        assertNotEquals(first, alert(R.string.finish_check_failed).fetchSemanticsNode().id)
        assertEquals(4, failedReads)
        assertEquals(before, writes())
        retry()
        assertResultVisible("Maanantain suoritus on jo kirjattu. Voit aloittaa uuden suorituksen.")
        assertEquals(listOf(original), snapshot().history!!.recorded)
        assertTrue(snapshot().recording.staged.isEmpty())
        compose.onNode(hasText("Bussille") and hasClickAction()).performScrollTo().performClick()
        text(R.string.start_action).performScrollTo().performClick()
        assertNotEquals(original.id, home.currentRun!!.id.toString())
        compose.onNodeWithText("Tehty").assertIsDisplayed().performClick()
        assertEquals(listOf(original.date, clock.today()), snapshot().history!!.recorded.map { it.date })
    }

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun landscapeRetryRevealsTheNameAndOutcomeAfterScrollingDownToRetry() {
        finishMonday()
        val home = launch(3)
        retry()
        compose.onNodeWithText("Bussille").assertIsDisplayed()
        text(R.string.finish_check_failed).assertIsDisplayed()
        retry()
        assertResultVisible("Maanantain suoritus on jo kirjattu. Voit aloittaa uuden suorituksen.")
        assertNull(home.homeReveal)
    }

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun aPendingCompletionStaysPendingUntilTheUserRecordsIt() {
        val original = finishMonday(pending = true)
        val before = dates.startWriteCount
        launch(2)
        retry()
        assertResultVisible("Maanantain suoritus odottaa kirjaamista. Voit aloittaa uuden suorituksen.")
        text(R.string.history_pending, 1).performScrollTo().performClick()
        text(R.string.pending_completion_date).performScrollTo().assert(hasText("maanantai 14. joulukuuta 2026"))
        assertEquals(listOf(original), snapshot().pending(clock.today()))
        assertEquals(before, dates.startWriteCount)
        compose.onNodeWithText("Yritä kirjata suoritus").performScrollTo().performClick()
        alert(R.string.pending_success_one)
        assertEquals(listOf(original), snapshot().history!!.recorded)
    }

    private fun enableTouchExploration() {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
    }

    private fun assertReaderFocus(home: VisualRoutinesState, run: OpenRun, node: SemanticsNodeInteraction) {
        val target = node.assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            // Robolectric can leave this window unfocused. The request must survive that interval.
            if (!host.hasWindowFocus()) {
                assertEquals(run.routineId, home.homeReveal?.routineId)
                assertEquals(run.id.takeIf { run in home.unfinishedRuns }, home.homeReveal?.pausedRunId)
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
        }
        compose.runOnIdle {
            assertTrue(host.hasWindowFocus())
            assertTrue(host.touchExplorationEnabled())
            assertNull(home.homeReveal)
            val info = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(target))
            assertTrue(info.isVisibleToUser)
            assertTrue(info.isAccessibilityFocused)
        }
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun genuinePauseKeepsItsIdentityAndReceivesAccessibilityFocus() {
        enableTouchExploration()
        prepare()
        val previous = fresh().apply { startRoutine(id) }.currentRun!!
        val home = launch(2)
        val before = writes()
        alert(R.string.finish_check_needed)
        retry()
        assertEquals(previous, home.unfinishedRuns.single())
        assertTrue(home.checkedFinishes.isEmpty())
        val heading = compose.onNodeWithContentDescription("Paused routine, Bussille", substring = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        assertReaderFocus(home, previous, heading)
        text(R.string.discard_run_action).performScrollTo().assertIsDisplayed()
        text(R.string.resume_from_step, 1).performScrollTo().performClick()
        assertEquals(previous, home.currentRun)
        assertEquals(before, writes())
    }

    @Test fun singleRetryKeepsItsShortLabelAndFocusMovesToTheRecordedResult() {
        enableTouchExploration()
        finishMonday()
        val home = launch(2)
        val run = home.runsToCheck.single()
        text(R.string.retry_read_routines_action)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        retry()
        assertReaderFocus(home, run, result("Bussille",
            "Maanantain suoritus on jo kirjattu. Voit aloittaa uuden suorituksen."))
    }

    @Test fun retryNamesBothRoutinesAndFocusesTheSecondResultAfterFailure() {
        checkTwoFinishes("Yritä uudelleen", "Rutiini", selectPending = true)
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun retryNamesBothRoutinesAndFocusesTheFirstResult() {
        checkTwoFinishes("Try again", "Routine", selectPending = false)
    }

    private fun checkTwoFinishes(retry: String, routine: String, selectPending: Boolean) {
        enableTouchExploration()
        prepare()
        val other = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(other, "Kauppaan", listOf(RoutineStepContent("Ota kassi.")))
        runBlocking { assertTrue(store().enable(other, 90)) }
        val first = fresh().apply { startRoutine(id) }.currentRun!!
        val second = fresh().apply { startRoutine(other) }.currentRun!!
        // Both saved positions survived an interrupted finish. Only the first reached history.
        val recorded = Completion(first.id.toString(), id, clock.today())
        runBlocking { assertEquals(RecordingResult.Recorded, store().record(recorded)) }
        clock.on("2026-12-15")
        val pending = Completion(second.id.toString(), other, clock.today())
        runBlocking {
            dates.failSync = true
            assertEquals(RecordingResult.Pending, store().record(pending))
            dates.failSync = false
        }
        val home = launch(if (selectPending) 3 else 2)
        fun namedRetry(name: String) = compose.onNodeWithContentDescription("$retry. $routine $name")
            .assertHasClickAction().assert(hasText(retry))
        val bus = namedRetry("Bussille")
        val shop = namedRetry("Kauppaan")
        if (selectPending) {
            shop.performScrollTo().performClick()
            alert(R.string.finish_check_failed)
        }
        (if (selectPending) shop else bus).performScrollTo().performClick()
        val days = app.resources.getStringArray(R.array.finish_check_weekdays)
        val busResult = result("Bussille", app.getString(R.string.finish_check_recorded, days[1]))
        val shopResult = result("Kauppaan", app.getString(R.string.finish_check_pending, days[2]))
        if (selectPending) assertReaderFocus(home, second, shopResult)
        else assertReaderFocus(home, first, busResult)
        assertEquals(listOf(recorded), snapshot().history!!.recorded)
        assertEquals(listOf(pending), snapshot().pending(clock.today()))
    }

    @Test fun anUnrelatedRunAndSettingsRemainAvailableDuringRepeatedReadFailures() {
        val original = finishMonday()
        val home = launch(10)
        val other = home.startChoices.first().id
        compose.runOnIdle {
            home.openSettings()
            assertEquals(AppScreen.Settings, home.screen)
            home.backHome()
            home.startRoutine(other)
            home.requestPause()
            home.confirmPause()
            home.retryFinishCheck(home.runsToCheck.single())
            assertEquals(other, home.unfinishedRuns.single().routineId)
            assertEquals(id, home.runsToCheck.single().routineId)
            home.continueRoutine()
            assertEquals(other, home.currentRun!!.routineId)
        }
        failures = 0
        assertEquals(listOf(original), snapshot().history!!.recorded)
    }

    @Test fun onlyTheRequestedCardAnnouncesFailureAndRecoveryDistinguishesTheTwoRuns() {
        val original = finishMonday()
        val other = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(other, "Kotiin", listOf(RoutineStepContent("Avaa ovi.")))
        // Keep the old receipt and saved position while starting an unrelated routine.
        failures = 2
        val another = fresh().apply { startRoutine(other) }.currentRun!!
        val home = launch(3)
        val selected = home.runsToCheck.single { it.routineId == id }
        val before = writes()
        compose.onAllNodesWithText(app.getString(R.string.finish_check_needed)).assertCountEquals(2)
        compose.runOnIdle { home.retryFinishCheck(selected) }
        alert(R.string.finish_check_failed)
        text(R.string.finish_check_needed).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        assertEquals(before, writes())
        compose.runOnIdle { home.retryFinishCheck(selected) }
        assertEquals(listOf(CheckedFinish(original, true)), home.checkedFinishes)
        assertEquals(listOf(another), home.unfinishedRuns)
        assertEquals(listOf(original), snapshot().history!!.recorded)
    }

    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun unreadablePolicyCannotHideTheCostOfStartingWithoutSaving() {
        prepare()
        disk.failSync = true
        launch(5)
        compose.onNodeWithText("Bussille").performScrollTo().performClick()
        text(R.string.start_action).performScrollTo().performClick()
        text(R.string.start_without_saving_history).performScrollTo().assertIsDisplayed()
        text(R.string.start_without_saving_explanation).assertDoesNotExist()
        text(R.string.start_without_saving).performScrollTo().assertHasClickAction()
    }
}
