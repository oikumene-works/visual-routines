package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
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
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local layout, persistence and navigation evidence; not a device or TalkBack trial. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeSettingsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var inputModeManager: InputModeManager? = null
    private var backDispatcher: OnBackPressedDispatcher? = null

    private fun freshState() = testState(
        app, app.routineRepository, SharedPreferencesSettingsStore(app),
    )

    private fun launch(fontScale: Float = 1f, state: VisualRoutinesState = freshState()): VisualRoutinesState {
        state.openSettings()
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            inputModeManager = LocalInputModeManager.current
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                VisualRoutinesApp(state)
            }
        }
        return state
    }

    private fun openHomeSettings() {
        compose.onNodeWithTag("settings-home").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("home-settings-page").assertExists()
    }

    private fun exampleSwitchDescription(checked: Boolean): String =
        "${app.getString(R.string.show_example_routines)}, ${app.getString(if (checked) R.string.setting_on else R.string.setting_off)}"

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_HOME_SETTINGS_PREVIEWS") == "1") {
            val file = File("build/reports/home-settings/$name.png")
            file.parentFile!!.mkdirs()
            compose.onRoot().captureRoboImage(file.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        }
    }

    private fun layout(name: String, fontScale: Float = 1f) {
        val state = launch(fontScale)
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        for (mode in listOf(AppearanceMode.Light, AppearanceMode.Dark)) {
            compose.runOnIdle {
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
                state.updateAppearanceMode(mode)
            }
            val entry = compose.onNodeWithTag("settings-home").performScrollTo()
            entry.performSemanticsAction(SemanticsActions.RequestFocus)
            openHomeSettings()
            compose.onNodeWithText(app.getString(R.string.home_settings_title)).assertIsDisplayed()
            compose.onNodeWithText(app.getString(R.string.home_settings_intro)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription(app.getString(R.string.back_action)).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertCountEquals(1)
            compose.onNodeWithContentDescription(exampleSwitchDescription(true))
                .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
            compose.onNodeWithContentDescription(exampleSwitchDescription(false)).assertIsDisplayed()
            assertFalse(freshState().homeSettings.showExampleRoutines)
            capture("$name-${mode.name}-off")
            compose.onNodeWithContentDescription(exampleSwitchDescription(false)).performClick()
            assertTrue(freshState().homeSettings.showExampleRoutines)
            capture("$name-${mode.name}")
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                .fetchSemanticsNodes().forEach { node ->
                    val results = mutableListOf<TextLayoutResult>()
                    node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
                    results.forEach { result ->
                        val message = "$name/${mode.name}: ${result.layoutInput.text}"
                        assertTrue(message, result.multiParagraph.height <= result.size.height + 1f)
                        repeat(result.lineCount) { line ->
                            assertFalse(message, result.isLineEllipsized(line))
                            assertTrue(message, result.getLineLeft(line) >= -1f)
                            assertTrue(message, result.getLineRight(line) <= result.size.width + 1f)
                        }
                    }
                }
            if (mode == AppearanceMode.Dark) compose.runOnIdle { requireNotNull(backDispatcher).onBackPressed() }
            else compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
            entry.assertIsDisplayed().assertIsFocused()
            compose.onNodeWithText(app.getString(R.string.home_settings_summary)).assertIsDisplayed()
            capture("$name-${mode.name}-return")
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

    @Test fun visibilityPersistsWithoutChangingPersonalRoutinesOrUnfinishedProgress() {
        val personalId = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(personalId, "My own routine", listOf(RoutineStepContent("A step.")))
        val state = freshState().apply { openHomeWithPausedSession("prepare-for-exercise", 2) }
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val catalogBefore = catalog.readBytes()
        val progress = state.activeSession
        val sessionBefore = app.savedRuns()
        launch(state = state)
        openHomeSettings()
        compose.onNodeWithContentDescription("Show example routines, On").performClick()
        compose.onNodeWithContentDescription("Show example routines, Off").assertIsDisplayed()
        assertEquals(listOf(personalId), state.homeRoutines.map { it.id })
        assertEquals(state.homeRoutines, freshState().homeRoutines)
        assertEquals(progress, freshState().activeSession)
        assertEquals(sessionBefore, app.savedRuns())
        assertArrayEquals(catalogBefore, catalog.readBytes())
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Example routines").assertIsDisplayed()
        openHomeSettings()
        compose.onNodeWithContentDescription("Show example routines, Off").performClick()
        assertEquals(state.routines, freshState().homeRoutines)
        assertEquals(progress, freshState().activeSession)
        assertArrayEquals(catalogBefore, catalog.readBytes())
    }

    @Test fun disablingEditingHidesTheEntryAndRevokesAnOpenPageWhileRetainingVisibility() {
        val state = launch()
        openHomeSettings()
        compose.onNodeWithContentDescription("Show example routines, On").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        repeat(3) { compose.onNodeWithTag("settings-title").performClick() }
        val editing = compose.onNodeWithContentDescription("Allow editing, On").performScrollTo()
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        editing.performSemanticsAction(SemanticsActions.RequestFocus)
        editing.performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithTag("settings-home").assertDoesNotExist()
        compose.onNodeWithText("Example routines").assertDoesNotExist()
        assertEquals(HomeSettings(false, false), freshState().homeSettings)
        repeat(3) { compose.onNodeWithTag("settings-title").performClick() }
        compose.onNodeWithContentDescription("Allow editing, Off").performSemanticsAction(SemanticsActions.RequestFocus).performClick()
        compose.onNodeWithContentDescription("Allow editing, On").assertIsFocused()
        compose.onNodeWithContentDescription("Back").performClick()
        openHomeSettings()
        compose.onNodeWithContentDescription("Show example routines, Off").assertIsDisplayed()
        compose.runOnIdle { state.updateAllowRoutineEditing(false) }
        compose.onNodeWithTag("home-settings-page").assertDoesNotExist()
        compose.onNodeWithTag("settings-home").assertDoesNotExist()
        assertEquals(AppScreen.Settings, state.screen)
        assertTrue(freshState().homeRoutines.isEmpty())
    }

    @Test fun bothBackActionsRestoreTheOpeningRowAcrossDifferentSubpages() {
        val state = launch(fontScale = 2f)
        for (systemBack in listOf(false, true)) {
            for (tag in listOf("settings-home", "settings-appearance", "settings-guide", "settings-privacy", "settings-error-log", "settings-feedback", "settings-home")) {
                val entry = compose.onNodeWithTag(tag).performScrollTo()
                compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
                entry.performSemanticsAction(SemanticsActions.RequestFocus)
                val before = entry.fetchSemanticsNode().boundsInRoot
                val scrollBefore = compose.onNodeWithTag("settings-content").fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange].value()
                entry.performClick()
                if (systemBack) compose.runOnIdle { requireNotNull(backDispatcher).onBackPressed() }
                else compose.onNodeWithContentDescription("Back").performClick()
                entry.assertIsDisplayed().assertIsFocused()
                assertEquals(before, entry.fetchSemanticsNode().boundsInRoot)
                assertEquals(scrollBefore, compose.onNodeWithTag("settings-content").fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange].value())
                assertEquals(AppScreen.Settings, state.screen)
            }
        }
    }

    @Test @Config(qualifiers = "w832dp-h960dp-notnight-mdpi")
    fun touchReturnRevealsTheOpeningRowAfterTheWindowShrinks() {
        val state = freshState().apply { openSettings() }
        val short = mutableStateOf(false)
        val restoration = StateRestorationTester(compose)
        RuntimeEnvironment.setFontScale(2f)
        restoration.setContent {
            inputModeManager = LocalInputModeManager.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Box(Modifier.height(if (short.value) 384.dp else 960.dp)) {
                    VisualRoutinesApp(state)
                }
            }
        }
        assertEquals(InputMode.Touch, requireNotNull(inputModeManager).inputMode)
        for (page in listOf("appearance", "home", "guide", "privacy", "error-log", "feedback")) {
            val row = compose.onNodeWithTag("settings-$page")
            row.performScrollTo().performClick()
            compose.runOnIdle { short.value = true }
            restoration.emulateSavedInstanceStateRestore()
            compose.onNodeWithContentDescription("Back").performClick()
            row.assertWholeRowVisible()

            // Once the user moves away, recreating the list must not scroll back again.
            val guidance = compose.onNodeWithTag("editing-access-guidance").performScrollTo()
            val before = guidance.fetchSemanticsNode().boundsInRoot
            restoration.emulateSavedInstanceStateRestore()
            assertEquals(before, guidance.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            compose.runOnIdle { short.value = false }
        }
    }

    @Test fun savedUiStateKeepsTheHomePageAndItsReturnTarget() {
        val state = freshState().apply { openSettings() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VisualRoutinesApp(state) }
        val entry = compose.onNodeWithTag("settings-home").performScrollTo()
        val before = entry.fetchSemanticsNode().boundsInRoot
        entry.performClick()
        compose.onNodeWithContentDescription("Show example routines, On").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Show example routines, Off").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        entry.assertIsDisplayed()
        assertEquals(before, entry.fetchSemanticsNode().boundsInRoot)
    }
}
