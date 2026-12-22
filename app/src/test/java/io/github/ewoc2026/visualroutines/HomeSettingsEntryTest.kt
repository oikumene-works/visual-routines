package io.github.ewoc2026.visualroutines

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Covers the Home controls, routine list states and returning through Settings. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeSettingsEntryTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var dispatcher: OnBackPressedDispatcher? = null
    private val restoration = StateRestorationTester(compose)

    private fun launch(scale: Float, count: Int = 24): VisualRoutinesState {
        val example = resourceExamples().single { it.id == "prepare-for-exercise" }
        val routines = (1..count).map { example.copy(id = "sample-$it", name = "Routine $it") }
        val state = testState(app, BundledRoutineRepository(routines))
        RuntimeEnvironment.setFontScale(scale)
        restoration.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return state
    }

    private fun gear() = compose.onNodeWithContentDescription(app.getString(R.string.settings_title))
    private fun historyButton() = compose.onNodeWithContentDescription(
        if (app.getString(R.string.interface_language_tag) == "fi") "Avaa suoritushistoria" else "Completion history"
    )
    private fun edit() = compose.onNodeWithContentDescription(app.getString(R.string.manage_routines_action))
    private fun list() = compose.onNodeWithTag("home-routines")
    private fun offset() = list().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
    private fun back() = compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_HOME_ENTRY") != "1") return
        val file = File("build/reports/home-entry/$name.png")
        file.parentFile!!.mkdirs()
        compose.onRoot().captureRoboImage(file.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun checkTextFits(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        // A paragraph can retain the available width even when the node wraps its text.
        val layout = layouts.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) { line ->
            assertFalse(layout.isLineEllipsized(line))
            assertTrue(layout.getLineLeft(line) >= -1f)
            assertTrue(layout.getLineRight(line) <= layout.size.width + 1f)
        }
        return layout
    }

    private fun fixedHeader(name: String, scale: Float) {
        val state = launch(scale)
        for (editing in listOf(true, false)) {
            compose.runOnIdle {
                state.updateAllowRoutineEditing(editing)
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
                state.updateAppearanceMode(if (editing) AppearanceMode.Light else AppearanceMode.Dark)
            }
            val title = compose.onNodeWithText(app.getString(R.string.app_name))
                .assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            val text = checkTextFits(title)
            assertTrue("Unexpected title wrap: ${text.lineCount} lines at ${text.size}", text.lineCount <= 2)
            if (text.lineCount == 2) assertEquals("Visual ".length, text.getLineStart(1))
            capture("$name-$editing-top")
            val button = gear().assertIsDisplayed().assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 3f))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            val position = button.getUnclippedBoundsInRoot()
            val history = historyButton().assertIsDisplayed().assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
            val heading = title.getUnclippedBoundsInRoot()
            assertTrue(heading.right <= history.left)
            val listTop = list().getUnclippedBoundsInRoot().top
            assertTrue(heading.top >= 0.dp && heading.bottom <= listTop && position.bottom <= listTop)
            if (editing) {
                val manage = edit().assertIsDisplayed().assertHasClickAction()
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 2f))
                    .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                assertEquals(4.dp, manage.left - history.right)
                assertEquals(4.dp, position.left - manage.right)
            } else {
                edit().assertDoesNotExist()
                assertEquals(4.dp, position.left - history.right)
            }
            compose.onNodeWithText(app.getString(R.string.settings_title)).assertDoesNotExist()
            val card = compose.onNodeWithText(if (editing) "Routine 18" else "Routine 23")
                .performScrollTo().assertIsDisplayed()
            val before = offset()
            assertTrue(before > 0f)
            val bounds = card.fetchSemanticsNode().boundsInRoot
            assertEquals(position, gear().getUnclippedBoundsInRoot())
            assertEquals(history, historyButton().getUnclippedBoundsInRoot())
            historyButton().performClick()
            compose.onNodeWithText(app.getString(R.string.history_empty)).assertExists()
            back()
            assertEquals(before, offset())
            assertEquals(bounds, card.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            capture("$name-$editing")
            gear().performClick()
            compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
            back()
            if (editing) back() else compose.runOnIdle { requireNotNull(dispatcher).onBackPressed() }
            assertEquals(AppScreen.Home, state.screen)
            assertEquals(before, offset())
            assertEquals(bounds, card.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            assertEquals(position, gear().getUnclippedBoundsInRoot())
        }
    }

    @Test fun phonePortrait() = fixedHeader("phone", 1f)
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun phoneLandscape() = fixedHeader("wide", 1f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortrait() = fixedHeader("tablet", 1f)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscape() = fixedHeader("tablet-wide", 1f)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun phoneLarge() = fixedHeader("phone-large", 2f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun phoneLandscapeLarge() = fixedHeader("wide-large", 2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = fixedHeader("tablet-large", 2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun tabletLandscapeLarge() = fixedHeader("tablet-wide-large", 2f)

    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi")
    fun narrowPhoneLarge() = fixedHeader("narrow-large", 2f)

    private fun checkListMessages(scale: Float, finnish: Boolean = true) {
        val state = launch(scale, count = 1)
        val choose = if (finnish) "Valitse rutiini." else "Choose a routine."
        val empty = if (finnish) "Ei näytettäviä rutiineja." else "No routines to show."
        val noOthers = if (finnish) "Ei muita näytettäviä rutiineja." else "No other routines to show."
        val manage = if (finnish) "Hallitse rutiineja" else "Manage routines"
        val resume = if (finnish) "Jatka askeleesta 2" else "Continue from step 2"

        fun message(expected: String) {
            for (other in listOf(choose, empty, noOthers) - expected) {
                compose.onNodeWithText(other).assertDoesNotExist()
            }
            val label = compose.onNodeWithText(expected).performScrollTo().assertIsDisplayed().assertHasNoClickAction()
            checkTextFits(label)
            gear().assertIsDisplayed()
        }

        message(choose)
        compose.onNodeWithText("Routine 1").performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithContentDescription(manage).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        back()
        compose.runOnIdle { state.updateShowExampleRoutines(false) }
        message(empty)
        compose.onNodeWithText("Routine 1").assertDoesNotExist()
        compose.runOnIdle { state.updateShowExampleRoutines(true) }
        message(choose)

        // The only visible routine moves out of the list and into the paused card.
        compose.runOnIdle {
            state.startRoutine("sample-1")
            state.done()
            state.confirmPause()
        }
        val paused = requireNotNull(state.activeSession)
        message(noOthers)
        compose.onNodeWithText("Routine 1").assertDoesNotExist()
        compose.onNodeWithText(resume).performScrollTo().assertIsDisplayed().performClick()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(paused, state.activeSession)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun phoneMessages() = checkListMessages(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun wideMessages() = checkListMessages(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletMessages() = checkListMessages(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun wideTabletMessages() = checkListMessages(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun largePhoneMessages() = checkListMessages(2f)
    @Test @Config(qualifiers = "fi-w832dp-h320dp-land-mdpi") fun largeWideMessages() = checkListMessages(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun largeTabletMessages() = checkListMessages(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun largeWideTabletMessages() = checkListMessages(2f)
    @Test fun englishMessages() = checkListMessages(1f, finnish = false)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun hiddenPausedExampleCanStillResumeWithoutOfferingAChoice() {
        val state = launch(2f, count = 2)
        compose.runOnIdle { assertTrue(state.openHomeWithPausedSession("sample-2", 3)) }
        val paused = requireNotNull(state.activeSession)
        compose.onNodeWithText("Valitse rutiini.").assertIsDisplayed()
        compose.onNodeWithText("Routine 1").performScrollTo().assertHasClickAction()
        compose.runOnIdle {
            state.updateShowExampleRoutines(false)
            state.updateAllowRoutineEditing(false)
        }
        compose.onNodeWithText("Valitse rutiini.").assertDoesNotExist()
        compose.onNodeWithText("Routine 1").assertDoesNotExist()
        compose.onNodeWithText("Ei muita näytettäviä rutiineja.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Hallitse rutiineja").assertDoesNotExist()
        gear().assertIsDisplayed()
        compose.onNodeWithText("Jatka askeleesta 3").performScrollTo().performClick()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(paused, state.activeSession)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun hidingExamplesClampsTheOffsetAndKeepsSettingsAvailableOnEmptyHome() {
        val state = launch(2f)
        compose.onNodeWithText("Routine 24").performScrollTo()
        assertTrue(offset() > 0f)
        compose.onNodeWithContentDescription("Asetukset").performClick()
        compose.onNodeWithTag("settings-home").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Näytä esimerkkirutiinit, Päällä").performScrollTo().performClick()
        back()
        back()
        assertFalse(state.homeSettings.showExampleRoutines)
        assertEquals(0f, offset())
        compose.onNodeWithText("Valitse rutiini.").assertDoesNotExist()
        compose.onNodeWithText("Ei näytettäviä rutiineja.").assertIsDisplayed()
        gear().assertIsDisplayed().performClick()
        assertEquals(AppScreen.Settings, state.screen)
    }

    @Test fun pausedRunSurvivesSettingsAndReturningFromTheRunnerShowsItAtTheTop() {
        val state = launch(1f)
        compose.runOnIdle { assertTrue(state.openHomeWithPausedSession("sample-2", 3)) }
        val paused = state.activeSession
        compose.onNodeWithText("Routine 16").performScrollTo()
        val before = offset()
        assertTrue(before > 0f)
        gear().performClick()
        compose.onNodeWithTag("settings-privacy").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        back()
        back()
        assertEquals(before, offset())
        assertEquals(paused, state.activeSession)
        compose.onNodeWithText("Continue from step 3").performScrollTo().performClick()
        assertEquals(AppScreen.Runner, state.screen)
        compose.runOnIdle {
            state.done()
            state.confirmPause()
        }
        assertEquals(0f, offset())
        compose.onNodeWithText("Paused routine, Routine 2. Step 4 of 8").assertIsDisplayed()
    }

    @Test fun editingActionOpensManagementAndDisappearsWhenEditingIsTurnedOff() {
        val state = launch(1f)
        edit().performClick()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        back()
        gear().performClick()
        repeat(3) { compose.onNodeWithTag("settings-title").performSemanticsAction(SemanticsActions.OnClick) { it() } }
        compose.onNodeWithContentDescription("Allow editing, On").performScrollTo().performClick()
        back()
        back()
        edit().assertDoesNotExist()
        gear().assertIsDisplayed().performClick()
        assertEquals(AppScreen.Settings, state.screen)
    }
}
