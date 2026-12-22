package io.github.ewoc2026.visualroutines

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local navigation evidence; the policy text and device/TalkBack review are separate. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w832dp-h384dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrivacyPolicyNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var inputModeManager: InputModeManager? = null
    private var backDispatcher: OnBackPressedDispatcher? = null

    private fun freshState() = testState(
        app, app.routineRepository, SharedPreferencesSettingsStore(app),
    ).apply { openSettings() }

    private fun scrollValue(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun toolbarBack() = compose.onNodeWithContentDescription(app.getString(R.string.back_action))
    private fun lastSection() = compose.onNodeWithText(app.getString(R.string.privacy_policy_contact_heading))

    @Test fun bothBackRoutesRestoreTheScrolledRowWithEditingOnAndOff() {
        val state = freshState()
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent {
            inputModeManager = LocalInputModeManager.current
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
        for (editing in listOf(true, false)) for (mode in listOf(AppearanceMode.Light, AppearanceMode.Dark)) {
            compose.runOnIdle {
                state.updateAllowRoutineEditing(editing)
                state.updateAppearanceMode(mode)
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
            }
            val settings = state.homeSettings
            for (systemBack in listOf(false, true)) {
                val entry = compose.onNodeWithTag("settings-privacy").performScrollTo()
                    .assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    .assertTextContains(app.getString(R.string.privacy_policy_title))
                entry.performSemanticsAction(SemanticsActions.RequestFocus)
                val position = entry.fetchSemanticsNode().boundsInRoot
                val scroll = scrollValue("settings-content")
                assertTrue(scroll > 0)
                entry.performClick()
                assertEquals(AppScreen.PrivacyPolicy, state.screen)
                val title = app.getString(R.string.privacy_policy_title)
                compose.onNodeWithTag("privacy-policy-page")
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
                compose.onNodeWithText(title).assertIsDisplayed()
                    .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                lastSection().performScrollTo().assertIsDisplayed()
                    .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                assertTrue(scrollValue("privacy-policy-page") > 0)
                if (systemBack) compose.runOnIdle { requireNotNull(backDispatcher).onBackPressed() }
                else toolbarBack().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
                entry.assertIsDisplayed().assertIsFocused()
                assertEquals(position, entry.fetchSemanticsNode().boundsInRoot)
                assertEquals(scroll, scrollValue("settings-content"))
                assertEquals(AppScreen.Settings, state.screen)
                assertEquals(settings, freshState().homeSettings)
            }
        }
    }

    @Test fun savedUiStateKeepsPolicyReadingPositionAndTheSettingsReturn() {
        val state = freshState().apply { updateAllowRoutineEditing(false) }
        RuntimeEnvironment.setFontScale(2f)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        val entry = compose.onNodeWithTag("settings-privacy").performScrollTo()
        val settingsPosition = entry.fetchSemanticsNode().boundsInRoot
        val settingsScroll = scrollValue("settings-content")
        assertTrue(settingsScroll > 0)
        entry.performClick()
        val section = lastSection().performScrollTo()
        val readingPosition = section.fetchSemanticsNode().boundsInRoot
        val readingScroll = scrollValue("privacy-policy-page")
        assertTrue(readingScroll > 0)
        restoration.emulateSavedInstanceStateRestore()
        section.assertIsDisplayed()
        assertEquals(readingPosition, section.fetchSemanticsNode().boundsInRoot)
        assertEquals(readingScroll, scrollValue("privacy-policy-page"))
        toolbarBack().performClick()
        entry.assertIsDisplayed()
        assertEquals(settingsPosition, entry.fetchSemanticsNode().boundsInRoot)
        assertEquals(settingsScroll, scrollValue("settings-content"))
        assertFalse(freshState().homeSettings.allowRoutineEditing)
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-notnight-mdpi")
    fun finnishBackRoutesKeepTheOpeningRowAndFocusWithEditingOnAndOff() {
        assertEquals("Tietosuoja", app.getString(R.string.privacy_policy_title))
        assertEquals("Yhteystiedot", app.getString(R.string.privacy_policy_contact_heading))
        bothBackRoutesRestoreTheScrolledRowWithEditingOnAndOff()
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-notnight-mdpi")
    fun finnishPolicyKeepsTheReadingPositionAndSettingsReturnWithEditingOff() =
        savedUiStateKeepsPolicyReadingPositionAndTheSettingsReturn()
}
