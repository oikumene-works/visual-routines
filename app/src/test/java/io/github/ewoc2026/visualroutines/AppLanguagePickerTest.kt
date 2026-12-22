package io.github.ewoc2026.visualroutines

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drive the picker through the real host, including the recreation requested by AppCompat. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [32], qualifiers = "fi-rFI-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppLanguagePickerTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val process = object : ExternalResource() {
        override fun before() = enableSeparateActivityResources()

        override fun after() {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(process).around(compose)

    @Test fun englishAndBackThroughThePickerRetainThePausedFinnishExample() {
        roundTrip()
    }

    @Test @Config(sdk = [23, 32], qualifiers = "fi-rFI-w832dp-h384dp-land-mdpi")
    fun landscapeReturnShowsBothLinesWithoutAnotherSwipe() {
        roundTrip()
    }

    private fun roundTrip() {
        val state = compose.runOnIdle {
            ViewModelProvider(compose.activity)[VisualRoutinesViewModel::class.java].state.awaitProgress().apply {
                completeErrorLogIntroduction(false)
                startRoutine("change-bed-linen")
                awaitProgress()
                done()
                awaitProgress()
                confirmPause()
                updateAllowRoutineEditing(false)
            }
        }
        val saved = requireNotNull(state.activeSession)
        compose.onNodeWithContentDescription("Asetukset").performClick()
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        val language = compose.onNodeWithTag("app-language")
        language.performScrollTo().performClick()
        compose.onNodeWithText("English").performScrollTo().performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        language.assertTextEquals("App language", "Set separately").assertWholeRowVisible()
        assertEquals("Change bed linen", state.exampleRoutines.first().name)
        assertEquals("Liinavaatteiden vaihto", state.routine(saved.routineId).name)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Language: set separately, English").assertIsDisplayed()
        val appearance = compose.onNodeWithTag("settings-appearance")
        appearance.assertWholeRowVisible()
        appearance.performClick()
        language.performScrollTo().performClick()
        compose.onNodeWithText("English").assertIsSelected()
        compose.onNodeWithText("Device language").performScrollTo().performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        language.assertTextEquals("Sovelluksen kieli", "Seuraa laitteen kieltä").assertWholeRowVisible()
        assertEquals("Liinavaatteiden vaihto", state.exampleRoutines.first().name)
        assertEquals(saved, state.activeSession)
    }
}

/** Check the entire button before a test scroll can mask a clipped second line. */
internal fun SemanticsNodeInteraction.assertWholeRowVisible() {
    val row = assertIsDisplayed().assertIsEnabled().assertHasClickAction().fetchSemanticsNode()
    assertTrue("Clipped row: ${row.boundsInRoot} / ${row.size}", row.boundsInRoot.height >= row.size.height - 1f)
}
