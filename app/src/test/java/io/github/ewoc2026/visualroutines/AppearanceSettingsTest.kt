package io.github.ewoc2026.visualroutines

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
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
import io.github.ewoc2026.visualroutines.ui.theme.ThemePalette
import io.github.ewoc2026.visualroutines.ui.theme.colorsForPalette
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses the real app root and stored choices; it never injects a rendered palette. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppearanceSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val application get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private fun freshState() = testState(
        application, application.routineRepository,
        SharedPreferencesSettingsStore(application),
    )
    private val optionTags = listOf("appearance-system", "appearance-light", "appearance-dark", "dark-style-standard", "dark-style-black")
    private var inputModeManager: InputModeManager? = null
    private var backDispatcher: OnBackPressedDispatcher? = null

    private fun themeSummary(mode: AppearanceMode): String = application.getString(
        R.string.appearance_summary,
        application.getString(when (mode) {
            AppearanceMode.System -> R.string.appearance_system
            AppearanceMode.Light -> R.string.appearance_light
            AppearanceMode.Dark -> R.string.appearance_dark
        }),
    )

    private fun launch(state: VisualRoutinesState, fontScale: Float = 1f) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            inputModeManager = LocalInputModeManager.current
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                VisualRoutinesApp(state)
            }
        }
    }

    private fun openAppearance() {
        compose.onNodeWithTag("settings-appearance").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("appearance-settings-page").assertExists()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, expected: ThemePalette) {
        val file = File("build/reports/amoled-finalization/$name.png")
        file.parentFile!!.mkdirs()
        compose.onRoot().captureRoboImage(file.absolutePath, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        assertEquals(name, colorsForPalette(expected).background.toArgb(), bitmap.getPixel(1, bitmap.height - 2))
        bitmap.recycle()
    }

    private fun checkLayout(name: String, fontScale: Float = 1f) {
        val state = freshState().apply {
            updateDarkThemeStyle(DarkThemeStyle.Black)
            openSettings()
        }
        launch(state, fontScale)
        for ((mode, palette) in listOf(AppearanceMode.Light to ThemePalette.Light, AppearanceMode.Dark to ThemePalette.Black)) {
            compose.runOnIdle { state.updateAppearanceMode(mode) }
            compose.onNodeWithText(themeSummary(mode)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(application.getString(R.string.appearance_language_device).replace(" · ", ", "))
                .performScrollTo().assertIsDisplayed()
            openAppearance()
            compose.onNodeWithText(application.getString(R.string.theme_title)).performScrollTo().assertIsDisplayed()
            capture("$name-${palette.name}-top", palette)
            compose.onNodeWithContentDescription(application.getString(R.string.back_action)).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            for (tag in optionTags) {
                compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
            }
            compose.onNodeWithTag("dark-style-black").assertIsSelected()
            compose.onNodeWithText(application.getString(R.string.dark_theme_style_description)).performScrollTo().assertIsDisplayed()
            capture("$name-${palette.name}-style", palette)
            compose.onNodeWithTag("app-language").performScrollTo().assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).assertHasClickAction().assertIsEnabled()
                .assertTextEquals(application.getString(R.string.app_language_title),
                    application.getString(R.string.app_language_device))
            assertTextFits("$name-${palette.name}-page")
            compose.onNodeWithContentDescription(application.getString(R.string.back_action)).performClick()
            compose.onNodeWithText(themeSummary(mode)).assertIsDisplayed()
            compose.onNodeWithTag("settings-home").performScrollTo().assertIsDisplayed().assertHasClickAction()
            compose.onNodeWithText(application.getString(R.string.home_settings_summary)).assertIsDisplayed()
            compose.onNodeWithContentDescription("Allow editing, On").assertDoesNotExist()
            for (label in listOf(R.string.privacy_policy_title, R.string.feedback_title)) {
                compose.onNodeWithText(application.getString(label)).performScrollTo().assertIsDisplayed().assertHasClickAction()
            }
            capture("$name-${palette.name}-actions", palette)
            assertTextFits("$name-${palette.name}-settings")
        }
    }

    private fun assertTextFits(name: String) {
        // Inspect all text layout results, including off-screen composed content.
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
                results.forEach { result ->
                    val message = "$name: ${result.layoutInput.text}"
                    // The semantics result can retain the paragraph's available width while
                    // size uses the shorter text width. Check actual lines, not that container.
                    assertTrue(message, result.multiParagraph.height <= result.size.height + 1f)
                    repeat(result.lineCount) { line ->
                        assertFalse(message, result.isLineEllipsized(line))
                        assertTrue(message, result.getLineLeft(line) >= -1f)
                        assertTrue(message, result.getLineRight(line) <= result.size.width + 1f)
                    }
                }
            }
    }

    @Test fun phonePortrait() = checkLayout("phone-portrait")
    @Test @Config(qualifiers = "w832dp-h384dp-notnight-mdpi") fun phoneLandscape() = checkLayout("phone-landscape")
    @Test @Config(qualifiers = "w800dp-h1280dp-notnight-mdpi") fun tabletPortrait() = checkLayout("tablet-portrait")
    @Test @Config(qualifiers = "w1280dp-h800dp-notnight-mdpi") fun tabletLandscape() = checkLayout("tablet-landscape")
    @Test fun phoneLargeText() = checkLayout("phone-large", 2f)
    @Test @Config(qualifiers = "w832dp-h384dp-notnight-mdpi") fun phoneLandscapeLargeText() = checkLayout("phone-landscape-large", 2f)
    @Test @Config(qualifiers = "w800dp-h1280dp-notnight-mdpi") fun tabletLargeText() = checkLayout("tablet-large", 2f)
    @Test @Config(qualifiers = "w1280dp-h800dp-notnight-mdpi") fun tabletLandscapeLargeText() = checkLayout("tablet-landscape-large", 2f)

    private fun checkFinnishLayout(name: String, fontScale: Float = 1f) {
        assertEquals("Ulkoasu", application.getString(R.string.appearance_title))
        checkLayout("fi-$name", fontScale)
    }

    @Test
    @Config(qualifiers = "fi-w360dp-h720dp-notnight-mdpi")
    fun finnishFocusedSummaryAtLargeText() {
        val state = freshState().apply { updateAllowRoutineEditing(false); openSettings() }
        launch(state, fontScale = 2f)
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        val row = compose.onNodeWithTag("settings-appearance").performScrollTo()
        row.performSemanticsAction(SemanticsActions.RequestFocus)
        row.assertIsFocused()
        // Text layout bounds alone cannot detect clipping by an ancestor's rounded shape.
        val baseline = File("src/test/screenshots/io.github.ewoc2026.visualroutines.AppearanceSettingsTest.finnishFocusedSummaryAtLargeText.png")
        compose.onRoot().captureRoboImage(baseline.absolutePath)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-notnight-mdpi") fun finnishPhonePortrait() = checkFinnishLayout("phone-portrait")
    @Test @Config(qualifiers = "fi-w832dp-h384dp-notnight-mdpi") fun finnishPhoneLandscape() = checkFinnishLayout("phone-landscape")
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-notnight-mdpi") fun finnishTabletPortrait() = checkFinnishLayout("tablet-portrait")
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-notnight-mdpi") fun finnishTabletLandscape() = checkFinnishLayout("tablet-landscape")
    @Test @Config(qualifiers = "fi-w360dp-h720dp-notnight-mdpi") fun finnishPhoneLargeText() = checkFinnishLayout("phone-large", 2f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-notnight-mdpi") fun finnishPhoneLandscapeLargeText() = checkFinnishLayout("phone-landscape-large", 2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-notnight-mdpi") fun finnishTabletLargeText() = checkFinnishLayout("tablet-large", 2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-notnight-mdpi") fun finnishTabletLandscapeLargeText() = checkFinnishLayout("tablet-landscape-large", 2f)

    @Test
    @Config(qualifiers = "fi-w360dp-h720dp-notnight-mdpi")
    fun finnishSummaryAndBothBackRoutesKeepTheOpeningRowReachableAtLargeText() {
        val state = freshState().apply { openSettings() }
        launch(state, fontScale = 2f)
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        for (editing in listOf(true, false)) {
            compose.runOnIdle { state.updateAllowRoutineEditing(editing) }
            for (systemBack in listOf(false, true)) for (mode in AppearanceMode.entries) {
                val entry = compose.onNodeWithTag("settings-appearance").performScrollTo()
                entry.performSemanticsAction(SemanticsActions.RequestFocus)
                entry.performClick()
                compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true).assertCountEquals(2)
                compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected), useUnmergedTree = true).assertCountEquals(5)
                compose.onNodeWithText("Seuraa laitteen teemaa").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("Follow your device’s theme.").assertDoesNotExist()
                compose.onNodeWithTag("appearance-${mode.name.lowercase()}").performScrollTo().performClick()
                compose.onNodeWithTag("dark-style-black").performScrollTo().performClick().assertIsSelected()
                compose.onNodeWithText("Käytössä vain tummassa teemassa.").performScrollTo().assertIsDisplayed()
                assertTextFits("fi-return-$editing-$systemBack-$mode")
                if (systemBack) compose.runOnIdle { requireNotNull(backDispatcher).onBackPressed() }
                else compose.onNodeWithContentDescription("Takaisin").performClick()
                entry.assertIsDisplayed().assertIsFocused()
                compose.onNodeWithText(themeSummary(mode)).assertIsDisplayed()
                assertTextFits("fi-settings-$editing-$systemBack-$mode")
                if (!editing && systemBack) {
                    capture("fi-settings-summary-${mode.name}", if (mode == AppearanceMode.Dark) ThemePalette.Black else ThemePalette.Light)
                }
                assertEquals(AppScreen.Settings, state.screen)
                assertEquals(HomeSettings(true, editing, mode, DarkThemeStyle.Black), freshState().homeSettings)
            }
        }
    }

    @Test fun choiceRowsExposeOneSelectionAndAllowDarkStylePreselectionInLight() {
        val state = freshState().apply { updateAllowRoutineEditing(false); openSettings() }
        launch(state)
        openAppearance()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected), useUnmergedTree = true).assertCountEquals(5)
        compose.onNodeWithTag("appearance-system").assertIsSelected()
        compose.onNodeWithTag("dark-style-black").performScrollTo().assertIsEnabled().performClick().assertIsSelected()
        capture("system-light-black-preselected", ThemePalette.Light)
        assertEquals(DarkThemeStyle.Black, freshState().homeSettings.darkThemeStyle)
        compose.onNodeWithTag("appearance-light").performScrollTo().performClick()
        compose.onNodeWithTag("dark-style-black").assertIsSelected().assertIsEnabled()
        compose.onNodeWithTag("dark-style-standard").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("dark-style-black").assertIsNotSelected()
        assertEquals(HomeSettings(true, false, AppearanceMode.Light, DarkThemeStyle.Standard), freshState().homeSettings)
        capture("fixed-light-standard-preselected", ThemePalette.Light)
        compose.onNodeWithTag("dark-style-black").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("dark-style-standard").assertIsNotSelected()
        assertEquals(HomeSettings(true, false, AppearanceMode.Light, DarkThemeStyle.Black), freshState().homeSettings)
        capture("fixed-light-black-preselected", ThemePalette.Light)
        compose.onNodeWithTag("appearance-dark").performScrollTo().performClick()
        compose.onNodeWithTag("dark-style-black").assertIsEnabled().assertIsSelected()
        capture("fixed-dark-black", ThemePalette.Black)
        compose.onNodeWithTag("dark-style-standard").performScrollTo().performClick()
        capture("fixed-dark-standard", ThemePalette.Dark)
        compose.onNodeWithTag("appearance-system").performScrollTo().performClick()
        capture("returned-to-system-light", ThemePalette.Light)
        assertFalse(freshState().homeSettings.allowRoutineEditing)
        assertEquals(AppScreen.AppearanceSettings, state.screen)
    }

    @Test fun systemChangesRecolorAndFixedModesIgnoreThemWithoutResettingProgress() {
        val state = freshState().apply {
            openHomeWithPausedSession("prepare-for-exercise", 2)
            updateDarkThemeStyle(DarkThemeStyle.Black)
        }
        val progress = state.activeSession
        val configuration = mutableStateOf(Configuration(application.resources.configuration))
        compose.setContent { CompositionLocalProvider(LocalConfiguration provides configuration.value) { VisualRoutinesApp(state) } }
        fun system(dark: Boolean) = compose.runOnIdle {
            configuration.value = Configuration(configuration.value).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
        }
        system(false); capture("system-sequence-light", ThemePalette.Light)
        system(true); capture("system-sequence-black", ThemePalette.Black)
        compose.runOnIdle { state.updateAppearanceMode(AppearanceMode.Light) }
        capture("fixed-light-system-dark", ThemePalette.Light)
        compose.runOnIdle { state.updateDarkThemeStyle(DarkThemeStyle.Standard) }
        capture("fixed-light-new-style-system-dark", ThemePalette.Light)
        system(false); capture("fixed-light-system-light", ThemePalette.Light)
        compose.runOnIdle { state.updateAppearanceMode(AppearanceMode.Dark) }
        capture("fixed-standard-system-light", ThemePalette.Dark)
        system(true); capture("fixed-standard-system-dark", ThemePalette.Dark)
        compose.runOnIdle { state.updateAppearanceMode(AppearanceMode.System) }
        capture("resumed-system-dark-new-style", ThemePalette.Dark)
        system(false); capture("resumed-system-following", ThemePalette.Light)
        system(true); capture("resumed-system-dark", ThemePalette.Dark)
        assertEquals(DarkThemeStyle.Standard, freshState().homeSettings.darkThemeStyle)
        assertEquals(progress, state.activeSession)
        assertEquals(progress, freshState().activeSession)
    }

    @Test fun selectedRowFocusAndScrollSurviveStyleChangesInEveryMode() {
        val state = freshState().apply { openSettings() }
        launch(state)
        openAppearance()
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        for (mode in AppearanceMode.entries) {
            compose.runOnIdle { state.updateAppearanceMode(mode) }
            for (tag in listOf("dark-style-black", "dark-style-standard")) {
                val row = compose.onNodeWithTag(tag).performScrollTo()
                row.performSemanticsAction(SemanticsActions.RequestFocus)
                row.assertIsFocused()
                val before = row.fetchSemanticsNode().boundsInRoot
                row.performClick()
                row.assertIsFocused().assertIsSelected()
                assertEquals(before, row.fetchSemanticsNode().boundsInRoot)
                assertEquals(AppScreen.AppearanceSettings, state.screen)
            }
        }
    }

    @Test fun realPreferenceChangesAndSavedStateRestorationKeepEditorTextAndPausedProgress() {
        var state = freshState().apply {
            openHomeWithPausedSession("prepare-for-exercise", 2)
            openCreateRoutine(CreateRoutineDraft("Draft", listOf(RoutineStepContent("Keep the cloth."))))
        }
        val progress = state.activeSession
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VisualRoutinesApp(state) }
        compose.onNodeWithText("Routine name").performTextReplacement("Retained draft")
        compose.runOnIdle {
            state.updateDarkThemeStyle(DarkThemeStyle.Black)
            state.updateAppearanceMode(AppearanceMode.Dark)
        }
        compose.onNodeWithText("Retained draft").assertExists()
        compose.runOnIdle { state = freshState() }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Retained draft").assertExists()
        assertEquals(progress, state.activeSession)
        assertEquals(DarkThemeStyle.Black, state.homeSettings.darkThemeStyle)
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Leave without saving").performScrollTo().performClick()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(progress, state.activeSession)
    }

    @Test fun selectedModeSummaryAndBothBackRoutesWorkWithEditingOnAndOff() {
        val state = freshState().apply { openSettings() }
        launch(state, fontScale = 2f)
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        for (editing in listOf(true, false)) {
            compose.runOnIdle { state.updateAllowRoutineEditing(editing) }
            for (systemBack in listOf(false, true)) for (mode in AppearanceMode.entries) {
                val entry = compose.onNodeWithTag("settings-appearance").performScrollTo()
                entry.performSemanticsAction(SemanticsActions.RequestFocus)
                val before = entry.fetchSemanticsNode().boundsInRoot
                val scrollBefore = compose.onNodeWithTag("settings-content").fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange].value()
                entry.performClick()
                compose.onNodeWithTag("appearance-${mode.name.lowercase()}").performScrollTo().performClick()
                compose.onNodeWithTag("dark-style-black").performScrollTo().performClick().assertIsSelected()
                assertEquals(AppScreen.AppearanceSettings, state.screen)
                assertEquals(HomeSettings(true, editing, mode, DarkThemeStyle.Black), freshState().homeSettings)
                if (systemBack) compose.runOnIdle { requireNotNull(backDispatcher).onBackPressed() }
                else compose.onNodeWithContentDescription("Back").performClick()
                entry.assertIsDisplayed().assertIsFocused()
                compose.onNodeWithText("Theme: ${mode.name}").assertIsDisplayed()
                assertEquals(before, entry.fetchSemanticsNode().boundsInRoot)
                assertEquals(scrollBefore, compose.onNodeWithTag("settings-content").fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange].value())
                assertEquals(AppScreen.Settings, state.screen)
            }
        }
    }

    @Test fun systemSummaryTracksTheChoiceWhileTheDeviceChangesTheEffectivePalette() {
        val state = freshState().apply {
            updateAllowRoutineEditing(false)
            updateDarkThemeStyle(DarkThemeStyle.Black)
            openSettings()
        }
        val saved = state.homeSettings
        val configuration = mutableStateOf(Configuration(application.resources.configuration))
        compose.setContent { CompositionLocalProvider(LocalConfiguration provides configuration.value) { VisualRoutinesApp(state) } }
        for (dark in listOf(false, true, false)) {
            compose.runOnIdle {
                configuration.value = Configuration(configuration.value).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
            }
            compose.onNodeWithText("Theme: System").assertIsDisplayed()
            capture("settings-system-summary-$dark", if (dark) ThemePalette.Black else ThemePalette.Light)
            openAppearance()
            compose.onNodeWithTag("appearance-system").assertIsSelected()
            compose.onNodeWithTag("dark-style-black").performScrollTo().assertIsSelected()
            compose.onNodeWithContentDescription("Back").performClick()
            assertEquals(saved, freshState().homeSettings)
        }
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-notnight-mdpi")
    fun savedUiStateKeepsAppearanceScrollAndItsSettingsReturn() {
        val state = freshState().apply { openSettings() }
        RuntimeEnvironment.setFontScale(2f)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        val entry = compose.onNodeWithTag("settings-appearance").performScrollTo()
        val settingsPosition = entry.fetchSemanticsNode().boundsInRoot
        entry.performClick()
        compose.onNodeWithTag("appearance-dark").performScrollTo().performClick()
        val black = compose.onNodeWithTag("dark-style-black").performScrollTo().performClick()
        val pagePosition = black.fetchSemanticsNode().boundsInRoot
        val pageScroll = compose.onNodeWithTag("appearance-settings-page").fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue(pageScroll > 0)
        restoration.emulateSavedInstanceStateRestore()
        black.assertIsDisplayed().assertIsSelected()
        assertEquals(pagePosition, black.fetchSemanticsNode().boundsInRoot)
        assertEquals(pageScroll, compose.onNodeWithTag("appearance-settings-page").fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value())
        compose.onNodeWithContentDescription("Back").performClick()
        entry.assertIsDisplayed()
        compose.onNodeWithText("Theme: Dark").assertIsDisplayed()
        assertEquals(settingsPosition, entry.fetchSemanticsNode().boundsInRoot)
    }
}
