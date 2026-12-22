package io.github.ewoc2026.visualroutines

import android.accessibilityservice.AccessibilityServiceInfo
import android.text.Spanned
import android.text.style.LocaleSpan
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Checks what the runner sends to Android, independently of any installed voice. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunnerSpeechTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val accessibility get() = shadowOf(app.getSystemService(AccessibilityManager::class.java))
    private val expected = mutableListOf<String>()
    private lateinit var host: View
    private lateinit var dispatcher: OnBackPressedDispatcher

    private fun showWithReader(state: VisualRoutinesState) {
        accessibility.setEnabled(true)
        accessibility.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        accessibility.setTouchExplorationEnabled(true)
        compose.setContent {
            host = LocalView.current
            dispatcher = requireNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            VisualRoutinesApp(state)
        }
    }

    private fun assertImage(words: String, language: String?) {
        val id = compose.onNodeWithTag("runner-step-image").performScrollTo().fetchSemanticsNode().id
        compose.onAllNodes(hasText(words) or hasContentDescription(words), useUnmergedTree = true)
            .assertCountEquals(1)
        compose.runOnIdle {
            val node = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
            assertEquals("android.widget.ImageView", node.className.toString())
            val label = listOfNotNull(node.text, node.contentDescription).single()
            assertEquals(words, label.toString())
            val styled = label as? Spanned
            val locales = styled?.getSpans(0, words.length, LocaleSpan::class.java).orEmpty()
            if (language == null) {
                assertEquals(0, locales.size)
            } else {
                assertEquals(1, locales.size)
                val span = locales.single()
                assertEquals(language, span.locale?.toLanguageTag())
                assertEquals(0, requireNotNull(styled).getSpanStart(span))
                assertEquals(words.length, styled.getSpanEnd(span))
            }
        }
    }

    private fun start() {
        accessibility.setEnabled(true)
        val state = testState(app, app.routineRepository)
        state.startRoutine("change-bed-linen")
        compose.setContent { VisualRoutinesApp(state) }
    }

    private fun expectAnnouncement(message: String) {
        expected += message
        checkAnnouncementsAfterDelay()
    }

    @Suppress("DEPRECATION") // The runner still sends this event on supported Android versions.
    private fun checkAnnouncementsAfterDelay() {
        compose.mainClock.advanceTimeBy(1_100)
        compose.waitForIdle()
        val announcements = accessibility.sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .map { it.text.single().toString() }
        assertEquals(expected, announcements)
    }

    private val next = "Tehty → seuraava askel"
    private val secondInstruction = "Toinen askel yhdeksästä. Ota peitto pois pussilakanasta."

    private fun focus(label: String): Int {
        val id = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            assertTrue(host.hasReaderFocus(id))
        }
        return id
    }

    private fun advanceWithReader() {
        showWithReader(testState(app, app.routineRepository).apply { startRoutine("change-bed-linen") })
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Ota päiväpeite pois sängyltä.")
        focus(next)
        compose.onNodeWithText(next).performClick()
        compose.onNodeWithText("Askel 2 / 9").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(400)
    }

    @Test fun homeQuestionCancelsPendingSpeechAndContinueDoesNotReplayIt() {
        advanceWithReader()
        compose.onNodeWithText("Etusivulle").performClick()
        compose.onNodeWithText("Haluatko palata etusivulle?").assertIsDisplayed()
        checkAnnouncementsAfterDelay()
        compose.onNodeWithText("Jatka rutiinia").performScrollTo().performClick()
        compose.onNodeWithText("Askel 2 / 9").assertIsDisplayed()
        checkAnnouncementsAfterDelay()
        compose.onNodeWithText(next).performClick()
        expectAnnouncement("Kolmas askel yhdeksästä. Ota tyyny pois tyynyliinasta.")
    }

    @Test fun evenBrieflyOpeningTheQuestionWithBackCancelsPendingSpeech() {
        advanceWithReader()
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Jatka rutiinia").performScrollTo().performClick()
        compose.onNodeWithText("Askel 2 / 9").assertIsDisplayed()
        checkAnnouncementsAfterDelay()
    }

    @Test fun continuingAfterTheInstructionWasSentDoesNotRepeatIt() {
        advanceWithReader()
        expectAnnouncement(secondInstruction)
        compose.onNodeWithText("Etusivulle").performClick()
        compose.onNodeWithText("Jatka rutiinia").performScrollTo().performClick()
        checkAnnouncementsAfterDelay()
    }

    @Test fun resumingFromHomeAnnouncesTheStepOnce() {
        advanceWithReader()
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Palaa etusivulle").performScrollTo().performClick()
        checkAnnouncementsAfterDelay()
        compose.onNodeWithText("Jatka askeleesta 2").performScrollTo().performClick()
        expectAnnouncement(secondInstruction)
    }

    @Test fun aNewReaderTargetSupersedesThePendingInstruction() = withVirtualNodeIdentity {
        advanceWithReader()
        val previous = focus("Edellinen")
        checkAnnouncementsAfterDelay()
        compose.runOnIdle { assertTrue(host.hasReaderFocus(previous)) }
        compose.onNodeWithText("Edellinen").performClick()
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Merkitty tehdyksi. Ota päiväpeite pois sängyltä.")
    }

    @Test fun initialFocusOnTheRoutineNameAllowsSpeechOnlyOnEntry() = withVirtualNodeIdentity {
        showWithReader(testState(app, app.routineRepository).apply { startRoutine("change-bed-linen") })
        compose.mainClock.advanceTimeBy(300)
        focus("Liinavaatteiden vaihto")
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Ota päiväpeite pois sängyltä.")
        focus(next)
        compose.onNodeWithText(next).performClick()
        compose.mainClock.advanceTimeBy(300)
        focus("Liinavaatteiden vaihto")
        checkAnnouncementsAfterDelay()
    }

    @Test fun movingToAnotherControlOnEntryStillCancelsSpeech() {
        showWithReader(testState(app, app.routineRepository).apply { startRoutine("change-bed-linen") })
        compose.mainClock.advanceTimeBy(300)
        focus("Etusivulle")
        checkAnnouncementsAfterDelay()
    }

    @Test fun finnishInterfaceWithEnglishExample() = resumeInAnotherLanguage(finnishUi = true)

    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi")
    fun englishInterfaceWithFinnishExample() = resumeInAnotherLanguage(finnishUi = false)

    private fun checkNameLanguage(label: String, name: String, language: String) {
        val node = compose.onNodeWithText(label)
        if (label != name) node.performScrollTo()
        node.assertIsDisplayed()
        val config = node.fetchSemanticsNode().config
        assertTrue(SemanticsProperties.ContentDescription !in config)
        val value = config[SemanticsProperties.Text].single()
        val span = value.spanStyles.single()
        assertEquals(name, value.text.substring(span.start, span.end))
        assertEquals(language, span.item.localeList!![0].toLanguageTag())
    }

    private fun resumeInAnotherLanguage(finnishUi: Boolean) {
        val content = if (finnishUi) "en" else "fi"
        val ui = if (finnishUi) "fi" else "en"
        RuntimeEnvironment.setQualifiers("$content-w360dp-h720dp-mdpi")
        testState(app, app.routineRepository).apply {
            startRoutine("change-bed-linen")
            done()
            skip()
            previous()
            confirmPause()
        }
        RuntimeEnvironment.setQualifiers("$ui-w360dp-h720dp-mdpi")
        val restored = testState(app, app.routineRepository)
        assertEquals(content, restored.activeSession?.bundledContentLanguage)
        val home = if (finnishUi) "Keskeneräinen suoritus, Change bed linen. Toinen askel yhdeksästä"
            else "Paused routine, Liinavaatteiden vaihto. Step 2 of 9"
        val instruction = if (finnishUi) "Take the duvet out of the duvet cover."
            else "Ota peitto pois pussilakanasta."
        val image = if (finnishUi) "Two hands separate a white duvet from a gray duvet cover on a bed."
            else "Kaksi kättä vetää valkoista peittoa ulos harmaasta pussilakanasta sängyllä."
        showWithReader(restored)
        val title = if (finnishUi) "Change bed linen" else "Liinavaatteiden vaihto"
        checkNameLanguage(home, title, content)
        compose.onNodeWithText(home).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        checkNameLanguage("$title. ${app.getString(R.string.discard_run_action)}", title, content)
        compose.onNodeWithText(if (finnishUi) "Jatka askeleesta 2" else "Continue from step 2")
            .performScrollTo().performClick()
        expectAnnouncement(if (finnishUi) "Toinen askel yhdeksästä. Merkitty ohitetuksi. $instruction"
            else "Step 2 of 9. Marked skipped. $instruction")
        checkNameLanguage(title, title, content)
        compose.onNodeWithText(if (finnishUi) "Askel 2 / 9" else "Step 2 of 9").assertExists()
        val words = compose.onNodeWithText(instruction).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(content, words.spanStyles.single().item.localeList!![0].toLanguageTag())
        assertImage(image, content)
        compose.onNodeWithText(if (finnishUi) "Edellinen" else "Previous").performClick()
        expectAnnouncement(if (finnishUi) "Ensimmäinen askel yhdeksästä. Merkitty tehdyksi. Take the bedspread off the bed."
            else "Step 1 of 9. Marked done. Ota päiväpeite pois sängyltä.")
    }

    @Test fun customDescriptionUsesTheReadingLanguage() = customImage(RoutineReadingLanguage.English)

    @Test fun customDescriptionLeavesTalkBackDefaultUntagged() = customImage(RoutineReadingLanguage.TalkBackDefault)

    private fun customImage(language: RoutineReadingLanguage) {
        val id = "77777777-7777-4777-8777-777777777777"
        val words = "My keys are on the top shelf."
        val image = RoutineStepImage(
            RoutineImageSource.BUNDLED, "everyday-keys", RoutineImageSemanticRole.INFORMATIVE,
            descriptionOverride = words,
        )
        app.routineRepository.createRoutine(id, "Keys", listOf(RoutineStepContent("Take the keys.", image = image)), language)
        showWithReader(testState(app, app.routineRepository).apply { startRoutine(id) })
        expectAnnouncement("Ensimmäinen askel yhdestä. Take the keys.")
        val title = compose.onNodeWithText("Keys").fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertTrue(title.spanStyles.isEmpty())
        assertImage(words, language.languageTag)
    }

    @Test fun previousAnnouncesTheSavedSkipOnceAndThenTheCorrectedMark() {
        start()
        val second = "Toinen askel yhdeksästä"
        val instruction = "Ota peitto pois pussilakanasta."
        val third = "Kolmas askel yhdeksästä. Ota tyyny pois tyynyliinasta."
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Ota päiväpeite pois sängyltä.")
        compose.onNodeWithText(next).performClick()
        expectAnnouncement("$second. $instruction")
        compose.onNodeWithText("Ohita").performClick()
        expectAnnouncement(third)
        compose.onNodeWithText("Edellinen").performClick()
        expectAnnouncement("$second. Merkitty ohitetuksi. $instruction")
        compose.onNodeWithText("Askel 2 / 9").assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertContentDescriptionEquals(second)
        compose.onNodeWithText("Merkitty ohitetuksi").assertIsDisplayed()
        compose.onNodeWithText(next).performClick()
        expectAnnouncement(third)
        compose.onNodeWithText("Edellinen").performClick()
        expectAnnouncement("$second. Merkitty tehdyksi. $instruction")
        compose.onNodeWithText("Merkitty tehdyksi").assertIsDisplayed()
    }

    @Test fun immediateReturnAfterDoneAnnouncesTheMarkWithoutReadingTheNextStep() {
        start()
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Ota päiväpeite pois sängyltä.")
        compose.onNodeWithText("Tehty → seuraava askel").performClick()
        compose.onNodeWithText("Edellinen").performClick()
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Merkitty tehdyksi. Ota päiväpeite pois sängyltä.")
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun immediateReturnCancelsTheNextInstructionAndAnnouncesTheSkip() {
        start()
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Ota päiväpeite pois sängyltä.")
        compose.onNodeWithText("Ohita").performClick()
        compose.onNodeWithTag("runner-layout-side-by-side").assertExists()
        compose.onNodeWithText("Askel 2 / 9").assertContentDescriptionEquals("Toinen askel yhdeksästä")
        compose.onNodeWithText("Edellinen").performClick()
        expectAnnouncement("Ensimmäinen askel yhdeksästä. Merkitty ohitetuksi. Ota päiväpeite pois sängyltä.")
    }

    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi")
    fun englishKeepsItsPositionAndUsesTheLocalizedMarks() {
        start()
        expectAnnouncement("Step 1 of 9. Take the bedspread off the bed.")
        compose.onNodeWithText("Skip").performClick()
        expectAnnouncement("Step 2 of 9. Take the duvet out of the duvet cover.")
        compose.onNodeWithText("Previous").performClick()
        expectAnnouncement("Step 1 of 9. Marked skipped. Take the bedspread off the bed.")
        compose.onNodeWithText("Step 1 of 9").assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        compose.onNodeWithText("Done").performClick()
        expectAnnouncement("Step 2 of 9. Take the duvet out of the duvet cover.")
        compose.onNodeWithText("Previous").performClick()
        expectAnnouncement("Step 1 of 9. Marked done. Take the bedspread off the bed.")
    }
}
