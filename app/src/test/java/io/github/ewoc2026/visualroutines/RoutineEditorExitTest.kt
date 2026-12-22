package io.github.ewoc2026.visualroutines

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real editor paths, including incomplete drafts and restored dialogs with a new state owner. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineEditorExitTest {
    @get:Rule val compose = createComposeRule()
    private val restoration = StateRestorationTester(compose)
    private var dispatcher: OnBackPressedDispatcher? = null
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val backend = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(backend), "exit test")
    private val repository = JsonRoutineRepository(
        store, app.bundledRoutineContent,
    )
    private val id = UUID.randomUUID().toString()
    private val steps = listOf(RoutineStepContent("Ota avain."), RoutineStepContent("Sulje ovi.", note = "Hiljaa."))
    private val question = "Poistutaanko tallentamatta?"
    private val exit = "Poistu muokkauksesta"
    private val keep = "Jatka muokkausta"
    private val discard = "Poistu tallentamatta"
    private val changes = "Jos poistut nyt, muutokset eivät tallennu."
    private val newRoutine = "Jos poistut nyt, rutiini ei tallennu."
    private val instruction = "Jos poistut nyt, rutiiniin jää aiempi askelohje."
    private val longName = "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
    private var state = lazy { testState(app, repository) }

    private fun launch(scale: Float = 1f) {
        RuntimeEnvironment.setFontScale(scale)
        restoration.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state.value)
            }
        }
    }

    private fun edit(name: String = "Bussille", scale: Float = 1f) {
        store.seedLegacyRoutine(id, name, steps)
        state.value.openEditRoutine(id)
        launch(scale)
    }

    private fun back() = compose.runOnIdle { requireNotNull(dispatcher).onBackPressed() }
    private fun arrow() = compose.onNodeWithContentDescription("Takaisin").performClick()
    private fun field(label: String) = compose.onNodeWithText(label)
    private fun dialogText(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))
    private fun click(label: String) {
        field(label).performScrollTo().assertIsDisplayed().assertIsEnabled().assertHasClickAction().performClick()
    }

    private fun checkText(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog()), useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) {
            assertFalse(layout.isLineEllipsized(it))
            assertTrue(layout.getLineLeft(it) >= -1f && layout.getLineRight(it) <= layout.size.width + 1f)
        }
    }

    private fun checkDialog(scale: Float, english: Boolean = false) {
        edit(longName, scale)
        val before = backend.readFully()
        val title = if (english) "Leave without saving?" else question
        val explanation = if (english) "If you leave now, your changes will not be saved." else changes
        val stay = if (english) "Keep editing" else keep
        val leave = if (english) "Leave without saving" else discard
        val button = if (english) "Cancel" else exit
        field(if (english) "Routine name" else "Rutiinin nimi").performScrollTo().performTextReplacement("Uusi nimi")
        val name = field("Uusi nimi")
        name.performTextInputSelection(TextRange(5, 9))
        click(button)
        dialogText(title).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        dialogText("Uusi nimi").assertDoesNotExist()
        val labels = listOf(longName, title, explanation, stay, leave)
        labels.forEach(::checkText)
        labels.map { dialogText(it).getUnclippedBoundsInRoot() }.zipWithNext().forEach { (first, next) ->
            assertTrue(first.bottom <= next.top)
        }
        for (label in listOf(stay, leave)) {
            dialogText(label).performScrollTo().assertIsDisplayed().assertHasClickAction()
                .assertHeightIsAtLeast(48.dp).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }
        click(stay)
        compose.onNode(isDialog()).assertDoesNotExist()
        name.assertIsFocused().assertIsDisplayed()
        assertEquals(TextRange(5, 9), name.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        click(button)
        click(leave)
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.ManageRoutines, state.value.screen)
        assertArrayEquals(before, backend.readFully())
        assertEquals(1, backend.startWriteCount)
    }

    @Test fun phonePortrait() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi") fun english() = checkDialog(2f, english = true)

    @Test fun singleInstructionKeepsTheSameSelectionAndCanBeSaved() {
        edit()
        val step = field("Askel 1")
        step.performScrollTo().performTextReplacement("Ota avaimet.")
        step.performTextInputSelection(TextRange(4, 11))
        arrow()
        dialogText(instruction).assertExists()
        click(keep)
        step.assertIsFocused().assertIsDisplayed()
        assertEquals(TextRange(4, 11), step.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        step.performTextInput("takki")
        click("Tallenna")
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals("Ota takki.", repository.loadCatalog().routines.first().steps.first().instruction)
    }

    @Test fun restoringAllValuesAndOnlyLookingAtAnExampleSkipConfirmation() {
        edit()
        field("Rutiinin nimi").performTextReplacement("Ilta")
        field("Rutiinin nimi").performTextReplacement("Bussille")
        field("Askel 1").performScrollTo().performTextReplacement("Muu")
        field("Askel 1").performTextReplacement("Ota avain.")
        back()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.ManageRoutines, state.value.screen)
        click("Toisen pohjalta")
        compose.onNodeWithText("Esimerkkirutiinit").performClick()
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText("Harjoitukseen valmistautuminen"))
        click("Harjoitukseen valmistautuminen")
        click(exit)
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.ChooseRoutine, state.value.screen)
        compose.onNodeWithText("Esimerkkirutiinit").assertIsSelected()
        assertEquals(1, backend.startWriteCount)
    }

    @Test fun blankDraftExitsImmediatelyButUnnamedEditsNeedConfirmation() {
        state.value.openManageRoutines()
        launch()
        click("Tyhjästä")
        arrow()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.ManageRoutines, state.value.screen)
        click("Tyhjästä")
        field("Askel 1").performScrollTo().performTextReplacement("Ota takki.")
        back()
        dialogText(question).assertIsDisplayed()
        dialogText(newRoutine).assertExists()
        dialogText("Ota takki.").assertDoesNotExist()
        click(keep)
        field("Ota takki.").assertExists()
        field("Rutiinin nimi").performScrollTo().performTextReplacement("Aamu")
        arrow()
        dialogText("Aamu").assertIsDisplayed()
        click(discard)
        assertEquals(AppScreen.ManageRoutines, state.value.screen)
        assertEquals(0, backend.startWriteCount)
    }

    @Test fun restoredDialogKeepsTheUnsavedDraftUntilAnExplicitDecision() {
        edit()
        field("Rutiinin nimi").performTextReplacement("Bussilla töihin")
        back()
        dialogText("Bussille").assertExists()
        compose.runOnIdle { state = lazy { testState(app, repository) } }
        restoration.emulateSavedInstanceStateRestore()
        dialogText("Bussille").assertExists()
        dialogText(changes).assertExists()
        click(keep)
        field("Bussilla töihin").assertExists()
        click("Tallenna")
        assertEquals("Bussilla töihin", repository.loadCatalog().routines.first().name)
    }

    @Test fun backClosesTheImageChooserBeforeOfferingToLeave() {
        state.value.openCreateRoutine()
        launch()
        field("Rutiinin nimi").performTextReplacement("Ilta")
        compose.onNodeWithTag("step-1-image-action").performScrollTo().performClick()
        field("Valitse kuva laitteelta").assertExists()
        back()
        compose.onNode(isDialog()).assertDoesNotExist()
        field("Ilta").assertExists()
        back()
        dialogText(newRoutine).assertExists()
        click(discard)
        assertEquals(AppScreen.Home, state.value.screen)
    }

    @Test fun failedSaveDoesNotRedefineTheOpeningDraft() {
        edit()
        val original = backend.readFully()
        field("Askel 1").performScrollTo().performTextReplacement("Ota takki.")
        backend.failSync = true
        click("Tallenna")
        click(exit)
        dialogText(instruction).assertExists()
        click(keep)
        field("Ota takki.").assertExists()
        assertArrayEquals(original, backend.readFully())
        backend.failSync = false
        click("Tallenna")
        assertEquals("Ota takki.", repository.loadCatalog().routines.first().steps.first().instruction)
    }

    @Test fun onlyAnIsolatedInstructionEditUsesTheNarrowWarning() {
        val draft = CreateRoutineDraft("Aamu", steps, RoutineReadingLanguage.Finnish)
        val initial = steps.map(RoutineStepContent::toEditorStep)
        fun risk(rows: List<EditorStep>, language: RoutineReadingLanguage = draft.readingLanguage) =
            draft.exitRisk(true, draft.title, language, rows, saveUnconfirmed = false)
        val first = initial.first()
        val last = initial.last()
        val edited = first.copy(instruction = "Ota kortti.")
        assertNull(risk(initial))
        assertEquals(EditorExitRisk.OneInstruction, risk(listOf(edited, last)))
        assertEquals(EditorExitRisk.Changes, risk(listOf(edited, last.copy(instruction = "Lukitse ovi."))))
        assertEquals(EditorExitRisk.Changes, risk(listOf(edited, last.copy(note = null))))
        assertEquals(EditorExitRisk.Changes, risk(listOf(first.copy(note = ""), last)))
        assertEquals(EditorExitRisk.Changes, risk(initial.reversed()))
        assertEquals(EditorExitRisk.Changes, risk(initial.dropLast(1)))
        assertEquals(EditorExitRisk.Changes, risk(initial + EditorStep(instruction = "")))
        assertEquals(EditorExitRisk.Changes, risk(initial, RoutineReadingLanguage.English))
        assertEquals(EditorExitRisk.UnconfirmedSave, draft.exitRisk(true, draft.title, draft.readingLanguage, initial, true))
    }
}
