package io.github.ewoc2026.visualroutines

import android.content.Intent
import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

/** Traverse the real Home and pending screens with deterministic private receipts and faults. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PendingScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private lateinit var host: View
    private lateinit var dispatcher: OnBackPressedDispatcher
    private lateinit var state: VisualRoutinesState

    private fun show(data: PendingFixture, editable: Boolean = true, scale: Float = 2f): StateRestorationTester {
        if (Build.VERSION.SDK_INT == 23) {
            // Robolectric 23 omits AndroidX Core's own signature grant for the date receiver.
            shadowOf(app).grantPermissions(app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        }
        state = data.fresh(editable)
        RuntimeEnvironment.setFontScale(scale)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            host = LocalView.current
            dispatcher = requireNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return restoration
    }

    private fun text(id: Int, vararg args: Any) = compose.onNodeWithText(app.getString(id, *args))
    private fun quantity(id: Int, count: Int) = compose.onNodeWithText(app.resources.getQuantityString(id, count))
    private fun clickQuantity(id: Int, count: Int) {
        quantity(id, count).performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
    }
    private fun visible(id: Int, vararg args: Any) = text(id, *args).performScrollTo().assertIsDisplayed()
    private fun button(id: Int, vararg args: Any) = visible(id, *args)
        .assertHasClickAction().assertHeightIsAtLeast(48.dp)
    private fun click(id: Int) { button(id).performClick() }
    private fun open(count: Int) { button(R.string.history_pending, count).performClick() }
    private fun back() = compose.runOnIdle { dispatcher.onBackPressed() }
    private fun arrow() = compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
    private val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
    private fun live(id: Int, vararg args: Any) = visible(id, *args).assert(polite)

    private fun selector(scale: Float) {
        val data = PendingFixture(List(40) { if (it == 39) 2 else 1 })
        val restore = show(data, scale = scale)
        open(41)
        click(R.string.pending_scope_one)
        val start = quantity(R.plurals.pending_start_selected, 41)
        val heading = text(R.string.pending_selector)
        heading.assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        start.assertIsDisplayed().assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        val list = compose.onNodeWithTag("pending-routines")
        list.assertHeightIsAtLeast(48.dp).performScrollToIndex(39)
        val row = compose.onNodeWithText("Routine 39")
        row.assertIsDisplayed().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assert(hasText(app.resources.getQuantityString(R.plurals.pending_short, 2, 2)))
            .performClick()
        row.assertIsSelected()
        restore.emulateSavedInstanceStateRestore()
        heading.assertIsDisplayed()
        start.assertIsDisplayed().assertIsEnabled()
        assertEquals(0 to 0, data.writes())
        start.performClick()
        live(R.string.pending_success_selected, 2)
        text(R.string.pending_completion_date).assertDoesNotExist()
        text(R.string.leave_pending).assertDoesNotExist()
        click(R.string.go_to_home)
        button(R.string.history_pending, 39)
        assertEquals(data.original.takeLast(2), data.recorded())
        assertEquals(39, data.waiting().size)
    }

    @Test fun phonePortrait() = selector(1f)
    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun phoneLandscapeLargeText() = selector(2f)
    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun tabletPortraitLargeText() = selector(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun tabletLandscapeLargeText() = selector(2f)

    private fun retryOne(
        date: String = "maanantai 14. joulukuuta 2026",
        success: String = "Suoritus on nyt kirjattu historiaan.",
    ) {
        val data = PendingFixture(listOf(1), clock = TestHistoryClock().apply { on("2026-12-14") })
        data.clock.on("2026-12-15")
        data.reject = setOf(1)
        show(data, editable = false)
        open(1)
        fun checkDate() {
            visible(R.string.pending_completion_date).assert(hasText(date)).assertHasNoClickAction()
        }
        checkDate()
        assertEquals(0 to 0, data.writes())
        compose.onNodeWithText(app.resources.getQuantityString(R.plurals.pending_start, 1))
            .performScrollTo().performClick()
        assertEquals(data.original, data.waiting())
        text(R.string.pending_success_one).assertDoesNotExist()
        quantity(R.plurals.pending_no_success, 1).performScrollTo().assertIsDisplayed()
        checkDate()
        quantity(R.plurals.pending_preservation, 1).performScrollTo().assertIsDisplayed()
        text(R.string.check_recording).assertDoesNotExist()
        button(R.string.leave_pending)
        compose.onNodeWithText(app.resources.getQuantityString(R.plurals.pending_retry_selected, 1))
            .performScrollTo().assertHasClickAction().performClick()
        live(R.string.pending_success_one).assert(hasText(success))
        checkDate()
        button(R.string.go_to_home)
        assertEquals(data.original, data.recorded())
        assertTrue(data.waiting().isEmpty())
    }

    @Test @Config(sdk = [23, 35])
    fun singleCompletionKeepsMondaysDateOnTuesday() = retryOne()

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun singleCompletionOnLandscapePhone() = retryOne()

    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun singleCompletionOnPortraitTablet() = retryOne()

    @Test @Config(qualifiers = "en-w1280dp-h800dp-land-mdpi")
    fun singleCompletionInEnglish() =
        retryOne("Monday, 14 December 2026", "This completion has now been recorded in history.")

    @Test fun aSingleRoutineSkipsScopeChoiceEvenWithEditingOffAndSeveralPendingDates() {
        val data = PendingFixture(listOf(2, 0))
        show(data, editable = false)
        open(2)
        text(R.string.pending_scope_one).assertDoesNotExist()
        quantity(R.plurals.pending_delete_entry, 2).assertDoesNotExist()
        visible(R.string.pending_total, 2)
        text(R.string.pending_completion_date).assertDoesNotExist()
        compose.onNodeWithText("Bussille").assertIsDisplayed()
        assertEquals(0 to 0, data.writes())
        data.reject = setOf(2)
        compose.onNodeWithText("Yritä kirjata suoritukset").performScrollTo().performClick()
        compose.onNodeWithText("1 suoritus on kirjattu historiaan.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("1 suoritus odottaa edelleen kirjaamista.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Yritä kirjata odottava suoritus").performScrollTo().assertIsDisplayed()
        quantity(R.plurals.pending_preservation, 1).performScrollTo().assertIsDisplayed()
        click(R.string.leave_pending)
        quantity(R.plurals.pending_preservation, 1).performScrollTo().assertIsDisplayed().assert(polite)
        open(1)
        compose.onNodeWithText("Yritä kirjata suoritus").performScrollTo().performClick()
        live(R.string.pending_success_one)
        back()
        text(R.string.history_pending, 1).assertDoesNotExist()
        assertEquals(data.original, data.recorded())
    }

    @Test fun bothBackRoutesReturnToTheCallerAndOnlyTheChosenRemainderIsRetried() {
        val data = PendingFixture(listOf(2, 1, 1))
        data.reject = setOf(2, 4)
        show(data, scale = 1f)
        open(4)
        click(R.string.pending_scope_one)
        arrow()
        click(R.string.pending_scope_one)
        back()
        click(R.string.pending_scope_all)
        visible(R.string.pending_total, 4)
        visible(R.string.pending_routines, 3)
        assertEquals(0 to 0, data.writes())
        compose.onNodeWithText("Yritä kirjata suoritukset").performScrollTo().performClick()
        val title = compose.onNodeWithText("Kirjaamisen tulos (4 suoritusta)")
        title.assertIsDisplayed()
        compose.onNodeWithText("2 suorituksista saatiin kirjattua historiaan.").assertIsDisplayed()
        compose.onNodeWithText("2 suoritusta jää odottamaan kirjaamista.").assertIsDisplayed()
        button(R.string.pending_retry_all)
        click(R.string.pending_pick_one)
        compose.onNodeWithText("Workout").assertDoesNotExist()
        arrow()
        title.assertIsDisplayed()
        click(R.string.pending_pick_one)
        back()
        title.assertIsDisplayed()
        click(R.string.pending_pick_one)
        compose.onNodeWithText("Bussille").performClick()
        assertEquals(4, data.dates.startWriteCount)
        quantity(R.plurals.pending_start_selected, 1).performClick()
        live(R.string.pending_success_one)
        click(R.string.go_to_home)
        button(R.string.history_pending, 1)
        assertEquals(data.original.takeLast(1), data.waiting())
    }

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun largePartialResultKeepsItsTotalsAndPositionWhenReturningFromDetails() {
        val data = PendingFixture(listOf(24) + List(40) { if (it < 20) 3 else 2 })
        data.reject = (25..124).toSet()
        show(data)
        open(124)
        click(R.string.pending_scope_all)
        compose.onNodeWithText("Yritä kirjata suoritukset").performScrollTo().performClick()
        val heading = compose.onNodeWithText("Kirjaamisen tulos (124 suoritusta)")
        heading.assertIsDisplayed()
        compose.onNodeWithText("24 suorituksista saatiin kirjattua historiaan.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("100 suoritusta jää odottamaan kirjaamista.").performScrollTo().assertIsDisplayed()
        button(R.string.leave_pending)
        heading.assertIsDisplayed()
        click(R.string.pending_pick_one)
        compose.onNodeWithTag("pending-routines").performScrollToIndex(39)
        compose.onNodeWithText("Routine 40").assertIsDisplayed().performClick()
        arrow()
        heading.assertIsDisplayed()
        text(R.string.pending_pick_one).assertIsDisplayed()
        click(R.string.pending_pick_one)
        compose.onNodeWithText("Routine 40").assertIsSelected().assertIsDisplayed()
        back()
        assertEquals(124, data.dates.startWriteCount)
        click(R.string.pending_retry_all)
        live(R.string.pending_success_all, 100)
        visible(R.string.pending_routines, 40)
        assertEquals(224, data.dates.startWriteCount)
        assertEquals(data.original, data.recorded())
    }

    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi")
    fun englishResultReportsHowManyCompletionsAreStillWaitingAfterEachAttempt() {
        val data = PendingFixture()
        data.reject = setOf(2, 3, 5)
        show(data)
        open(3)
        click(R.string.pending_scope_all)
        clickQuantity(R.plurals.pending_start, 3)
        compose.onNodeWithText("2 completions are still waiting to be recorded.").performScrollTo().assertIsDisplayed()
        assertEquals(2, data.waiting().size)
        click(R.string.pending_retry_all)
        compose.onNodeWithText("1 completion is still waiting to be recorded.").performScrollTo().assertIsDisplayed()
        assertEquals(1, data.waiting().size)
        clickQuantity(R.plurals.pending_retry_selected, 1)
        assertEquals(data.original, data.recorded())
    }

    @Test fun oneRemainingRoutineIsNamedAndRetryCoversOnlyItsRemainingReceipt() {
        val data = PendingFixture()
        data.reject = setOf(3)
        show(data)
        open(3)
        click(R.string.pending_scope_all)
        compose.onNodeWithText("Yritä kirjata suoritukset").performScrollTo().performClick()
        compose.onNodeWithText("Workout").performScrollTo().assertIsDisplayed()
        text(R.string.pending_pick_one).assertDoesNotExist()
        clickQuantity(R.plurals.pending_retry_selected, 1)
        assertEquals(4, data.dates.startWriteCount)
        assertEquals(data.original, data.recorded())
        live(R.string.pending_success_one)
        visible(R.string.pending_completion_date).assert(hasText("keskiviikko 31. tammikuuta 2024"))
        visible(R.string.pending_routines, 1)
        click(R.string.go_to_home)
        text(R.string.history_pending, 1).assertDoesNotExist()
    }

    private fun lastPendingReturn(systemBack: Boolean) {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
        val data = PendingFixture(listOf(2))
        show(data, scale = 1f)
        compose.runOnIdle {
            if (!host.hasWindowFocus()) {
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
        }
        fun checkFocus(node: SemanticsNodeInteraction) {
            val id = node.assertIsDisplayed().fetchSemanticsNode().id
            compose.runOnIdle { assertTrue(host.hasReaderFocus(id)) }
        }
        open(2)
        clickQuantity(R.plurals.pending_delete_entry, 2)
        checkFocus(compose.onNodeWithText("Bussille. Poistetaanko tämän rutiinin kirjaamista odottavat suoritukset?"))
        if (systemBack) back() else click(R.string.pending_cancel_delete)
        checkFocus(quantity(R.plurals.pending_delete_entry, 2))
        assertEquals(0 to 0, data.writes())
        clickQuantity(R.plurals.pending_start, 2)
        button(R.string.go_to_home)
        if (systemBack) back() else click(R.string.go_to_home)
        checkFocus(text(R.string.app_name).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle), useUnmergedTree = true)
            .assertCountEquals(0)
        assertEquals(data.original, data.recorded())
        assertTrue(data.waiting().isEmpty())
    }

    @Test fun cancellingDeletionAndRecordingTheLastTwoUseSeparateDestinations() = lastPendingReturn(false)
    @Test fun androidBackUsesTheSameTwoDestinations() = lastPendingReturn(true)

    @Test fun oneRoutineDeletionStillRequiresAnExplicitChoiceAndReturnsToHomeWithFeedback() {
        val data = PendingFixture(listOf(2, 0))
        show(data)
        open(2)
        clickQuantity(R.plurals.pending_delete_entry, 2)
        compose.onNodeWithText("Bussille. " + app.resources.getQuantityString(R.plurals.pending_delete_selected, 2))
            .performScrollTo().assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        visible(R.string.pending_unchanged).assert(hasText("Historiaan tallennetut suoritukset säilyvät ennallaan."))
        click(R.string.pending_cancel_delete)
        assertEquals(0 to 0, data.writes())
        clickQuantity(R.plurals.pending_delete_entry, 2)
        clickQuantity(R.plurals.pending_confirm_delete, 2)
        compose.onNodeWithText("Bussille: 2 kirjaamista odottanutta suoritusta on poistettu.")
            .performScrollTo().assertIsDisplayed()
        text(R.string.history_pending, 2).assertDoesNotExist()
        assertTrue(data.waiting().isEmpty())
    }

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun choosingDeletionOpensConfirmationAndKeepsTheOtherRoutine() {
        val data = PendingFixture()
        show(data)
        open(3)
        clickQuantity(R.plurals.pending_delete_entry, 3)
        click(R.string.pending_scope_one)
        quantity(R.plurals.pending_start_selected, 3).assertDoesNotExist()
        compose.onNodeWithText("Bussille").performClick()
        compose.onNodeWithText("Bussille. " + app.resources.getQuantityString(R.plurals.pending_delete_selected, 2))
            .performScrollTo().assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        assertEquals(0 to 0, data.writes())
        back()
        compose.onNodeWithText("Bussille").performClick()
        data.settings.failSync = true
        clickQuantity(R.plurals.pending_confirm_delete, 2)
        quantity(R.plurals.pending_delete_failure, 2).performScrollTo().assertIsDisplayed().assert(polite)
        data.settings.failSync = false
        click(R.string.history_retry_delete)
        button(R.string.history_pending, 1)
        assertEquals(data.original.takeLast(1), data.waiting())
    }

    @Test fun unknownDeletionAllowsOnlyCheckingAndDoesNotClaimSuccess() {
        val data = PendingFixture()
        show(data)
        open(3)
        clickQuantity(R.plurals.pending_delete_entry, 3)
        click(R.string.pending_scope_all)
        visible(R.string.pending_delete_all)
        visible(R.string.pending_routines, 2)
        data.settings.readFailuresAfterCommit = 4
        clickQuantity(R.plurals.pending_confirm_delete, 3)
        live(R.string.pending_delete_unknown)
        text(R.string.history_retry_delete).assertDoesNotExist()
        val before = data.writes()
        click(R.string.pending_check_delete)
        assertEquals(before, data.writes())
        live(R.string.pending_deleted_all, 3)
        assertTrue(data.waiting().isEmpty())
    }

    @Test fun expiryWhileTheSummaryIsOpenCancelsThePreviewWithoutWriting() {
        val data = PendingFixture(listOf(1), days = 30)
        show(data)
        open(1)
        data.clock.on("2024-03-01")
        compose.runOnIdle { app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED)) }
        live(R.string.pending_changed)
        click(R.string.go_to_home)
        text(R.string.history_pending, 1).assertDoesNotExist()
        assertEquals(0 to 0, data.writes())
    }

    @Test fun unverifiedRecordingUsesReadOnlyCheckAndNoDeferralPromise() {
        val data = PendingFixture(listOf(1))
        show(data, editable = false)
        open(1)
        data.dates.readFailuresAfterCommit = 4
        compose.onNodeWithText("Yritä kirjata suoritus").performScrollTo().performClick()
        quantity(R.plurals.pending_unknown, 1).performScrollTo().assertIsDisplayed().assert(polite)
            .assert(hasText("Ei voitu varmistaa, onko suoritus kirjattu historiaan."))
        visible(R.string.pending_completion_date).assert(hasText("keskiviikko 31. tammikuuta 2024"))
        quantity(R.plurals.pending_retry_selected, 1).assertDoesNotExist()
        button(R.string.go_to_home)
        text(R.string.leave_pending).assertDoesNotExist()
        quantity(R.plurals.pending_preservation, 1).assertDoesNotExist()
        val before = data.writes()
        click(R.string.check_recording)
        live(R.string.pending_success_one)
        assertEquals(before, data.writes())
    }

    @Test fun checkingAnUncommittedAttemptRestoresRetryWithoutWriting() {
        val data = PendingFixture(listOf(1))
        show(data, editable = false)
        open(1)
        data.dates.applyCommit = false
        data.dates.readFailuresAfterCommit = 4
        clickQuantity(R.plurals.pending_start, 1)
        val before = data.writes()
        click(R.string.check_recording)
        assertEquals(before, data.writes())
        assertEquals(data.original, data.waiting())
        quantity(R.plurals.pending_no_success, 1).performScrollTo().assertIsDisplayed()
            .assert(hasText("Suorituksen kirjaaminen historiaan ei nyt onnistunut."))
        text(R.string.check_recording).assertDoesNotExist()
        click(R.string.leave_pending)
        quantity(R.plurals.pending_preservation, 1).performScrollTo().assertIsDisplayed().assert(polite)
        button(R.string.history_pending, 1)
    }

    @Test fun deletionOfOneCompletionUsesSingularWordingAndWaitsForConfirmation() {
        val data = PendingFixture(listOf(1))
        show(data)
        open(1)
        clickQuantity(R.plurals.pending_delete_entry, 1)
        compose.onNodeWithText("Bussille. Poistetaanko tämän rutiinin kirjaamista odottava suoritus?")
            .performScrollTo().assertIsDisplayed()
        assertEquals(0 to 0, data.writes())
        data.settings.failSync = true
        clickQuantity(R.plurals.pending_confirm_delete, 1)
        quantity(R.plurals.pending_delete_failure, 1).performScrollTo().assertIsDisplayed().assert(polite)
        assertEquals(data.original, data.waiting())
    }

    @Test fun returningFromUnknownDeletionDoesNotInventAHomeCount() {
        val data = PendingFixture(listOf(1))
        show(data)
        open(1)
        clickQuantity(R.plurals.pending_delete_entry, 1)
        data.settings.readFailuresAfterCommit = 4
        data.settings.applyCommit = false
        clickQuantity(R.plurals.pending_confirm_delete, 1)
        live(R.string.pending_delete_unknown)
        click(R.string.go_to_home)
        text(R.string.history_pending, 1).assertDoesNotExist()
        live(R.string.history_unavailable)
        val before = data.writes()
        click(R.string.retry_read_routines_action)
        button(R.string.history_pending, 1)
        assertEquals(before, data.writes())
    }
}
