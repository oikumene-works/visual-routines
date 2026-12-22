package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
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
import org.robolectric.shadows.ShadowLog

/** Local UI, persistence and diagnostic-gate evidence, not device or TalkBack validation. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ErrorLogSettingsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var inputMode: InputModeManager? = null
    private var back: OnBackPressedDispatcher? = null
    private fun freshState() = testState(
        app, app.routineRepository, SharedPreferencesSettingsStore(app),
    )
    private fun launch(state: VisualRoutinesState = freshState(), scale: Float = 1f): VisualRoutinesState {
        state.openSettings()
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            inputMode = LocalInputModeManager.current
            back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return state
    }
    private fun entry() = compose.onNodeWithTag("settings-error-log")
    private fun openPage() = entry().performScrollTo().performClick()
    private fun returnToSettings() = compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
    private fun openEditing() {
        repeat(3) { compose.onNodeWithTag("settings-title").performSemanticsAction(SemanticsActions.OnClick) { it() } }
    }
    private fun switchWithLabel(label: Int, enabled: Boolean) = compose.onNodeWithContentDescription(
        "${app.getString(label)}, ${app.getString(if (enabled) R.string.setting_on else R.string.setting_off)}",
    )
    private fun loggingSwitch(enabled: Boolean) = switchWithLabel(R.string.error_log_enable, enabled)
    private fun loggingState(enabled: Boolean) = app.getString(if (enabled) R.string.error_log_on else R.string.error_log_off)
    private fun help() = compose.onNodeWithTag("error-log-help")
    private fun scrollValue(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange].value()
    private fun settingPreferences() = app.getSharedPreferences("home_settings", Context.MODE_PRIVATE).all.toMap()

    @Test fun switchChangesTheSavedChoiceAndExistingLoggerImmediatelyWithoutDeletingOldEntries() {
        val state = launch()
        val original = state.homeSettings
        val logger = TechnicalErrorLogger(isEnabled = { SharedPreferencesSettingsStore(app).load().technicalErrorLoggingEnabled })
        fun report() = compose.runOnIdle {
            logger.routineSaveFailed(DocumentIoOperation.SYNC, RoutineSaveOutcome.NotCommitted)
        }
        fun entries() = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG)
        assertFalse(original.technicalErrorLoggingEnabled)
        entry().assertTextContains(loggingState(false))
        openPage()
        report()
        assertTrue(entries().isEmpty())
        compose.runOnIdle { assertTrue(requireNotNull(inputMode).requestInputMode(InputMode.Keyboard)) }
        loggingSwitch(false).performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus).performClick()
        loggingSwitch(true).assertIsFocused().assertIsDisplayed()
        assertEquals(original.copy(technicalErrorLoggingEnabled = true), freshState().homeSettings)
        assertEquals(AppScreen.ErrorLogSettings, state.screen)
        report()
        assertEquals("routine_save stage=sync outcome=not_committed", entries().single().msg)
        loggingSwitch(true).performClick()
        loggingSwitch(false).assertIsFocused()
        report()
        assertEquals(1, entries().size)
        assertEquals(original, freshState().homeSettings)
        returnToSettings()
        entry().assertTextContains(loggingState(false))
    }

    @Test fun ordinaryOffHelpRequiresSeparatePermissionAndLoggingActionsAndPreservesData() {
        val id = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(id, "My routine", listOf(RoutineStepContent("A step.")))
        val state = freshState().apply {
            openHomeWithPausedSession("prepare-for-exercise", 2)
            updateShowExampleRoutines(false)
            updateAppearanceMode(AppearanceMode.Dark)
            updateDarkThemeStyle(DarkThemeStyle.Black)
            updateAllowRoutineEditing(false)
        }
        val original = state.homeSettings
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val bytes = catalog.readBytes()
        val progress = state.activeSession
        val savedProgress = app.savedRuns()
        launch(state)
        for (enabled in listOf(false, true)) {
            openPage()
            loggingSwitch(enabled).assertDoesNotExist()
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertCountEquals(0)
            compose.onNodeWithText(app.getString(if (enabled) R.string.error_log_disable_cue else R.string.error_log_enable_cue)).assertExists()
            val saved = settingPreferences()
            help().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, app.getString(R.string.tip_collapsed)))
                .performScrollTo().performClick()
            val lastStep = app.getString(if (enabled) R.string.error_log_help_disable else R.string.error_log_help_enable)
            compose.onNodeWithText(lastStep).performScrollTo().assertIsDisplayed()
            assertEquals(saved, settingPreferences())
            assertEquals(AppScreen.ErrorLogSettings, state.screen)
            help().performScrollTo().performClick()
            compose.onNodeWithText(lastStep).assertDoesNotExist()
            assertEquals(saved, settingPreferences())
            returnToSettings()
            entry().assertTextContains(loggingState(enabled))
            openEditing()
            switchWithLabel(R.string.allow_routine_editing, false).performClick()
            assertEquals(enabled, freshState().homeSettings.technicalErrorLoggingEnabled)
            returnToSettings()
            openPage()
            help().assertDoesNotExist()
            loggingSwitch(enabled).performScrollTo().performClick()
            assertEquals(!enabled, freshState().homeSettings.technicalErrorLoggingEnabled)
            returnToSettings()
            openEditing()
            switchWithLabel(R.string.allow_routine_editing, true).performClick()
            assertEquals(!enabled, freshState().homeSettings.technicalErrorLoggingEnabled)
            returnToSettings()
        }
        assertEquals(original, freshState().homeSettings)
        assertEquals(progress, freshState().activeSession)
        assertEquals(savedProgress, app.savedRuns())
        assertEquals(listOf(id), freshState().homeRoutines.map { it.id })
        assertArrayEquals(bytes, catalog.readBytes())
    }

    @Test @Config(qualifiers = "w832dp-h384dp-mdpi")
    fun bothBackRoutesRestoreTheScrolledRowAndInputFocusInAllOrdinaryStates() {
        val state = launch(scale = 2f)
        compose.runOnIdle { assertTrue(requireNotNull(inputMode).requestInputMode(InputMode.Keyboard)) }
        for (enabled in listOf(false, true)) for (editing in listOf(true, false)) {
            compose.runOnIdle {
                state.updateAllowRoutineEditing(true)
                state.updateTechnicalErrorLogging(enabled)
                state.updateAllowRoutineEditing(editing)
            }
            for (systemBack in listOf(false, true)) {
                entry().performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
                val position = entry().fetchSemanticsNode().boundsInRoot
                val scroll = scrollValue("settings-content")
                assertTrue(scroll > 0)
                entry().performClick()
                compose.onNodeWithText(app.getString(R.string.error_log_missing_details)).performScrollTo()
                assertTrue(scrollValue("error-log-settings-page") > 0)
                if (systemBack) compose.runOnIdle { requireNotNull(back).onBackPressed() }
                else returnToSettings()
                entry().assertIsDisplayed().assertIsFocused()
                assertEquals(position, entry().fetchSemanticsNode().boundsInRoot)
                assertEquals(scroll, scrollValue("settings-content"))
                assertEquals(AppScreen.Settings, state.screen)
                assertEquals(enabled, freshState().homeSettings.technicalErrorLoggingEnabled)
            }
        }
    }

    @Test @Config(qualifiers = "w832dp-h384dp-mdpi")
    fun savedUiStateKeepsHelpAndReadingPositionButANewVisitStartsCollapsed() {
        val state = freshState().apply { updateAllowRoutineEditing(false); openSettings() }
        val restoration = StateRestorationTester(compose)
        RuntimeEnvironment.setFontScale(2f)
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        entry().performScrollTo()
        val settingsScroll = scrollValue("settings-content")
        entry().performClick()
        help().performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.error_log_help_enable)).performScrollTo()
        val readingScroll = scrollValue("error-log-settings-page")
        assertTrue(readingScroll > 0)
        restoration.emulateSavedInstanceStateRestore()
        help().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
        assertEquals(readingScroll, scrollValue("error-log-settings-page"))
        returnToSettings()
        entry().assertIsDisplayed()
        assertEquals(settingsScroll, scrollValue("settings-content"))
        openPage()
        help().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        assertFalse(freshState().homeSettings.technicalErrorLoggingEnabled)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-notnight-mdpi")
    fun finnishFocusedSummaryAtLargeText() {
        launch(freshState().apply { updateAllowRoutineEditing(false) }, scale = 2f)
        compose.runOnIdle { assertTrue(requireNotNull(inputMode).requestInputMode(InputMode.Keyboard)) }
        val row = entry().performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        row.assertIsFocused().assertHasClickAction()
            .assertTextEquals("Tekninen virheloki", "Virheloki ei ole käytössä")
        // The button can clip the first and last lines even when both text layouts fit.
        val baseline = File("src/test/screenshots/io.github.ewoc2026.visualroutines.ErrorLogSettingsScreenTest.finnishFocusedSummaryAtLargeText.png")
        row.captureRoboImage(baseline.absolutePath)
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_ERROR_LOG_PREVIEWS") == "1" &&
            listOf("phone-portrait-Light", "phone-large-Light", "phone-landscape-large-Dark", "tablet-large-Light")
                .any { name.removePrefix("fi-").startsWith(it) }) {
            val file = File("build/reports/error-log-settings/$name.png")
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
        val state = launch(scale = scale)
        for (mode in listOf(AppearanceMode.Light, AppearanceMode.Dark)) {
            compose.runOnIdle {
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
                state.updateAppearanceMode(mode)
            }
            for (enabled in listOf(false, true)) for (editing in listOf(true, false)) {
                compose.runOnIdle {
                    state.updateAllowRoutineEditing(true)
                    state.updateTechnicalErrorLogging(enabled)
                    state.updateAllowRoutineEditing(editing)
                }
                entry().performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    .assertTextContains(loggingState(enabled))
                textFits("$name-$mode-Settings")
                openPage()
                compose.onNodeWithContentDescription(app.getString(R.string.back_action)).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                compose.onNodeWithTag("error-log-settings-page").assert(
                    SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, app.getString(R.string.error_log_title)))
                compose.onNodeWithText(app.getString(R.string.error_log_title))
                    .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                capture("$name-$mode-$enabled-$editing-top")
                if (editing) {
                    loggingSwitch(enabled).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertCountEquals(1)
                    help().assertDoesNotExist()
                } else {
                    loggingSwitch(enabled).assertDoesNotExist()
                    help().performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
                    compose.onNodeWithText(app.getString(if (enabled) R.string.error_log_help_disable else R.string.error_log_help_enable))
                        .performScrollTo().assertIsDisplayed()
                    capture("$name-$mode-$enabled-$editing-help")
                    compose.onNodeWithTag("error-log-settings-page")
                        .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
                    val end = compose.onNodeWithText(app.getString(R.string.error_log_missing_details)).fetchSemanticsNode().boundsInRoot.bottom
                    assertTrue(end <= compose.onNodeWithTag("error-log-settings-page").fetchSemanticsNode().boundsInRoot.bottom + 1f)
                }
                capture("$name-$mode-$enabled-$editing-end")
                textFits("$name-$mode-$enabled-$editing")
                returnToSettings()
            }
            compose.onNodeWithTag("settings-privacy").performScrollTo().performClick()
            capture("$name-$mode-policy-top")
            compose.onNodeWithText(app.getString(R.string.privacy_policy_logging_heading))
                .performScrollTo().assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            textFits("$name-$mode-policy")
            compose.onNodeWithText(app.getString(R.string.privacy_policy_logging_body)).performScrollTo().assertIsDisplayed()
            capture("$name-$mode-policy-logging")
            compose.onNodeWithText(app.getString(R.string.privacy_policy_contact_heading))
                .performScrollTo().assertIsDisplayed()
            val page = compose.onNodeWithTag("privacy-policy-page")
            page.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
            val contact = compose.onNodeWithText(app.getString(R.string.privacy_policy_contact_body))
                .assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(contact.bottom <= page.getUnclippedBoundsInRoot().bottom + 1.dp)
            capture("$name-$mode-policy-end")
            returnToSettings()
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
    fun finnishHelpKeepsPermissionSeparateFromLogging() = ordinaryOffHelpRequiresSeparatePermissionAndLoggingActionsAndPreservesData()

    @Test @Config(qualifiers = "fi")
    fun finnishSwitchKeepsItsChoiceAndDiagnosticGate() = switchChangesTheSavedChoiceAndExistingLoggerImmediatelyWithoutDeletingOldEntries()

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun finnishBackRoutesPreserveTheRowAndFocus() = bothBackRoutesRestoreTheScrolledRowAndInputFocusInAllOrdinaryStates()
}
