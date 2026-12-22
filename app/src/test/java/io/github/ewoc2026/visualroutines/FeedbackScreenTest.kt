package io.github.ewoc2026.visualroutines

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local UI/intent coverage; external email apps and TalkBack require a device trial. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeedbackScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var inputModeManager: InputModeManager? = null
    private var backDispatcher: OnBackPressedDispatcher? = null

    private fun launch(fontScale: Float = 1f, context: Context = app): VisualRoutinesState {
        val state = testState(app, resourceExampleRepository()).apply { openSettings() }
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            inputModeManager = LocalInputModeManager.current
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(
                LocalContext provides context,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) { VisualRoutinesApp(state) }
        }
        return state
    }

    private fun openFeedback() {
        val title = app.getString(R.string.feedback_title)
        compose.onNodeWithTag("settings-feedback").performScrollTo().assertTextEquals(title)
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("feedback-page").assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
        compose.onNodeWithText(title).assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_FEEDBACK_PREVIEWS") == "1") {
            val output = File("build/reports/feedback/$name.png")
            output.parentFile!!.mkdirs()
            compose.onRoot().captureRoboImage(output.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        }
    }

    private fun layout(name: String, fontScale: Float = 1f) {
        val state = launch(fontScale)
        openFeedback()
        // Check the expected words independently of the resource lookup, including fallback to English.
        val finnish = app.resources.configuration.locales[0].language == "fi"
        val introduction = if (finnish) "Voit lähettää Visual Routinesin kehittäjille sähköpostia, kun haluat:"
            else "You can email the Visual Routines developers to:"
        val details = if (finnish) listOf(
            "ehdottaa uusia ominaisuuksia", "ilmoittaa virheestä", "antaa muuta palautetta", "Osoite: $FEEDBACK_EMAIL",
            "Jätä aina henkilökohtaiset ja arkaluonteiset tiedot pois viestistäsi.", "Vastausta ei voida luvata.",
            "Tai kopioi osoite ja liitä se sähköpostiviestisi vastaanottajaksi:",
        ) else listOf(
            "suggest new features", "report a bug", "give other feedback", "Address: $FEEDBACK_EMAIL",
            "Always leave personal and sensitive information out of your message.", "A reply cannot be guaranteed.",
            "Or copy the address and paste it into the recipient field of your email:",
        )
        val actions = if (finnish) listOf("Avaa sähköpostisovellus", "Kopioi sähköpostiosoite")
            else listOf("Open email app", "Copy email address")
        for (mode in listOf(AppearanceMode.Light, AppearanceMode.Dark)) {
            compose.runOnIdle {
                state.updateDarkThemeStyle(DarkThemeStyle.Black)
                state.updateAppearanceMode(mode)
            }
            compose.onNodeWithText(introduction).performScrollTo().assertIsDisplayed()
            capture("$name-${mode.name}-top")
            for (text in details) {
                compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
            }
            for (label in actions) {
                compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
                    .assertHasClickAction().assertHeightIsAtLeast(48.dp)
            }
            capture("$name-${mode.name}-actions")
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

    @Test fun missingEmailAppRevealsRepeatedErrorsAndKeepsAddressCopyAvailable() = checkMissingEmailApp(
        "Open email app", "No email app is available. You can copy the address and use it elsewhere.",
        "Copy email address", "Email address copied.", "Email address",
    )

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishMissingEmailAppKeepsAddressCopyAvailable() = checkMissingEmailApp(
        "Avaa sähköpostisovellus", "Sähköpostisovellusta ei voitu avata. Voit silti kopioida osoitteen.",
        "Kopioi sähköpostiosoite", "Sähköpostiosoite kopioitu.", "Sähköpostiosoite",
    )

    private fun checkMissingEmailApp(open: String, error: String, copy: String, copied: String, label: String) {
        val context = object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) { throw ActivityNotFoundException() }
        }
        val state = launch(fontScale = 2f, context = context)
        openFeedback()
        var previousStatusId: Int? = null
        repeat(2) {
            compose.onNodeWithText(open).performScrollTo().performClick()
            val status = compose.onNodeWithText(error)
            status.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            assertNotEquals(previousStatusId, status.fetchSemanticsNode().id)
            previousStatusId = status.fetchSemanticsNode().id
        }
        compose.onNodeWithText(copy).performScrollTo().performClick()
        compose.onNodeWithText(copied).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText(error).assertDoesNotExist()
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(label, clipboard.primaryClip!!.description.label.toString())
        assertEquals(FEEDBACK_EMAIL, clipboard.primaryClip!!.getItemAt(0).text.toString())
        assertEquals(1, clipboard.primaryClip!!.itemCount)
        assertEquals(AppScreen.Feedback, state.screen)
    }

    @Test fun successfulRetryOpensOneDraftAndLeavesThePageAvailable() {
        var available = false
        val launched = mutableListOf<Intent>()
        val context = object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) {
                if (!available) throw ActivityNotFoundException()
                launched += intent
            }
        }
        val state = launch(context = context)
        openFeedback()
        compose.onNodeWithText("Open email app").performScrollTo().performClick()
        available = true
        compose.onNodeWithText("Open email app").performScrollTo().performClick()
        assertEquals(1, launched.size)
        assertEquals(Intent.ACTION_SENDTO, launched.single().action)
        assertEquals("Visual Routines feedback", launched.single().getStringExtra(Intent.EXTRA_SUBJECT))
        compose.onNodeWithText("No email app is available. You can copy the address and use it elsewhere.").assertDoesNotExist()
        compose.onNodeWithText("Copy email address").performScrollTo().assertIsDisplayed()
        assertEquals(AppScreen.Feedback, state.screen)
    }

    @Test fun bothBackActionsRestoreTheSettingsRowPositionAndInputFocus() = checkReturn("Feedback", "Back")

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishBackActionsRestoreTheSettingsRowPositionAndInputFocus() = checkReturn("Palaute", "Takaisin")

    private fun checkReturn(title: String, back: String) {
        val state = launch(fontScale = 2f)
        compose.runOnIdle { state.updateAllowRoutineEditing(false) }
        for (systemBack in listOf(false, true)) {
            val entry = compose.onNodeWithTag("settings-feedback").performScrollTo()
            compose.runOnIdle { assertTrue(requireNotNull(inputModeManager).requestInputMode(InputMode.Keyboard)) }
            entry.performSemanticsAction(SemanticsActions.RequestFocus)
            val before = entry.fetchSemanticsNode().boundsInRoot
            val scrollBefore = compose.onNodeWithTag("settings-content").fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange].value()
            entry.performClick()
            compose.onNodeWithText(app.getString(R.string.copy_email_action)).performScrollTo()
            if (systemBack) compose.runOnIdle { requireNotNull(backDispatcher).onBackPressed() }
            else compose.onNodeWithContentDescription(back).performClick()
            entry.assertIsDisplayed().assertIsFocused().assertTextEquals(title)
            assertEquals(before, entry.fetchSemanticsNode().boundsInRoot)
            assertEquals(scrollBefore, compose.onNodeWithTag("settings-content").fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange].value())
            assertEquals(AppScreen.Settings, state.screen)
            assertFalse(state.homeSettings.allowRoutineEditing)
        }
    }

    @Test fun savedUiStateKeepsFeedbackStatusAndTheSettingsReturnPosition() {
        val state = testState(app, resourceExampleRepository()).apply { openSettings() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VisualRoutinesApp(state) }
        val entry = compose.onNodeWithTag("settings-feedback").performScrollTo()
        val before = entry.fetchSemanticsNode().boundsInRoot
        entry.performClick()
        compose.onNodeWithText("Copy email address").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Email address copied.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        entry.assertIsDisplayed()
        assertEquals(before, entry.fetchSemanticsNode().boundsInRoot)
    }
}
