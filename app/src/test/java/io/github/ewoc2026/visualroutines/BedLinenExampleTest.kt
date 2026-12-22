package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the packaged example with Finnish controls and checks what each illustration contributes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BedLinenExampleTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()

    private fun runExample(scale: Float) {
        val state = testState(app, app.routineRepository)
        val example = state.exampleRoutines.first()
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        compose.onNodeWithText("Liinavaatteiden vaihto").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("9 askelta").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Aloita").performScrollTo().performClick()
        for ((index, step) in example.steps.withIndex()) {
            assertEquals(step.id, state.activeSession?.currentStepId)
            val text = compose.onNodeWithText(step.instruction).performScrollTo().assertIsDisplayed()
                .fetchSemanticsNode().config[SemanticsProperties.Text].single()
            assertEquals("fi", text.spanStyles.single().item.localeList!![0].toLanguageTag())
            val image = compose.onNodeWithTag("runner-step-image", useUnmergedTree = true)
            when (index + 1) {
                2 -> image.performScrollTo().assertIsDisplayed().assertTextEquals(
                    "Kaksi kättä vetää valkoista peittoa ulos harmaasta pussilakanasta sängyllä.",
                )
                4 -> image.performScrollTo().assertIsDisplayed().assertTextEquals(
                    "Kaksi kättä vetää vanhaa harmaata muotoon ommeltua lakanaa irti patjan kulmasta.",
                )
                8 -> image.performScrollTo().assertIsDisplayed().assertTextEquals(
                    "Kaksi kättä työntää valkoista peittoa harmaan pussilakanan leveästä aukosta sisään.",
                )
                9 -> image.performScrollTo().assertIsDisplayed()
                    .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
                    .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
                    .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
                else -> image.assertDoesNotExist()
            }
            val action = if (index == example.steps.lastIndex) "Tehty" else "Tehty → seuraava askel"
            compose.onNodeWithText(action).assertIsDisplayed().performClick()
        }
        compose.runOnIdle {
            assertEquals(AppScreen.Complete(example.id), state.screen)
            assertNull(state.activeSession)
        }
    }

    @Test fun phonePortrait() = runExample(1f)
    @Test @Config(qualifiers = "fi-w720dp-h360dp-mdpi")
    fun phoneLandscapeLargeText() = runExample(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun tabletPortraitLargeText() = runExample(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi")
    fun tabletLandscape() = runExample(1f)

    @Test fun previousEnglishRunKeepsItsInstructionsAndDescriptionsWithFinnishControls() {
        app.seedLegacy(ActiveSession("change-bed-linen", "change-bed-linen-step-2", bundledContentLanguage = "en"))
        val state = testState(app, app.routineRepository)
        compose.setContent { VisualRoutinesApp(state) }
        compose.onNodeWithText("Keskeneräinen suoritus, Change bed linen. Toinen askel yhdeksästä")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Jatka askeleesta 2").performScrollTo().performClick()
        compose.onNodeWithText("Askel 2 / 9").assertContentDescriptionEquals("Toinen askel yhdeksästä")
        val text = compose.onNodeWithText("Take the duvet out of the duvet cover.")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals("en", text.spanStyles.single().item.localeList!![0].toLanguageTag())
        compose.onNodeWithTag("runner-step-image", useUnmergedTree = true)
            .assertTextEquals("Two hands separate a white duvet from a gray duvet cover on a bed.")
        repeat(2) { compose.onNodeWithText("Tehty → seuraava askel").performClick() }
        compose.onNodeWithText("Take the sheet off the mattress.").assertIsDisplayed()
        compose.onNodeWithTag("runner-step-image", useUnmergedTree = true)
            .assertTextEquals("Two hands pull the old gray fitted sheet away from a bare mattress corner.")
    }
}
