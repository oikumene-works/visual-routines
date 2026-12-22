package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercises the visible choice, draft restoration, explicit save/cancel and runner semantics. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineReadingLanguageScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private fun freshState() = testState(app, app.routineRepository)
    private var state = lazy { freshState() }
    private val restoration = StateRestorationTester(compose)

    private fun content(fontScale: Float = 1f) {
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                VisualRoutinesApp(state.value)
            }
        }
    }

    private fun select(language: RoutineReadingLanguage) {
        compose.onNodeWithTag("routine-reading-language").performScrollTo().performClick()
        compose.onNodeWithTag("reading-language-${language.name}").performScrollTo().performClick()
    }

    private fun openBlank(fontScale: Float = 1f) {
        state.value.openManageRoutines()
        content(fontScale)
        compose.onNodeWithText(app.getString(R.string.create_routine_action)).performScrollTo().performClick()
    }

    private fun checkMenuLabel(text: String, ownName: String, tag: String) {
        val label = compose.onNodeWithText(text, useUnmergedTree = true)
        val annotated = label.fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val span = annotated.spanStyles.single()
        assertEquals(ownName, annotated.text.substring(span.start, span.end))
        assertEquals(tag, span.item.localeList!![0].toLanguageTag())
        val layouts = mutableListOf<TextLayoutResult>()
        label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }

    private fun checkMenuActions(selected: RoutineReadingLanguage, select: String, close: String) {
        RoutineReadingLanguage.entries.forEach { choice ->
            val row = compose.onNodeWithTag("reading-language-${choice.name}")
            val config = row.fetchSemanticsNode().config
            assertEquals(choice == selected, config[SemanticsProperties.Selected])
            val click = config[SemanticsActions.OnClick]
            assertEquals(if (choice == selected) close else select, click.label)
            assertNotNull(click.action)
        }
    }

    @Test @Config(qualifiers = "en-w412dp-h915dp-mdpi")
    fun selectedDefaultClosesTheReadingMenuWithoutChangingTheChoice() {
        openBlank()
        select(RoutineReadingLanguage.TalkBackDefault)
        val selector = compose.onNodeWithTag("routine-reading-language")
        selector.assert(hasText("TalkBack default")).performClick()
        checkMenuActions(RoutineReadingLanguage.TalkBackDefault, "Select this reading language", "Close menu")
        compose.onNodeWithTag("reading-language-TalkBackDefault").performClick()
        compose.onNodeWithTag("reading-language-TalkBackDefault").assertDoesNotExist()
        selector.assert(hasText("TalkBack default"))
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun openMenuKeepsTheDefaultFirstAndOnlyTagsTheOtherLanguagesOwnName() {
        openBlank()
        val selector = compose.onNodeWithTag("routine-reading-language")
        repeat(2) { pass ->
            selector.performScrollTo().performClick()
            val choices = listOf("TalkBackDefault", "English", "Finnish").map {
                compose.onNodeWithTag("reading-language-$it").assertIsDisplayed()
            }
            choices[0].assert(hasText("TalkBackin oletus"))
            choices[1].assert(hasText("Englanti (English)"))
            choices[2].assert(hasText("Suomi"))
            choices.zipWithNext().forEach { (first, next) ->
                assertTrue(first.getUnclippedBoundsInRoot().bottom <= next.getUnclippedBoundsInRoot().top)
            }
            checkMenuLabel("Englanti (English)", "English", "en")
            choices[if (pass == 0) 2 else 1].assertIsSelected()
            checkMenuActions(
                if (pass == 0) RoutineReadingLanguage.Finnish else RoutineReadingLanguage.English,
                "Valitse tämä lukukieli", "Sulje valikko",
            )
            choices[1].performClick()
            selector.assert(hasText("Englanti"))
        }
    }

    private fun checkLayout(fontScale: Float = 1f) {
        openBlank(fontScale)
        compose.onNodeWithTag("routine-reading-language").performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithTag("reading-language-English").assertIsSelected().assert(hasText("English"))
        RoutineReadingLanguage.entries.forEach { language ->
            compose.onNodeWithTag("reading-language-${language.name}").performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        compose.onNodeWithTag("reading-language-Finnish").performScrollTo()
        checkMenuLabel("Finnish (Suomi)", "Suomi", "fi")
        compose.onNodeWithTag("reading-language-Finnish").performClick()
        compose.onNodeWithTag("routine-reading-language").assert(hasText("Finnish"))
        compose.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Leave without saving").performScrollTo().performClick()
        assertTrue(freshState().userRoutineIds.isEmpty())
    }

    @Test @Config(qualifiers = "w412dp-h915dp-mdpi") fun phonePortrait() = checkLayout()
    @Test @Config(qualifiers = "w915dp-h412dp-mdpi") fun phoneLandscape() = checkLayout()
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortrait() = checkLayout()
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscape() = checkLayout()
    @Test @Config(qualifiers = "w412dp-h915dp-mdpi") fun phonePortraitLargeText() = checkLayout(2f)
    @Test @Config(qualifiers = "w915dp-h412dp-mdpi") fun phoneLandscapeLargeText() = checkLayout(2f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortraitLargeText() = checkLayout(2f)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscapeLargeText() = checkLayout(2f)

    @Test @Config(qualifiers = "fi-rFI-w360dp-h720dp-mdpi")
    fun blankFinnishRoutineSavesTheSuggestedLanguageWithoutOpeningTheMenu() {
        openBlank(2f)
        compose.onNodeWithText("Luo rutiini").assertIsDisplayed()
        compose.onNodeWithTag("routine-reading-language").performScrollTo().assert(hasText("Suomi"))
        compose.onNodeWithText("Rutiinin nimi").performScrollTo().performTextReplacement("Kotiin")
        compose.onNodeWithText("Askel 1").performScrollTo().performTextReplacement("Ota avain.")
        compose.onNodeWithText("Tallenna").performScrollTo().performClick()
        val saved = freshState().routines.single { it.name == "Kotiin" }
        assertEquals(RoutineReadingLanguage.Finnish, saved.readingLanguage)
        compose.onNodeWithText("Kotiin").performScrollTo().performClick()
        compose.onNodeWithText("Aloita").performScrollTo().performClick()
        val text = compose.onNodeWithText("Ota avain.").fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals("fi", text.spanStyles.single().item.localeList!![0].toLanguageTag())
    }

    @Test @Config(qualifiers = "fi-rFI")
    fun finnishExampleSavesItsTextAndReadingLanguage() {
        state.value.openManageRoutines()
        content()
        compose.onNodeWithText("Toisen pohjalta").performScrollTo().performClick()
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText("Harjoitukseen valmistautuminen"))
        compose.onNodeWithText("Harjoitukseen valmistautuminen").performClick()
        compose.onNodeWithText("Luo rutiini").assertIsDisplayed()
        compose.onNodeWithTag("routine-reading-language").assert(hasText("Suomi"))
        compose.onNodeWithText("Tallenna").performScrollTo().performClick()
        val saved = freshState().routines.single { it.name == "Harjoitukseen valmistautuminen (kopio)" }
        assertEquals(RoutineReadingLanguage.Finnish, saved.readingLanguage)
        assertEquals("Vaihda liikuntavaatteet päälle.", saved.steps.first().instruction)
    }

    @Test @Config(qualifiers = "sv-rSE")
    fun fallbackEditorUsesEnglishForBlankRoutines() {
        openBlank()
        compose.onNodeWithText("Create routine").assertIsDisplayed()
        compose.onNodeWithTag("routine-reading-language").assert(hasText("English"))
    }

    @Test @Config(qualifiers = "fi-rFI")
    fun restoredBlankDraftKeepsTheUsersChoiceAndOriginalComparisonPoint() {
        openBlank()
        val initial = state.value.screen as AppScreen.CreateRoutine
        assertEquals(RoutineReadingLanguage.Finnish, initial.draft.readingLanguage)
        select(RoutineReadingLanguage.TalkBackDefault)
        compose.runOnIdle { state = lazy { freshState() } }
        restoration.emulateSavedInstanceStateRestore()
        assertEquals(initial, state.value.screen)
        compose.onNodeWithTag("routine-reading-language").assert(hasText("TalkBackin oletus"))
        compose.onNodeWithContentDescription("Takaisin").performClick()
        compose.onNodeWithText("Jatka muokkausta").performScrollTo().performClick()
        select(RoutineReadingLanguage.Finnish)
        compose.onNodeWithContentDescription("Takaisin").performClick()
        assertEquals(AppScreen.ManageRoutines, state.value.screen)
        assertTrue(freshState().userRoutineIds.isEmpty())
    }

    @Test fun finnishRoutineKeepsItsBundledDescriptionInTheEnglishInterface() {
        val id = "77777777-7777-4777-8777-777777777777"
        val image = RoutineStepImage(RoutineImageSource.BUNDLED, "everyday-keys", RoutineImageSemanticRole.INFORMATIVE)
        app.routineRepository.createRoutine(id, "Ovelle", listOf(RoutineStepContent("Ota avaimet.", image = image)),
            RoutineReadingLanguage.Finnish)
        state.value.startRoutine(id)
        content()
        val imageText = compose.onNodeWithTag("runner-step-image")
            .assertTextEquals("Kaksi hopeanväristä avainta samassa avainrenkaassa.")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals("fi", imageText.spanStyles.single().item.localeList!![0].toLanguageTag())
        compose.onNodeWithText("Done").assertExists()
    }

    @Test fun oldRoutineChoiceRestoresWithDraftThenSavesAndReadsWithoutChangingUiLanguage() {
        val id = "33333333-3333-4333-8333-333333333333"
        app.routineRepository.createRoutine(id, "My routine", listOf(RoutineStepContent("Ota pyyhe.", note = "Sininen pyyhe.")))
        state = lazy { freshState() }
        state.value.openEditRoutine(id)
        content(2f)
        compose.onNodeWithTag("routine-reading-language").assert(hasText("TalkBack default"))
        select(RoutineReadingLanguage.Finnish)
        compose.onNodeWithText("Note for step 1").performScrollTo().performTextReplacement("Pehmeä sininen pyyhe.")
        compose.onNodeWithText("Note for step 1").performTextInputSelection(TextRange(7))
        compose.runOnIdle { state = lazy { freshState() } }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Note for step 1").assertIsFocused().assertIsDisplayed()
        assertEquals(TextRange(7), compose.onNodeWithText("Note for step 1").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        compose.onNodeWithTag("routine-reading-language").assert(hasText("Finnish"))
        assertEquals(RoutineReadingLanguage.TalkBackDefault, freshState().routines.first().readingLanguage)
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(RoutineReadingLanguage.Finnish, freshState().routines.first().readingLanguage)
        compose.onNodeWithContentDescription("Edit My routine").performScrollTo().performClick()
        select(RoutineReadingLanguage.English)
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Leave without saving").performScrollTo().performClick()
        assertEquals(RoutineReadingLanguage.Finnish, freshState().routines.first().readingLanguage)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("My routine").performScrollTo().performClick()
        compose.onNodeWithText("Start").performScrollTo().performClick()
        for (text in listOf("Ota pyyhe.", "Pehmeä sininen pyyhe.")) {
            val annotated = compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsProperties.Text].single()
            assertEquals("fi", annotated.spanStyles.single().item.localeList!![0].toLanguageTag())
        }
        val done = compose.onNodeWithText("Done").fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertTrue(done.spanStyles.isEmpty())
    }
}
