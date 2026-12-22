package io.github.ewoc2026.visualroutines

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.res.Resources
import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

/** Navigation, viewport restoration and accessibility semantics with synthetic local dates. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedHistoryScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val clock = TestHistoryClock().apply { on("2024-03-01") }
    private val leap = HistoryDay.of(2024, 2, 29)
    private val history = RecordingAtomicDocumentBackend()
    private val settings = RecordingAtomicDocumentBackend()
    private val store = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(history), clock)
    private lateinit var dispatcher: OnBackPressedDispatcher
    private lateinit var host: View
    private lateinit var state: VisualRoutinesState
    private val restoration = StateRestorationTester(compose)
    private val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun entry(id: String, date: HistoryDay) = Completion(UUID.randomUUID().toString(), id, date)
    private fun seed(ids: List<String>, day: HistoryDay, extra: List<Completion> = emptyList(), keep: Int? = null) {
        val policies = ids.map { RecordingPolicy(it, false, keep, leap) }
        val pending = listOf(entry(ids.first(), clock.today()))
        AtomicDocumentIo(settings).replace(Json.encodeToString(RecordingFile(1, policies, pending)).encodeToByteArray())
        val records = ids.map { entry(it, day) } + extra
        AtomicDocumentIo(history).replace(Json.encodeToString(HistoryFile(1, records)).encodeToByteArray())
    }

    private fun launch(
        names: List<String>,
        editing: Boolean = false,
        hidden: Boolean = false,
        scale: Float = 2f,
        resources: Resources? = null,
    ) {
        if (Build.VERSION.SDK_INT == 23) {
            // Robolectric 23 omits AndroidX Core's own signature grant for the date receiver.
            shadowOf(app).grantPermissions(app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        }
        val example = resourceExamples().first()
        val routines = names.mapIndexed { i, name -> example.copy(id = "r$i", name = name) }
        state = testState(FakeSessionStore(), BundledRoutineRepository(routines), historyStore = store)
        state.updateShowExampleRoutines(!hidden)
        state.updateAllowRoutineEditing(editing)
        RuntimeEnvironment.setFontScale(scale)
        restoration.setContent {
            host = LocalView.current
            dispatcher = requireNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalResources provides (resources ?: LocalResources.current),
            ) {
                VisualRoutinesApp(state)
            }
        }
        icon(R.string.home_history_accessibility_label).assert(button).performClick()
    }

    private fun icon(res: Int) = compose.onNodeWithContentDescription(app.getString(res))
    private fun text(res: Int) = compose.onNodeWithText(app.getString(res))
    private fun date(label: String) = compose.onNodeWithContentDescription(label, substring = true)

    private fun SemanticsNodeInteraction.assertDayAction(expected: String): SemanticsNodeInteraction {
        val action = assert(button).fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals(expected, action.label)
        assertNotNull(action.action)
        return this
    }

    private fun back() = compose.runOnIdle { dispatcher.onBackPressed() }
    private fun dayList() = compose.onNodeWithTag("shared-history-day")
    private fun previous() = icon(R.string.calendar_previous).performScrollTo().performClick()

    private fun launchWithReader() {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
            setTouchExplorationEnabled(true)
        }
        clock.on("2025-01-03")
        seed(listOf("r0"), HistoryDay.of(2024, 11, 5))
        launch(listOf("Walk"), scale = 1f)
        compose.runOnIdle {
            if (!host.hasWindowFocus()) {
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun announcements(vararg expected: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val events = shadowOf(app.getSystemService(AccessibilityManager::class.java)).sentAccessibilityEvents
        assertEquals(expected.toList(), events.filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .map { it.text.single().toString() })
    }

    @Test @Config(sdk = [23, 35], qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun arrowsAnnounceOnlyTheDisplayedMonthOnceInBothCalendars() {
        launchWithReader()
        announcements()
        previous()
        val december = "Joulukuu 2024"
        val january = "Tammikuu 2025"
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and
            SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion)
        compose.onNodeWithText(december).assert(heading)
        announcements(december)
        previous()
        icon(R.string.calendar_previous).assertIsNotEnabled()
        val november = "Marraskuu 2024"
        announcements(december, november)
        date("tiistaina 5. marraskuuta 2024, 1 suoritus").performScrollTo().performClick()
        date("Walk, 1 suoritus").performClick()
        announcements(december, november)
        icon(R.string.calendar_next).performScrollTo().performClick()
        compose.onNodeWithText(december).assert(heading)
        announcements(december, november, december)
        icon(R.string.calendar_next).performClick()
        icon(R.string.calendar_next).assertIsNotEnabled()
        announcements(december, november, december, january)
        back()
        back()
        compose.onNodeWithText(november).assertExists()
        announcements(december, november, december, january)
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun rapidBrowsingReplacesPendingSpeechAndYieldsToNewReaderFocus() {
        launchWithReader()
        compose.mainClock.autoAdvance = false
        try {
            previous()
            compose.mainClock.advanceTimeBy(80)
            previous()
            announcements("November 2024")
            icon(R.string.calendar_next).performClick()
            compose.mainClock.advanceTimeBy(80)
            val id = compose.onNodeWithText("December 2024").fetchSemanticsNode().id
            compose.runOnIdle {
                val provider = requireNotNull(host.accessibilityNodeProvider)
                assertTrue(provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            }
            announcements("November 2024")
            compose.runOnIdle { assertTrue(host.hasReaderFocus(id)) }
            icon(R.string.calendar_next).performClick()
            compose.mainClock.advanceTimeBy(80)
            back()
            announcements("November 2024")
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun withoutTouchExplorationTheHeadingRemainsALiveRegion() {
        seed(listOf("r0"), leap)
        launch(listOf("Walk"))
        previous()
        compose.onNodeWithText("Helmikuu 2024")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        announcements()
    }

    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun returningToTheCalendarYieldsToANewerMoveAndStillWorksOnTheNextVisit() {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
        clock.on("2026-12-14")
        seed(listOf("r0"), HistoryDay.of(2026, 12, 12))
        launch(listOf("Koiran ulkoilutus"), scale = 1f)
        val day = date("lauantaina 12. joulukuuta 2026")
        val other = icon(R.string.calendar_previous)
        day.performScrollTo().performClick()
        dayList().assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            back()
            compose.mainClock.advanceTimeUntil(1_000) { day.isDisplayed() && other.isDisplayed() }
            val dayId = day.fetchSemanticsNode().id
            val previousId = other.fetchSemanticsNode().id
            compose.runOnIdle {
                assertFalse(host.hasReaderFocus(dayId))
                val provider = requireNotNull(host.accessibilityNodeProvider)
                assertTrue(provider.performAction(previousId, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            }
            compose.mainClock.advanceTimeBy(600)
            compose.runOnIdle {
                assertTrue(host.hasReaderFocus(previousId))
                assertFalse(host.hasReaderFocus(dayId))
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        day.performClick()
        dayList().assertIsDisplayed()
        back()
        val returned = day.assertIsSelected().fetchSemanticsNode().id
        compose.runOnIdle { assertTrue(host.hasReaderFocus(returned)) }
    }

    @Test fun finnishDatesAndNameOrderSurviveAnEnglishExampleCatalog() {
        // Simulate a catalog fallback while the interface stays Finnish.
        @Suppress("DEPRECATION")
        val resources = object : Resources(app.assets, app.resources.displayMetrics, app.resources.configuration) {
            override fun getString(id: Int) = if (id == R.string.example_content_language) "en" else super.getString(id)
        }
        clock.on("2026-12-14")
        seed(listOf("r0", "r1"), HistoryDay.of(2026, 12, 12))
        launch(listOf("Äänikirja", "Zumba"), scale = 1f, resources = resources)
        compose.onNodeWithText("Joulukuu 2026").assertExists()
        date("12. joulukuuta 2026, 2 suoritusta").performScrollTo().performClick()
        date("Suoritukset lauantaina 12. joulukuuta 2026").assertIsDisplayed()
        val zumba = date("Zumba, 1 suoritus").getUnclippedBoundsInRoot()
        val audiobook = date("Äänikirja, 1 suoritus").getUnclippedBoundsInRoot()
        assertTrue(zumba.bottom <= audiobook.top)
    }

    @Test @Config(sdk = [23, 35])
    fun finnishDayHeadingKeepsTheVisibleDateAndNamesTheDestinationOnReturn() {
        clock.on("2026-12-14")
        val day = HistoryDay.of(2026, 12, 12)
        seed(listOf("r0"), day, listOf(entry("r0", day)))
        launch(listOf("Koiran ulkoilutus"))
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val calendar = compose.onNodeWithText("Suoritushistoria").assert(heading)
        val visible = "lauantaina 12. joulukuuta 2026"
        val spoken = "Suoritukset $visible"
        val date = compose.onNodeWithContentDescription("$visible, 2 suoritusta")
        date.assertIsNotSelected().assertDayAction("Avaa päivän suoritukset").performScrollTo().performClick()
        val title = compose.onNodeWithText(visible).assert(heading).assertHasNoClickAction()
        title.assert(hasContentDescription(spoken)).assertIsDisplayed()
        compose.onNodeWithContentDescription("Koiran ulkoilutus, 2 suoritusta").performClick()
        date.assertIsSelected().assertDayAction("Valitse päivä")
        compose.onNodeWithContentDescription(spoken).assertDoesNotExist()
        back()
        title.assert(hasContentDescription(spoken)).assertIsDisplayed()
        back()
        calendar.assertIsDisplayed()
        date.assertIsSelected().assertDayAction("Avaa päivän suoritukset")
    }

    @Test @Config(sdk = [23, 35])
    fun hiddenExamplesAndPausedRecordingRemainReadableAndBothBackPathsRestoreTheSelection() {
        seed(listOf("r0", "r1"), leap, listOf(entry("r1", leap), entry("r0", HistoryDay.of(2024, 2, 1))))
        launch(listOf("Iltapala", "Aamupala"), hidden = true)
        text(R.string.history_empty).assertExists()
        compose.onNodeWithText("Suoritusten tallennus", substring = true).assertDoesNotExist()
        previous()
        compose.onNodeWithText("2 eri rutiinia, yhteensä 4 suoritusta").assertExists()
        val leapButton = date("29. helmikuuta 2024, 3 suoritusta")
        leapButton.assertIsNotSelected().performScrollTo().performClick()
        compose.onNodeWithText("2 eri rutiinia, yhteensä 3 suoritusta").assertIsDisplayed()
        val morning = date("Aamupala, 2 suoritusta").assert(button).assertHeightIsAtLeast(48.dp)
        val evening = date("Iltapala, 1 suoritus")
        assertTrue(morning.getUnclippedBoundsInRoot().bottom <= evening.getUnclippedBoundsInRoot().top)
        morning.performTouchInput { click(Offset(width - 12f, centerY)) }
        compose.onNodeWithText("Aamupala").assertIsDisplayed()
        date("29. helmikuuta 2024, 2 suoritusta").assertIsSelected()
        text(R.string.history_delete).assertDoesNotExist()
        icon(R.string.calendar_next).performScrollTo().performClick()
        back()
        morning.assertIsDisplayed()
        icon(R.string.back_action).performClick()
        leapButton.assertIsSelected().assertIsDisplayed()
        text(R.string.calendar_today).performScrollTo().performClick()
        text(R.string.calendar_empty_day).assertIsDisplayed()
        back()
        date(" 1. maaliskuuta 2024, 0 suoritusta").assertIsSelected().assertDayAction("Avaa päivän suoritukset")
        back()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(1, history.startWriteCount)
        assertEquals(1, settings.startWriteCount)
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun longListKeepsTheDateAndBackArrowFixedAndReturnsToTheSameRowAtDoubleSize() {
        val names = (100..126).map { "Rutiini $it – matka kirjastoon pitkän koulupäivän jälkeen" }
        seed(names.indices.map { "r$it" }, leap)
        launch(names)
        previous()
        date("29. helmikuuta").performScrollTo().performClick()
        val title = compose.onNodeWithText("29. helmikuuta", substring = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val before = title.getUnclippedBoundsInRoot()
        val target = hasContentDescription(names[20] + ", 1 suoritus")
        dayList().performScrollToNode(target)
        assertEquals(before, title.assertIsDisplayed().getUnclippedBoundsInRoot())
        icon(R.string.back_action).assertIsDisplayed()
        val row = compose.onNode(target).assert(button).assertIsDisplayed()
        val place = row.getUnclippedBoundsInRoot()
        row.performClick()
        restoration.emulateSavedInstanceStateRestore()
        date("29. helmikuuta").assertIsSelected()
        icon(R.string.back_action).performScrollTo().performClick()
        assertEquals(place, row.assertIsDisplayed().getUnclippedBoundsInRoot())
        back()
        date("29. helmikuuta").assertIsSelected()
    }

    @Test fun deletionFromTheNestedViewUpdatesTheDayAndTheMonth() {
        seed(listOf("r0", "r1"), clock.today())
        launch(listOf("Aamu", "Ilta"), editing = true)
        date(" 1. maaliskuuta 2024, 2 suoritusta").performScrollTo().performClick()
        date("Aamu, 1 suoritus").performClick()
        text(R.string.history_delete).performScrollTo().performClick()
        text(R.string.history_confirm_delete).performScrollTo().performClick()
        back()
        compose.onNodeWithText("1 rutiini, yhteensä 1 suoritus").assertIsDisplayed()
        date("Aamu, 1 suoritus").assertDoesNotExist()
        date("Ilta, 1 suoritus").assertIsDisplayed()
        back()
        date(" 1. maaliskuuta 2024, 1 suoritus").assertIsSelected()
        compose.onNodeWithText("1 rutiini, yhteensä 1 suoritus").assertExists()
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun missingNamesKeepTheirCountAndCannotOpenAnUnrelatedRoutine() {
        seed(listOf("r0", "missing"), clock.today(), listOf(entry("missing", clock.today())))
        launch(listOf("Breakfast"), scale = 1f)
        compose.onNodeWithText("2 different routines, 3 completions in total").assertIsDisplayed()
        date(" 1 March 2024, 3 completions").assertDayAction("open this day's completions")
            .performScrollTo().performClick()
        compose.onNodeWithText("Friday, 1 March 2024")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        compose.onNodeWithText("Routine name unavailable, 2 completions").assertHasNoClickAction()
        val source = (state.screen as AppScreen.SharedHistory).view
        compose.runOnIdle { state.openHistoryFromDay(source, "missing") }
        date("Breakfast, 1 completion").assert(button).performClick()
        date(" 1 March 2024, 1 completion").assertIsSelected().assertDayAction("select this date")
    }

    @Test fun midnightExpiryRemovesTheRowAndClampsTheMonthWithoutChangingTheOpenDay() {
        seed(listOf("r0"), leap, keep = 2)
        launch(listOf("Aamu"))
        previous()
        date("29. helmikuuta").performScrollTo().performClick()
        date("Aamu, 1 suoritus").assertExists()
        compose.runOnIdle {
            clock.on("2024-03-02")
            app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED))
        }
        compose.onNodeWithText("29. helmikuuta", substring = true).assertIsDisplayed()
        text(R.string.calendar_empty_day).assertIsDisplayed()
        back()
        date(" 2. maaliskuuta").assertIsSelected()
        icon(R.string.calendar_previous).assertIsNotEnabled()
    }

    @Test @Config(qualifiers = "en-w320dp-h640dp-mdpi")
    fun failedReadShowsRetryAndOnlyVerifiedEmptyEditableHistoryExplainsHowToStart() {
        AtomicDocumentIo(history).replace("invalid".encodeToByteArray())
        launch(listOf("Breakfast"), editing = true)
        text(R.string.history_unavailable).assertIsDisplayed()
        text(R.string.history_empty).assertDoesNotExist()
        AtomicDocumentIo(history).replace(Json.encodeToString(HistoryFile(1, emptyList())).encodeToByteArray())
        text(R.string.retry_read_routines_action).performScrollTo().performClick()
        text(R.string.history_empty).assertExists()
        val guidance = compose.onNodeWithText("Recording is off for all routines.", substring = true)
        guidance.performScrollTo().assertIsDisplayed()
        date(" 1 March 2024, 0 completions").performScrollTo().performClick()
        text(R.string.calendar_empty_day).assertIsDisplayed()
        back()
        compose.runOnIdle { state.updateAllowRoutineEditing(false) }
        guidance.assertDoesNotExist()
    }
}
