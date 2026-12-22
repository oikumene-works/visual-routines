package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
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
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/** Local first-launch UI and layout evidence; device use is recorded separately. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ErrorLogIntroductionScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private fun freshState() = testState(
        app, app.routineRepository, SharedPreferencesSettingsStore(app),
    )
    private fun pendingState(): VisualRoutinesState {
        SharedPreferencesSettingsStore(app).save(HomeSettings(errorLogIntroductionPending = true))
        return freshState()
    }
    private fun button(enabled: Boolean) = compose.onNodeWithTag("error-log-introduction-${if (enabled) "enable" else "decline"}")
    private fun page() = compose.onNodeWithTag("error-log-introduction")
    private fun scrollValue() = page().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test fun eitherButtonReturnsHomeAndLaterLaunchesKeepItsChoice() {
        var state by mutableStateOf(pendingState())
        compose.setContent { VisualRoutinesApp(state) }
        for (enabled in listOf(true, false)) {
            if (!enabled) compose.runOnIdle { state = pendingState() }
            button(enabled).performScrollTo().assertIsDisplayed().performClick()
            page().assertDoesNotExist()
            assertEquals(AppScreen.Home, state.screen)
            assertEquals(enabled, state.homeSettings.technicalErrorLoggingEnabled)
            assertFalse(state.homeSettings.errorLogIntroductionPending)
            compose.runOnIdle { state = freshState() }
            page().assertDoesNotExist()
            assertEquals(AppScreen.Home, state.screen)
            assertEquals(enabled, state.homeSettings.technicalErrorLoggingEnabled)
            compose.runOnIdle { state.openSettings() }
            compose.onNodeWithTag("settings-error-log").performScrollTo()
                .assertTextContains(app.getString(if (enabled) R.string.error_log_on else R.string.error_log_off))
        }
    }

    @Test @Config(qualifiers = "w832dp-h384dp-mdpi")
    fun readingAndSavedUiRestorationLeaveTheChoicePendingAndLoggingOff() {
        val state = pendingState()
        val saved = app.getSharedPreferences("home_settings", Context.MODE_PRIVATE).all.toMap()
        val restoration = StateRestorationTester(compose)
        RuntimeEnvironment.setFontScale(2f)
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        button(false).performScrollTo().assertIsDisplayed()
        val scroll = scrollValue()
        assertTrue(scroll > 0)
        restoration.emulateSavedInstanceStateRestore()
        button(false).assertIsDisplayed()
        assertEquals(scroll, scrollValue())
        assertEquals(AppScreen.ErrorLogIntroduction, state.screen)
        assertEquals(saved, app.getSharedPreferences("home_settings", Context.MODE_PRIVATE).all)
        assertTrue(freshState().homeSettings.errorLogIntroductionPending)
        assertFalse(freshState().homeSettings.technicalErrorLoggingEnabled)
        assertTrue(ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG).isEmpty())
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_FIRST_LAUNCH_PREVIEWS") == "1" &&
            listOf("phone-portrait-Light", "phone-large-Light", "phone-landscape-large-Dark", "tablet-large-Light")
                .any { name.removePrefix("fi-").startsWith(it) }) {
            val file = File("build/reports/error-log-introduction/$name.png")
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
        val state = pendingState()
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        for (mode in listOf(AppearanceMode.Light, AppearanceMode.Dark)) {
            compose.runOnIdle {
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
                state.updateAppearanceMode(mode)
            }
            page().assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, app.getString(R.string.error_log_title)))
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
            compose.onNodeWithText(app.getString(R.string.error_log_title))
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            capture("$name-$mode-top")
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).assertCountEquals(2)
            for (enabled in listOf(true, false)) {
                button(enabled).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertHasClickAction()
                    .assertTextEquals(app.getString(if (enabled) R.string.error_log_enable else R.string.error_log_decline))
            }
            capture("$name-$mode-actions")
            textFits("$name-$mode")
            assertTrue(state.homeSettings.errorLogIntroductionPending)
            assertFalse(state.homeSettings.technicalErrorLoggingEnabled)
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
    fun finnishChoicesRemainSavedOnLaterLaunches() = eitherButtonReturnsHomeAndLaterLaunchesKeepItsChoice()

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun finnishReadingAndRestorationKeepTheChoicePending() = readingAndSavedUiRestorationLeaveTheChoicePendingAndLoggingOff()
}
