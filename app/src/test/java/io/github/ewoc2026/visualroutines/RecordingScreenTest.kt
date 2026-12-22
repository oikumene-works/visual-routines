package io.github.ewoc2026.visualroutines

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local Compose checks cover the semantics tree and reachability, not spoken output. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecordingScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private val policies = RecordingAtomicDocumentBackend()
    private var blockSettings = false
    private val settings = object : AtomicDocumentBackend by policies {
        override fun readFully(): ByteArray {
            if (blockSettings) throw java.io.IOException("Recording settings unavailable")
            return policies.readFully()
        }
    }
    private val entries = RecordingAtomicDocumentBackend()
    private val clock = TestHistoryClock()
    private val store = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(entries), clock)
    private lateinit var dispatcher: OnBackPressedDispatcher
    private lateinit var state: VisualRoutinesState

    private fun start(scale: Float, progress: RunStorage = app.progressStore): StateRestorationTester {
        app.routineRepository.createRoutine(id, "Bussille", listOf(RoutineStepContent("Ota avain.")))
        runBlocking { assertTrue(store.enable(id, 90)) }
        state = VisualRoutinesState(progress, app.routineRepository, historyStore = store) {
            runBlocking { it() }
        }
        state.updateAllowRoutineEditing(false)
        state.startRoutine(id)
        RuntimeEnvironment.setFontScale(scale)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            dispatcher = requireNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return restoration
    }

    private fun button(label: String) = compose.onNodeWithText(label).performScrollTo()
        .assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)

    private fun feedback(res: Int): SemanticsNodeInteraction {
        val expected = when (res) {
            R.string.recording_success -> app.getString(R.string.complete_status) + ". " + app.getString(res)
            R.string.recording_off -> app.getString(R.string.complete_status) + ". " + app.getString(R.string.recording_off_spoken)
            else -> app.getString(res)
        }
        return compose.onNodeWithText(expected).performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    private fun recorded() = runBlocking { store.load()!!.history!!.recorded }

    private fun choices(scale: Float) {
        val restoration = start(scale)
        compose.onNodeWithText(app.getString(R.string.skip_action)).performClick()
        compose.onNodeWithText(app.getString(R.string.record_question)).performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText(app.getString(R.string.record_explanation)).performScrollTo().assertIsDisplayed()
        button(app.getString(R.string.record_action))
        button(app.getString(R.string.do_not_record)).performClick()
        feedback(R.string.recording_declined)
        assertTrue(recorded().isEmpty())
        button(app.getString(R.string.repeat_this_routine_action)).performClick()
        compose.onNodeWithText(app.getString(R.string.skip_action)).performClick()
        button(app.getString(R.string.record_action)).performClick()
        feedback(R.string.recording_success)
        val original = recorded().single()
        val writes = entries.startWriteCount
        restoration.emulateSavedInstanceStateRestore()
        feedback(R.string.recording_success)
        assertEquals(listOf(original), recorded())
        assertEquals(writes, entries.startWriteCount)
        button(app.getString(R.string.return_to_routine_list_action)).performClick()
        assertEquals(AppScreen.Home, state.screen)
    }

    @Test fun phonePortrait() = choices(1f)
    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun phoneLandscapeLargeText() = choices(2f)
    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun tabletPortraitLargeText() = choices(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun tabletLandscapeLargeText() = choices(2f)

    @Test fun unsavedStartExplainsProgressAndHistoryWithEditingOff() {
        val disk = RecordingAtomicDocumentBackend().apply { failSync = true }
        fun writes() = listOf(disk.startWriteCount, policies.startWriteCount, entries.startWriteCount)
        start(2f, ProgressFixture().open(disk, content = app.bundledRoutineContent))
        compose.onNodeWithText(app.getString(R.string.start_without_saving_history))
            .performScrollTo().assertIsDisplayed()
        button("Yritä tallentaa uudelleen")
        button("Älä aloita rutiinia")
        button("Aloita ilman tallennusta").performClick()
        disk.failSync = false
        val before = writes()
        compose.onNodeWithText("Ohita").performClick()
        feedback(R.string.recording_unsaved)
        compose.onNodeWithText(app.getString(R.string.record_question)).assertDoesNotExist()
        assertEquals(before, writes())
        assertTrue(recorded().isEmpty())
        assertTrue(runBlocking { store.load()!!.recording.staged.isEmpty() })
    }

    @Test fun unknownOutcomeOffersOnlyAReadAndPreservesTheFinishAcrossRecreation() {
        val restoration = start(2f)
        entries.readFailuresAfterCommit = 3
        compose.onNodeWithText("Tehty").performClick()
        feedback(R.string.recording_uncertain)
        compose.onNodeWithText("Yritä kirjata uudelleen").assertDoesNotExist()
        val before = policies.startWriteCount to entries.startWriteCount
        restoration.emulateSavedInstanceStateRestore()
        button("Tarkista, onko suoritus kirjattu").performClick()
        feedback(R.string.recording_success)
        assertEquals(before, policies.startWriteCount to entries.startWriteCount)
        assertEquals(1, recorded().size)
    }

    private fun requestHomeAndStay() {
        val attempt = state.recordingFinish
        val before = policies.startWriteCount to entries.startWriteCount
        button(app.getString(R.string.go_to_home)).performClick()
        compose.onNodeWithText(app.getString(R.string.leave_finish_question)).performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText(app.getString(R.string.completion_at_risk)).performScrollTo().assertIsDisplayed()
        button(app.getString(R.string.stay_on_finish)).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Complete(id), state.screen)
        assertSame(attempt, state.recordingFinish)
        assertEquals(before, policies.startWriteCount to entries.startWriteCount)
    }

    @Test fun retryUnreadableSettingsOnPhone() = retryUnreadableSettings(skip = false)

    @Test @Config(qualifiers = "en-w720dp-h360dp-land-mdpi")
    fun retryUnreadableSettingsOnLandscapePhone() = retryUnreadableSettings(skip = true)

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun retryUnreadableSettingsOnTablet() = retryUnreadableSettings(skip = false)

    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun retryUnreadableSettingsOnLandscapeTablet() = retryUnreadableSettings(skip = true)

    private fun retryUnreadableSettings(skip: Boolean) {
        val restoration = start(2f)
        val token = requireNotNull(state.currentRun).id
        val before = policies.startWriteCount to entries.startWriteCount
        blockSettings = true
        compose.onNodeWithText(app.getString(if (skip) R.string.skip_action else R.string.done_action)).performClick()
        feedback(R.string.recording_unavailable)
        compose.onNodeWithText(app.getString(R.string.repeat_this_routine_action)).assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.retry_recording)).assertDoesNotExist()
        requestHomeAndStay()
        val retry = app.getString(R.string.retry_read_routines_action)
        button(retry).performClick()
        feedback(R.string.recording_unavailable)
        blockSettings = false
        restoration.emulateSavedInstanceStateRestore()
        feedback(R.string.recording_unavailable)
        assertEquals(before, policies.startWriteCount to entries.startWriteCount)
        button(retry).performClick()
        if (skip) {
            compose.onNodeWithText(app.getString(R.string.record_question)).performScrollTo().assertIsDisplayed()
            assertTrue(recorded().isEmpty())
            button(app.getString(R.string.record_action)).performClick()
        }
        feedback(R.string.recording_success)
        assertEquals(token.toString(), recorded().single().id)
        button(app.getString(R.string.return_to_routine_list_action)).performClick()
        assertEquals(AppScreen.Home, state.screen)
    }

    @Test fun leavingWhileSettingsStayUnreadableRequiresConfirmationAndDoesNotStageAnEntry() {
        start(1f)
        val before = policies.startWriteCount to entries.startWriteCount
        blockSettings = true
        compose.onNodeWithText("Tehty").performClick()
        feedback(R.string.recording_unavailable)
        compose.runOnIdle { dispatcher.onBackPressed() }
        button("Jää loppunäkymään").performClick()
        button("Siirry etusivulle").performClick()
        compose.onNode(hasText("Siirry etusivulle") and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.pendingNotice)
        assertTrue(state.unfinishedRuns.isEmpty())
        blockSettings = false
        assertEquals(before, policies.startWriteCount to entries.startWriteCount)
        assertTrue(runBlocking { store.load()!!.recording.staged.isEmpty() })
        assertTrue(recorded().isEmpty())
    }

    @Test fun afterAReadRecoversAFailedWriteUsesTheNormalPendingRetry() {
        start(1f)
        val idAtFinish = requireNotNull(state.currentRun).id.toString()
        blockSettings = true
        compose.onNodeWithText("Tehty").performClick()
        feedback(R.string.recording_unavailable)
        blockSettings = false
        entries.failSync = true
        button("Yritä uudelleen").performClick()
        feedback(R.string.recording_pending)
        val pending = runBlocking { store.load()!!.pending(clock.today())!!.single() }
        assertEquals(idAtFinish, pending.id)
        entries.failSync = false
        button("Yritä kirjata uudelleen").performClick()
        feedback(R.string.recording_success)
        assertEquals(listOf(pending), recorded())
    }

    @Test fun failedPreservationWarnsBeforeBothExitsAndRetryKeepsOriginalIdAndDate() {
        start(2f)
        val token = requireNotNull(state.currentRun).id
        policies.failSync = true
        compose.onNodeWithText("Tehty").performClick()
        feedback(R.string.recording_failed)
        compose.runOnIdle { dispatcher.onBackPressed() }
        button("Jää loppunäkymään").performClick()
        requestHomeAndStay()
        feedback(R.string.recording_failed)
        policies.failSync = false
        entries.failSync = true
        clock.on("2024-02-01")
        button("Yritä kirjata uudelleen").performClick()
        feedback(R.string.recording_pending)
        button("Jätä odottamaan ja siirry etusivulle")
        button("Yritä kirjata uudelleen").performClick()
        feedback(R.string.recording_pending)
        entries.failSync = false
        button("Yritä kirjata uudelleen").performClick()
        feedback(R.string.recording_success)
        assertEquals(Completion(token.toString(), id, HistoryDay.of(2024, 1, 31)), recorded().single())
    }

    @Test fun anUnverifiedReceiptWarnsUntilAReadConfirmsPreservationAndHomeShowsThePendingResult() {
        start(1f)
        policies.readFailuresAfterCommit = 4
        compose.onNodeWithText("Tehty").performClick()
        compose.onNodeWithText(app.getString(R.string.recording_unverified_loss), substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.runOnIdle { dispatcher.onBackPressed() }
        button("Jää loppunäkymään").performClick()
        requestHomeAndStay()
        val writes = policies.startWriteCount to entries.startWriteCount
        button("Tarkista, onko suoritus kirjattu").performClick()
        feedback(R.string.recording_pending)
        assertEquals(writes, policies.startWriteCount to entries.startWriteCount)
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Bussille: suoritus jää odottamaan kirjaamista.").assertIsDisplayed()
        assertEquals(AppScreen.Home, state.screen)
        assertTrue(recorded().isEmpty())
        assertEquals(1, runBlocking { store.load()!!.pending(clock.today())!!.size })
    }

    @Test @Config(qualifiers = "en-w720dp-h360dp-land-mdpi")
    fun confirmExitOnLandscapePhone() = confirmExitWithoutPreservation()

    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun confirmExitOnLandscapeTablet() = confirmExitWithoutPreservation()

    private fun confirmExitWithoutPreservation() {
        start(2f)
        policies.failSync = true
        compose.onNodeWithText(app.getString(R.string.done_action)).performClick()
        feedback(R.string.recording_failed)
        requestHomeAndStay()
        val before = policies.startWriteCount to entries.startWriteCount
        val home = app.getString(R.string.go_to_home)
        button(home).performClick()
        compose.onNode(hasText(home) and hasAnyAncestor(isDialog())).performScrollTo()
            .assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.recordingFinish)
        assertNull(state.pendingNotice)
        assertEquals(before, policies.startWriteCount to entries.startWriteCount)
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun verifiedReceiptAllowsDirectHomeEvenWhenRecordingIsUncertain() {
        start(2f)
        entries.readFailuresAfterCommit = 3
        compose.onNodeWithText(app.getString(R.string.done_action)).performClick()
        feedback(R.string.recording_uncertain)
        val before = policies.startWriteCount to entries.startWriteCount
        button(app.getString(R.string.go_to_home)).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.pendingNotice)
        assertEquals(before, policies.startWriteCount to entries.startWriteCount)
        assertEquals(1, recorded().size)
    }

    @Test fun verifiedPendingButtonStillGoesStraightHomeWithOnePendingCompletion() {
        start(1f)
        entries.failSync = true
        compose.onNodeWithText("Tehty").performClick()
        feedback(R.string.recording_pending)
        button("Jätä odottamaan ja siirry etusivulle").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        compose.onNodeWithText("Bussille: suoritus jää odottamaan kirjaamista.").assertIsDisplayed()
        assertEquals(1, runBlocking { store.load()!!.pending(clock.today())!!.size })
    }
}
