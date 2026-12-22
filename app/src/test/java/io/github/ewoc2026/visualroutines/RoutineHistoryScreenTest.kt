package io.github.ewoc2026.visualroutines

import android.content.Intent
import android.os.Build
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local layout, navigation and accessibility semantics. Speech is a separate listening check. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineHistoryScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private val policies = RecordingAtomicDocumentBackend()
    private val entries = RecordingAtomicDocumentBackend()
    private val clock = TestHistoryClock()
    private val store = HistoryStore(AtomicDocumentIo(policies), AtomicDocumentIo(entries), clock)
    private lateinit var dispatcher: OnBackPressedDispatcher
    private lateinit var state: VisualRoutinesState

    private fun start(scale: Float = 2f, editing: Boolean = true): StateRestorationTester {
        app.routineRepository.createRoutine(id, "Workout", listOf(RoutineStepContent("Start walking")))
        state = testState(app.progressStore, app.routineRepository, historyStore = store)
        state.updateAllowRoutineEditing(editing)
        state.openRoutine(id)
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

    private fun text(res: Int, vararg args: Any) = compose.onNodeWithText(app.getString(res, *args).replace(" · ", ", "))
    private fun visible(res: Int, vararg args: Any) = text(res, *args).performScrollTo().assertIsDisplayed()
    private fun visiblePeriod(res: Int, days: Int) =
        compose.onNodeWithText(app.resources.getQuantityString(res, days, days)).performScrollTo().assertIsDisplayed()
    private fun action(res: Int) = visible(res).assertHasClickAction().assertHeightIsAtLeast(48.dp)
    private fun click(res: Int) { action(res).performClick() }
    private fun back() = compose.runOnIdle { dispatcher.onBackPressed() }
    private fun SemanticsNodeInteraction.assertLiveRegion() = this
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    private fun live(res: Int) = visible(res).assertLiveRegion()
    private fun records() = runBlocking { store.load()!!.records(id)!! }
    private fun writes() = policies.startWriteCount to entries.startWriteCount

    private fun seedCalendar() = runBlocking {
        assertTrue(store.enable(id, 90))
        fun entry() = Completion(UUID.randomUUID().toString(), id, clock.today())
        assertEquals(RecordingResult.Recorded, store.record(entry()))
        clock.on("2024-02-29")
        repeat(2) { assertEquals(RecordingResult.Recorded, store.record(entry())) }
        clock.on("2024-03-01")
        assertEquals(RecordingResult.Recorded, store.record(entry()))
        clock.on("2024-03-02")
        entries.failSync = true
        assertEquals(RecordingResult.Pending, store.record(entry()))
        entries.failSync = false
    }

    private fun arrow(res: Int) = compose.onNodeWithContentDescription(app.getString(res))
        .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)

    private val dateButton = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun checkDays(days: Int, selected: Int?) {
        val dates = compose.onAllNodes(dateButton).assertCountEquals(days)
        val selectedDates = dates.fetchSemanticsNodes().mapIndexedNotNull { index, node ->
            assertTrue(node.size.width >= 48 && node.size.height >= 48)
            assertTrue(node.config[SemanticsProperties.ContentDescription].single().contains("2024"))
            assertEquals(app.getString(R.string.calendar_select_day_action), node.config[SemanticsActions.OnClick].label)
            if (node.config[SemanticsProperties.Selected]) index + 1 else null
        }
        assertEquals(listOfNotNull(selected), selectedDates)
    }

    private fun calendarWalk(scale: Float, english: Boolean = false) {
        seedCalendar()
        val restoration = start(scale, editing = false)
        val before = writes()
        click(R.string.history_title)
        visible(R.string.history_saved, 4)
        visible(R.string.history_pending, 1)
        text(R.string.history_delete).assertDoesNotExist()
        text(R.string.history_change).assertDoesNotExist()
        compose.onNodeWithText(if (english) "March 2024" else "Maaliskuu 2024")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        visiblePeriod(R.plurals.calendar_count, 1)
        visible(R.string.calendar_streak, if (english) "2 days" else "2 päivää")
        visible(R.string.calendar_empty_day)
        checkDays(31, 2)
        text(R.string.calendar_today).assertDoesNotExist()
        arrow(R.string.calendar_next).assertIsNotEnabled()
        arrow(R.string.calendar_previous).performClick()
        checkDays(29, null)
        text(R.string.calendar_empty_day).assertDoesNotExist()
        visiblePeriod(R.plurals.calendar_count, 2)
        val leap = compose.onAllNodes(dateButton)[28]
        leap.assert(hasContentDescription(if (english) "29 February 2024, 2 completions"
            else "29. helmikuuta 2024, 2 suoritusta", substring = true))
            .performScrollTo().assertIsDisplayed().performClick()
        checkDays(29, 29)
        compose.onNodeWithText(if (english) "29 February 2024" else "29. helmikuuta 2024", substring = true)
            .assert(hasText(if (english) "Thursday" else "torstai", substring = true))
            .assertIsDisplayed().assertLiveRegion()
        restoration.emulateSavedInstanceStateRestore()
        checkDays(29, 29)
        arrow(R.string.calendar_previous).performClick()
        checkDays(31, null)
        arrow(R.string.calendar_previous).assertIsNotEnabled()
        arrow(R.string.calendar_next).performClick()
        arrow(R.string.calendar_next).performClick()
        checkDays(31, null)
        text(R.string.calendar_today).assertDoesNotExist()
        arrow(R.string.calendar_previous).performClick()
        click(R.string.calendar_today)
        checkDays(31, 2)
        text(R.string.calendar_empty_day).assertIsDisplayed()
        back()
        action(R.string.start_action)
        assertEquals(before, writes())
    }

    @Test fun calendarPhone() = calendarWalk(1f)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun calendarPhoneLarge() = calendarWalk(2f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi")
    fun calendarNarrowLarge() = calendarWalk(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi")
    fun calendarPhoneLandscapeLarge() = calendarWalk(2f)
    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun calendarTabletLarge() = calendarWalk(2f, english = true)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun calendarTabletLandscapeLarge() = calendarWalk(2f)

    @Test @Config(sdk = [23, 35])
    fun calendarShowsTheRetainedLowerBoundAndSurvivesTurningOffRecording() {
        if (Build.VERSION.SDK_INT == 23) {
            // Robolectric 23 omits AndroidX Core's own signature grant for the date receiver.
            shadowOf(app).grantPermissions(app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        }
        clock.on("2024-01-01")
        val saved = syntheticHistory(id, java.time.LocalDate.of(2024, 1, 1), java.time.LocalDate.of(2024, 2, 15)) { 1 }
        runBlocking {
            assertTrue(store.enable(id, 30))
            for (entry in saved) {
                clock.on(java.time.LocalDate.ofEpochDay(entry.date.epochDay.toLong()).toString())
                assertEquals(RecordingResult.Recorded, store.record(entry))
                store.acknowledge(listOf(entry))
            }
        }
        start()
        click(R.string.history_title)
        visible(R.string.history_saved, 30)
        visible(R.string.calendar_streak, "Vähintään 30 päivää")
        visible(R.string.calendar_oldest, "16.1.2024", "30 päivää")
        arrow(R.string.calendar_previous).performClick()
        visiblePeriod(R.plurals.calendar_count, 16)
        click(R.string.history_pause)
        click(R.string.history_keep)
        checkDays(31, null)
        visible(R.string.history_off)
        visible(R.string.calendar_oldest, "16.1.2024", "30 päivää")
        click(R.string.history_delete)
        click(R.string.history_confirm_delete)
        visible(R.string.history_empty)
        visible(R.string.calendar_since, "1.1.2024")
        checkDays(29, 14)
        arrow(R.string.calendar_previous).assertIsNotEnabled()
        visible(R.string.calendar_empty_day)
    }

    @Test fun calendarTodayRollsOverWithoutChangingAnExplicitSelection() {
        seedCalendar()
        start()
        click(R.string.history_title)
        clock.on("2024-04-01")
        compose.runOnIdle { app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED)) }
        checkDays(30, 1)
        arrow(R.string.calendar_previous).performClick()
        compose.onAllNodes(dateButton)[0].performScrollTo().performClick()
        checkDays(31, 1)
        clock.on("2024-04-02")
        compose.runOnIdle { app.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED)) }
        checkDays(31, 1)
        click(R.string.calendar_today)
        checkDays(30, 2)
    }

    @Test fun calendarTracksLocalMidnightAndLosesExpiredMonthsWhileOpen() {
        seedCalendar()
        start()
        click(R.string.history_title)
        arrow(R.string.calendar_previous).performClick()
        arrow(R.string.calendar_previous).performClick()
        clock.on("2024-05-01")
        compose.runOnIdle { app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED)) }
        checkDays(31, 1)
        visible(R.string.history_saved, 3)
        arrow(R.string.calendar_previous).performClick()
        checkDays(30, null)
        visiblePeriod(R.plurals.calendar_count, 0)
        clock.on("2024-06-01")
        compose.runOnIdle { app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED)) }
        checkDays(30, 1)
        visible(R.string.history_empty)
        visible(R.string.calendar_since, "31.1.2024")
        arrow(R.string.calendar_previous).assertIsNotEnabled()
    }

    private fun walk(scale: Float) {
        start(scale)
        text(R.string.history_saved_hint).assertDoesNotExist()
        click(R.string.history_title)
        visible(R.string.history_empty).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        live(R.string.history_off)
        text(R.string.history_delete).assertDoesNotExist()
        click(R.string.history_enable)
        visiblePeriod(R.plurals.history_days, 90).assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        visible(R.string.history_year).assertIsNotSelected().performClick()
        visible(R.string.history_device_transfer)
        click(R.string.history_enable)
        visible(R.string.history_enabled, app.resources.getQuantityString(R.plurals.history_days, 365, 365))
        visible(R.string.history_period, app.getString(R.string.history_year))
        back()
        click(R.string.start_action)
        compose.onNodeWithText(app.getString(R.string.done_action)).performClick()
        compose.onNodeWithText(app.getString(R.string.complete_status) + ". " + app.getString(R.string.recording_success))
            .performScrollTo().assertIsDisplayed()
        click(R.string.return_to_routine_list_action)
        compose.runOnIdle { state.openRoutine(id) }
        action(R.string.history_title).assert(hasText(app.getString(R.string.history_saved_hint))).performClick()
        visible(R.string.history_saved, 1)
        click(R.string.history_pause)
        visible(R.string.history_delete_question)
        action(R.string.history_keep)
        action(R.string.history_confirm_delete)
        back()
        live(R.string.history_off)
        assertFalse(records().enabled)
        visible(R.string.history_saved, 1)
        click(R.string.history_enable)
        visible(R.string.history_year).assertIsSelected()
        visible(R.string.history_device_transfer)
        click(R.string.history_cancel)
        click(R.string.history_delete)
        click(R.string.history_confirm_delete)
        live(R.string.history_deleted)
        visible(R.string.history_empty)
        text(R.string.history_delete).assertDoesNotExist()
        assertFalse(records().enabled)
        assertTrue(records().recorded.isEmpty())
        compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performScrollTo().performClick()
        text(R.string.history_saved_hint).assertDoesNotExist()
        action(R.string.start_action)
    }

    @Test fun phonePortrait() = walk(1f)
    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun phoneLandscapeLargeText() = walk(2f)
    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun tabletPortraitLargeText() = walk(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun tabletLandscapeLargeText() = walk(2f)

    private fun seed(recorded: Int = 2, pending: Int = 1) = runBlocking {
        assertTrue(store.enable(id, 90))
        fun entry() = Completion(UUID.randomUUID().toString(), id, clock.today())
        repeat(recorded) { assertEquals(RecordingResult.Recorded, store.record(entry())) }
        entries.failSync = true
        repeat(pending) { assertEquals(RecordingResult.Pending, store.record(entry())) }
        entries.failSync = false
        clock.on("2024-03-01")
    }

    private fun shorten() {
        click(R.string.history_change)
        text(R.string.history_device_transfer).assertDoesNotExist()
        visiblePeriod(R.plurals.history_days, 30).performClick()
        click(R.string.save_action)
        visiblePeriod(R.plurals.history_shorten_question, 30)
    }

    @Test fun failedShorteningPreservesEverythingAndUncertainRetryChecksWithoutAnotherWrite() {
        seed()
        val restoration = start()
        // Startup has now retired the receipts for verified recordings.
        val before = records()
        click(R.string.history_title)
        visible(R.string.history_saved, 2)
        visible(R.string.history_pending, 1)
        shorten()
        compose.onNodeWithText("2 historiaan tallennettua suoritusta").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("1 kirjaamista odottava suoritus").performScrollTo().assertIsDisplayed()
        click(R.string.history_cancel)
        assertEquals(before, records())
        shorten()
        restoration.emulateSavedInstanceStateRestore()
        entries.failSync = true
        click(R.string.history_confirm_shorten)
        compose.onNodeWithText("Rutiinin suoritusten säilytysaika on edelleen 90 päivää.", substring = true)
            .performScrollTo().assertIsDisplayed()
        assertEquals(before, records())
        entries.failSync = false
        entries.readFailuresAfterCommit = 3
        click(R.string.history_retry_change)
        visiblePeriod(R.plurals.history_change_unknown, 30).assertLiveRegion()
        text(R.string.history_retry_change).assertDoesNotExist()
        val after = writes()
        click(R.string.history_check_change)
        assertEquals(after, writes())
        visiblePeriod(R.plurals.history_changed, 30).assertLiveRegion()
        visible(R.string.history_empty)
        text(R.string.history_pending, 1).assertDoesNotExist()
        back()
        click(R.string.history_title)
        visible(R.string.history_period, "30 päivää")
    }

    @Test fun pendingOnlyNeedsConfirmationAndTurningOffNeverDeletesWithoutAChoice() {
        seed(recorded = 0)
        start()
        text(R.string.history_saved_hint).assertDoesNotExist()
        click(R.string.history_title)
        shorten()
        compose.onNodeWithText("historiaan tallennettua", substring = true).assertDoesNotExist()
        compose.onNodeWithText("1 kirjaamista odottava suoritus").performScrollTo().assertIsDisplayed()
        back()
        click(R.string.history_pause)
        visible(R.string.history_delete_explanation, "0 kirjattua suoritusta", "1 kirjaamista odottava suoritus")
        assertFalse(records().enabled)
        click(R.string.history_keep)
        visible(R.string.history_pending, 1)
        click(R.string.history_delete)
        policies.failSync = true
        click(R.string.history_confirm_delete)
        live(R.string.history_delete_failed)
        assertEquals(1, records().staged.size)
        policies.failSync = false
        click(R.string.history_retry_delete)
        assertTrue(records().staged.isEmpty())
        assertFalse(records().enabled)
        text(R.string.history_delete).assertDoesNotExist()
    }

    @Test fun editingOffOnlyHidesTheEntryForAnEmptyDisabledHistory() {
        start(editing = false)
        text(R.string.history_title).assertDoesNotExist()
        compose.runOnIdle { state.openHistory() }
        assertEquals(AppScreen.RoutineStart(id), state.screen)
        runBlocking { assertTrue(store.enable(id, 90)) }
        compose.runOnIdle { state.reloadProgress() }
        click(R.string.history_title)
        visible(R.string.history_empty)
        text(R.string.history_pause).assertDoesNotExist()
        text(R.string.history_change).assertDoesNotExist()
        back()
        runBlocking {
            store.record(Completion(UUID.randomUUID().toString(), id, clock.today()))
            assertTrue(store.pause(id))
        }
        compose.runOnIdle { state.reloadProgress() }
        action(R.string.history_title).assert(hasText("Tallennettuja suorituksia")).performClick()
        visible(R.string.history_saved, 1)
        text(R.string.history_delete).assertDoesNotExist()
        text(R.string.history_enable).assertDoesNotExist()
        clock.on("2024-04-30")
        compose.runOnIdle { app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED)) }
        visible(R.string.history_empty)
        back()
        text(R.string.history_title).assertDoesNotExist()
    }

    @Test fun enablingUnlimitedRetentionGivesOneResultAndLeavesTheCalendarAvailable() {
        start(1f)
        click(R.string.history_title)
        click(R.string.history_enable)
        visible(R.string.history_period_question).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        action(R.string.history_unlimited).performClick()
        text(R.string.history_enabled_unlimited).assertDoesNotExist()
        click(R.string.history_enable)
        visible(R.string.history_enabled_unlimited)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertCountEquals(0)
        visible(R.string.history_period, app.getString(R.string.history_unlimited))
        back()
        click(R.string.history_title)
        text(R.string.history_enabled_unlimited).assertDoesNotExist()
        live(R.string.history_on)
    }

    @Test fun finishWithRecordingOffExplainsBothTheOutcomeAndItsCause() {
        start(1f)
        click(R.string.start_action)
        text(R.string.done_action).performClick()
        compose.onNodeWithText("Rutiini päättyi. Suoritusta ei kirjattu, koska tallennus oli pois päältä.")
            .assertIsDisplayed().assertLiveRegion()
        text(R.string.recording_success).assertDoesNotExist()
        assertEquals(0 to 0, writes())
    }

    @Test fun cancelledOptInCreatesNothingAndAnUncertainPauseCanOnlyBeChecked() {
        start()
        click(R.string.history_title)
        click(R.string.history_enable)
        action(R.string.history_unlimited).performClick()
        back()
        assertEquals(0 to 0, writes())
        click(R.string.history_enable)
        visiblePeriod(R.plurals.history_days, 90).assertIsSelected()
        policies.failSync = true
        click(R.string.history_enable)
        live(R.string.history_enable_failed)
        assertNull(records().policy)
        policies.failSync = false
        click(R.string.retry_read_routines_action)
        compose.onNodeWithText("Tallennus on nyt päällä. Suorituksia säilytetään 90 päivää.").assertIsDisplayed()
        policies.readFailuresAfterCommit = 3
        click(R.string.history_pause)
        live(R.string.history_pause_unknown)
        val before = writes()
        click(R.string.history_check_recording)
        assertEquals(before, writes())
        live(R.string.history_off)
        text(R.string.history_delete_question).assertDoesNotExist()
    }

    @Test fun oldConfirmationsCannotDeleteAfterPermissionLossOrReplacementOfTheHistory() {
        seed()
        start()
        click(R.string.history_title)
        click(R.string.history_delete)
        val view = (state.screen as AppScreen.History).view
        val old = view.page as HistoryPage.Confirm
        compose.runOnIdle {
            state.updateAllowRoutineEditing(false)
            view.confirm(old)
            state.updateAllowRoutineEditing(true)
            view.confirm(old)
        }
        visible(R.string.history_saved, 2)
        click(R.string.history_delete)
        runBlocking { store.record(Completion(UUID.randomUUID().toString(), id, clock.today())) }
        click(R.string.history_confirm_delete)
        live(R.string.history_stale)
        visible(R.string.history_saved, 3)
        click(R.string.history_delete)
        click(R.string.history_confirm_delete)
        live(R.string.history_on)
        assertEquals(HistoryCounts(0, 0), records().counts(clock.today()))
    }
}
