package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local event, persistence and layout evidence; not physical touch or TalkBack validation. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditingSettingsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var inputMode: InputModeManager? = null
    private var back: OnBackPressedDispatcher? = null
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }
    private fun freshState() = testState(
        app, app.routineRepository, SharedPreferencesSettingsStore(app),
    )
    private fun launch(state: VisualRoutinesState = freshState(), fontScale: Float = 1f): VisualRoutinesState {
        state.openSettings()
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            inputMode = LocalInputModeManager.current
            back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) { VisualRoutinesApp(state) }
        }
        return state
    }
    private fun title() = compose.onNodeWithTag("settings-title")
    private fun activate(times: Int = 3) {
        repeat(times) { title().performSemanticsAction(SemanticsActions.OnClick) { it() } }
    }
    private fun returnToSettings() = compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
    private fun editingSwitch(enabled: Boolean) = compose.onNodeWithContentDescription(
        "${app.getString(R.string.allow_routine_editing)}, ${app.getString(if (enabled) R.string.setting_on else R.string.setting_off)}",
    )
    private fun scrollValue() = compose.onNodeWithTag("settings-content").fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test fun threeUnhurriedSemanticActivationsOpenWithoutChangingPermission() {
        val state = launch(freshState().apply { updateAllowRoutineEditing(false) })
        val saved = state.homeSettings
        title().assertHeightIsAtLeast(48.dp).assertHasClickAction()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        repeat(2) {
            activate(1)
            compose.mainClock.advanceTimeBy(60_000)
            assertEquals(AppScreen.Settings, state.screen)
            compose.onNodeWithContentDescription("Allow editing, Off").assertDoesNotExist()
            compose.onNodeWithTag("editing-access-guidance").assertExists()
        }
        activate(1)
        compose.onNodeWithContentDescription("Allow editing, Off").assertIsDisplayed()
        assertEquals(saved, freshState().homeSettings)
        returnToSettings()
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        activate(1)
        assertEquals(AppScreen.EditingSettings, state.screen)
    }

    @Test fun pointerTapsWorkAndAnOutsideTapResetsEvenOnAnEmptyHeaderArea() {
        val state = launch()
        repeat(2) { title().performTouchInput { click() } }
        val titleY = title().fetchSemanticsNode().boundsInRoot.center.y
        compose.onRoot().performTouchInput { click(Offset(width - 4f, titleY)) }
        repeat(2) { title().performTouchInput { click() } }
        assertEquals(AppScreen.Settings, state.screen)
        title().performTouchInput { click() }
        assertEquals(AppScreen.EditingSettings, state.screen)
    }

    @Test fun scrollingAndGuidanceChoiceResetTheSequence() {
        val state = launch(fontScale = 2f)
        activate(2)
        compose.onNodeWithTag("settings-content").performTouchInput { swipeUp() }
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        assertTrue(scrollValue() > 0)
        compose.onNodeWithTag("settings-content")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        assertEquals(0f, scrollValue())
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        activate(1)
        returnToSettings()
        compose.onNodeWithTag("editing-access-repeat").performScrollTo()
        activate(2)
        compose.onNodeWithTag("editing-access-repeat").performSemanticsAction(SemanticsActions.OnClick) { it() }
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        activate(1)
        assertEquals(AppScreen.EditingSettings, state.screen)
    }

    @Test fun leavingSettingsOrTheAppResetsTheSequence() {
        val state = launch()
        activate(2)
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        returnToSettings()
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        returnToSettings()
        compose.runOnIdle { state.openSettings() }
        activate(2)
        assertEquals(AppScreen.Settings, state.screen)
        activate(1)
        assertEquals(AppScreen.EditingSettings, state.screen)
    }

    @Test fun guidanceChoicesCloseNowAndOnlyRepeatAtTheNextVisit() {
        val state = launch()
        compose.onNodeWithTag("editing-access-repeat").performScrollTo().performClick()
        compose.onNodeWithTag("editing-access-guidance").assertDoesNotExist()
        activate()
        returnToSettings()
        compose.onNodeWithTag("editing-access-guidance").assertDoesNotExist()
        returnToSettings()
        compose.runOnIdle { state.openSettings() }
        compose.onNodeWithTag("editing-access-guidance").assertExists()
        assertTrue(freshState().showEditingAccessGuidance)
        compose.onNodeWithTag("editing-access-suppress").performScrollTo().performClick()
        compose.onNodeWithTag("editing-access-guidance").assertDoesNotExist()
        returnToSettings()
        compose.runOnIdle { state.openSettings() }
        compose.onNodeWithTag("editing-access-guidance").assertDoesNotExist()
        assertFalse(freshState().showEditingAccessGuidance)
    }

    @Test @Config(qualifiers = "w832dp-h384dp-mdpi")
    fun bothBackRoutesRestoreScrolledSettingsAndTitleInputFocus() {
        val state = launch(fontScale = 2f)
        compose.runOnIdle { assertTrue(requireNotNull(inputMode).requestInputMode(InputMode.Keyboard)) }
        for (systemBack in listOf(false, true)) {
            compose.onNodeWithTag("settings-feedback").performScrollTo()
            val scroll = scrollValue()
            val position = compose.onNodeWithTag("settings-feedback").fetchSemanticsNode().boundsInRoot
            assertTrue(scroll > 0)
            activate()
            compose.onNodeWithTag("editing-tip-heading").performScrollTo()
            if (systemBack) compose.runOnIdle { requireNotNull(back).onBackPressed() }
            else returnToSettings()
            title().assertIsDisplayed().assertIsFocused()
            assertEquals(scroll, scrollValue())
            assertEquals(position, compose.onNodeWithTag("settings-feedback").fetchSemanticsNode().boundsInRoot)
            assertEquals(AppScreen.Settings, state.screen)
        }
    }

    @Test fun ordinaryOffOnOffJourneyPreservesSavedDataAndSwitchFocus() {
        val id = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(id, "My routine", listOf(RoutineStepContent("A step.")))
        val state = freshState().apply {
            openHomeWithPausedSession("prepare-for-exercise", 2)
            updateAppearanceMode(AppearanceMode.Dark)
            updateDarkThemeStyle(DarkThemeStyle.Black)
            updateAllowRoutineEditing(false)
        }
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val bytes = catalog.readBytes()
        val progress = state.activeSession
        val savedProgress = app.savedRuns()
        launch(state)
        compose.onNodeWithTag("editing-access-repeat").performScrollTo().performClick()
        compose.onNodeWithTag("settings-home").assertDoesNotExist()
        activate()
        compose.runOnIdle { assertTrue(requireNotNull(inputMode).requestInputMode(InputMode.Keyboard)) }
        editingSwitch(false)
            .performSemanticsAction(SemanticsActions.RequestFocus).performClick()
        editingSwitch(true).assertIsFocused()
        compose.onNodeWithText(app.getString(R.string.editing_duration)).assertExists()
        assertEquals(AppScreen.EditingSettings, state.screen)
        returnToSettings()
        compose.onNodeWithTag("editing-access-guidance").assertDoesNotExist()
        compose.onNodeWithTag("settings-home").performScrollTo().performClick()
        compose.onNodeWithContentDescription(
            "${app.getString(R.string.show_example_routines)}, ${app.getString(R.string.setting_on)}",
        ).performClick()
        returnToSettings()
        activate()
        editingSwitch(true).performClick()
        compose.onNodeWithText(app.getString(R.string.editing_duration)).assertDoesNotExist()
        compose.onNodeWithTag("editing-tip-heading").performScrollTo().performClick()
        assertFalse(freshState().isTipExpanded(AppTip.Editing))
        returnToSettings()
        compose.onNodeWithTag("settings-home").assertDoesNotExist()
        for (entry in listOf("appearance", "guide", "privacy", "error-log", "feedback")) {
            compose.onNodeWithTag("settings-$entry").performScrollTo().performClick()
            returnToSettings()
        }
        val restored = freshState()
        assertEquals(listOf(id), restored.homeRoutines.map { it.id })
        assertFalse(restored.homeSettings.allowRoutineEditing)
        assertEquals(AppearanceMode.Dark, restored.homeSettings.appearanceMode)
        assertEquals(DarkThemeStyle.Black, restored.homeSettings.darkThemeStyle)
        assertEquals(progress, restored.activeSession)
        assertEquals(savedProgress, app.savedRuns())
        assertArrayEquals(bytes, catalog.readBytes())
    }

    @Test fun savedUiStateKeepsTheEditingPageTipAndReturnWithoutRepeatingGuidance() {
        val state = freshState().apply { openSettings() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VisualRoutinesApp(state) }
        compose.onNodeWithTag("editing-access-repeat").performScrollTo().performClick()
        activate()
        compose.onNodeWithTag("editing-tip-heading").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("editing-tip-heading")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        returnToSettings()
        title().assertIsDisplayed()
        compose.onNodeWithTag("editing-access-guidance").assertDoesNotExist()
        activate()
        compose.onNodeWithTag("editing-tip-heading").performScrollTo().performClick()
        assertTrue(freshState().isTipExpanded(AppTip.Editing))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_EDITING_SETTINGS_PREVIEWS") == "1") {
            val file = File("build/reports/editing-settings/$name.png")
            file.parentFile!!.mkdirs()
            compose.onRoot().captureRoboImage(file.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        }
    }
    private fun textFits(name: String) {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
                results.forEach { result ->
                    val message = "$name: ${result.layoutInput.text}"
                    assertTrue(message, result.multiParagraph.height <= result.size.height + 1f)
                    repeat(result.lineCount) { line ->
                        assertFalse(message, result.isLineEllipsized(line))
                        assertTrue(message, result.getLineLeft(line) >= -1f)
                        assertTrue(message, result.getLineRight(line) <= result.size.width + 1f)
                    }
                }
            }
    }
    private fun layout(name: String, scale: Float = 1f) {
        val state = launch(fontScale = scale)
        for (mode in listOf(AppearanceMode.Light, AppearanceMode.Dark)) {
            compose.runOnIdle {
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
                state.updateAppearanceMode(mode)
            }
            capture("$name-$mode-guidance")
            title().assertTextEquals(app.getString(R.string.settings_title))
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            for (tag in listOf("editing-access-repeat", "editing-access-suppress")) {
                compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            }
            textFits("$name-$mode-guidance")
            activate()
            compose.onNodeWithTag("editing-settings-page").assert(
                SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, app.getString(R.string.editing_settings_title)),
            )
            for (editing in listOf(true, false)) {
                compose.runOnIdle { state.updateAllowRoutineEditing(editing) }
                editingSwitch(editing)
                    .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                capture("$name-$mode-$editing-top")
                compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertCountEquals(1)
                compose.onNodeWithTag("editing-tip-heading").performScrollTo().assertIsDisplayed()
                    .assertHeightIsAtLeast(48.dp)
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, app.getString(R.string.tip_expanded)))
                compose.onNodeWithTag("editing-settings-page")
                    .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
                val body = compose.onNodeWithText(app.getString(R.string.editing_tip_body))
                body.assertIsDisplayed()
                assertTrue(body.fetchSemanticsNode().boundsInRoot.bottom <=
                    compose.onNodeWithTag("editing-settings-page").fetchSemanticsNode().boundsInRoot.bottom + 1f)
                capture("$name-$mode-$editing-tip")
                textFits("$name-$mode-$editing")
            }
            returnToSettings()
            compose.runOnIdle { state.updateAllowRoutineEditing(true) }
            compose.onNodeWithTag("editing-access-repeat").performScrollTo()
        }
    }
    @Test @Config(qualifiers = "w360dp-h720dp-mdpi") fun phonePortrait() = layout("phone-portrait")
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun phoneLandscape() = layout("phone-landscape")
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortrait() = layout("tablet-portrait")
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscape() = layout("tablet-landscape")
    @Test @Config(qualifiers = "w360dp-h720dp-mdpi") fun phoneLargeText() = layout("phone-large", 2f)
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun phoneLandscapeLargeText() = layout("phone-landscape-large", 2f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletLargeText() = layout("tablet-large", 2f)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscapeLargeText() = layout("tablet-landscape-large", 2f)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun finnishPhonePortrait() = layout("fi-phone-portrait")
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun finnishPhoneLandscape() = layout("fi-phone-landscape")
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun finnishTabletPortrait() = layout("fi-tablet-portrait")
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun finnishTabletLandscape() = layout("fi-tablet-landscape")
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun finnishPhoneLargeText() = layout("fi-phone-large", 2f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun finnishPhoneLandscapeLargeText() = layout("fi-phone-landscape-large", 2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun finnishTabletLargeText() = layout("fi-tablet-large", 2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun finnishTabletLandscapeLargeText() = layout("fi-tablet-landscape-large", 2f)

    @Test @Config(qualifiers = "fi")
    fun finnishGuidanceChoicesPreserveRepeatAndSuppression() = guidanceChoicesCloseNowAndOnlyRepeatAtTheNextVisit()

    @Test @Config(qualifiers = "fi")
    fun finnishEditingJourneyPreservesDataAndSwitchFocus() = ordinaryOffOnOffJourneyPreservesSavedDataAndSwitchFocus()

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun finnishBackRoutesRestoreSettingsAndTitleFocus() = bothBackRoutesRestoreScrolledSettingsAndTitleInputFocus()
}
