package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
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

/** Restores real editor fields, including position, without implicitly saving the draft. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorWritingPositionTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private fun freshState() = testState(app, app.routineRepository)
    private var state = lazy { freshState() }
    private val restoration = StateRestorationTester(compose)
    private lateinit var focusManager: FocusManager
    private val steps = listOf(
        RoutineStepContent("First instruction", id = "11111111-1111-4111-8111-111111111111"),
        RoutineStepContent("Second instruction", note = "Keep this note", id = "33333333-3333-4333-8333-333333333333", image = RoutineStepImage(
            source = RoutineImageSource.BUNDLED,
            assetId = "bed-linen-remove-sheet",
            semanticRole = RoutineImageSemanticRole.INFORMATIVE,
            descriptionOverride = "A sheet being lifted",
        )),
    )

    private fun launch(fontScale: Float = 1f, create: Boolean = false) {
        if (create) state.value.openCreateRoutine(CreateRoutineDraft("Writing draft", steps)) else {
            app.routineRepository.createRoutine(ROUTINE_ID, "Writing draft", steps)
            state = lazy { freshState() }
            state.value.openEditRoutine(ROUTINE_ID)
        }
        restoration.setContent {
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                VisualRoutinesApp(state.value)
            }
        }
    }

    private fun restore() {
        compose.runOnIdle { state = lazy { freshState() } }
        restoration.emulateSavedInstanceStateRestore()
    }

    private fun field(label: String) = compose.onNodeWithText(label)
    private fun text(label: String) = field(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun assertSelection(label: String, selection: TextRange) {
        assertEquals(selection, field(label).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
    }

    private fun checkContinuation(label: String, selection: TextRange, fontScale: Float = 1f, create: Boolean = false) {
        launch(fontScale, create)
        compose.onAllNodes(isFocused()).assertCountEquals(0)
        val original = app.routineRepository.loadCatalog().routines
        val draftText = "Unsaved " + text(label)
        field(label).performScrollTo().performTextReplacement(draftText)
        field(label).performTextInputSelection(selection)
        restore()
        // No click or scroll after restoration: focus and visibility must return themselves.
        field(label).assertIsFocused().assertIsDisplayed()
        assertSelection(label, selection)
        assertEquals(draftText, text(label))
        assertEquals(original, app.routineRepository.loadCatalog().routines)
        field(label).performTextInput("X")
        val continued = draftText.replaceRange(selection.min, selection.max, "X")
        assertEquals(continued, text(label))
        assertSelection(label, TextRange(selection.min + 1))
        compose.onNodeWithText("Save").performScrollTo().performClick()
        val saved = app.routineRepository.loadCatalog().routines.single { it.id in freshState().userRoutineIds }
        assertEquals(if (label == "Routine name") continued else "Writing draft", saved.name)
        assertEquals(if (label == "Step 2") continued else steps[1].instruction, saved.steps[1].instruction)
        assertEquals(if (label == "Note for step 2") continued else steps[1].note, saved.steps[1].supportingInstruction)
        assertEquals(steps.map { it.id }, saved.steps.map { it.id })
        assertEquals(steps[1].image?.copy(descriptionOverride =
            if (label == "Image description for step 2") continued else steps[1].image?.descriptionOverride), saved.steps[1].image)
    }

    @Test fun nameCaretSurvivesFreshStateAndCreateRestoration() =
        checkContinuation("Routine name", TextRange(4), create = true)

    @Test fun instructionSelectionSurvivesRestoration() =
        checkContinuation("Step 2", TextRange(8, 12))

    @Test fun deletionNamesTheRemovedPositionAndTheNewTotal() {
        launch(2f)
        field("Add step").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Delete step 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Deleted step 1. The routine now has 2 steps.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete step 2").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Deleted step 2. The routine now has 1 step.").assertIsDisplayed()
        assertEquals("Second instruction", text("Step 1"))
    }

    @Test fun addingANoteInvitesWritingWithoutTakingFocus() {
        launch()
        field("Add note to step 1").performScrollTo().performClick()
        val invitation = compose.onNodeWithContentDescription("You can now write a note for step 1.")
        invitation.assertIsDisplayed()
        val note = field("Note for step 1").performScrollTo().assertIsNotFocused()
        assertEquals("", text("Note for step 1"))
        note.performTextReplacement("Keep the key.")
        invitation.assertDoesNotExist()
    }

    @Test fun noteActionsIdentifyTheCurrentStepAfterReordering() {
        fun noteAction(step: Int, label: String) = field(label)
            .assert(hasAnyAncestor(hasTestTag("step-$step-content-actions")))
            .assertHasClickAction()

        launch()
        noteAction(1, "Add note to step 1")
        noteAction(2, "Remove note from step 2")
        compose.onNodeWithContentDescription("Move step 2 up").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Step moved. Now it is the first of two.").assertIsDisplayed()
        assertEquals("Keep this note", text("Note for step 1"))
        noteAction(1, "Remove note from step 1")
        noteAction(2, "Add note to step 2").performScrollTo().performClick()
        assertEquals("", text("Note for step 2"))
        noteAction(1, "Remove note from step 1")
        noteAction(2, "Remove note from step 2").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Removed note from step 2.").assertIsDisplayed()
        field("Note for step 2").assertDoesNotExist()
        assertEquals("Keep this note", text("Note for step 1"))
        noteAction(1, "Remove note from step 1").performScrollTo().performClick()
        noteAction(1, "Add note to step 1")
        noteAction(2, "Add note to step 2")
    }

    @Test @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun noteSelectionOnPhoneWithLargeText() =
        checkContinuation("Note for step 2", TextRange(8, 12), 2f)

    @Test @Config(qualifiers = "w915dp-h412dp-mdpi")
    fun descriptionCaretOnLandscapePhoneWithLargeText() =
        checkContinuation("Image description for step 2", TextRange(10), 2f)

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun noteSelectionOnTabletWithLargeText() =
        checkContinuation("Note for step 2", TextRange(8, 12), 2f)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun descriptionCaretOnLandscapeTabletWithLargeText() =
        checkContinuation("Image description for step 2", TextRange(10), 2f)

    @Test fun selectionFollowsMovedStepAndCancelLeavesStoredRoutineUnchanged() {
        launch()
        val original = app.routineRepository.loadCatalog().routines
        field("Step 2").performScrollTo().performTextReplacement("Unsaved second instruction")
        field("Step 2").performTextInputSelection(TextRange(8, 14))
        compose.onNode(hasContentDescription("Move step 2 up") and hasAnyAncestor(hasTestTag("step-2-order-actions")))
            .performScrollTo().performClick()
        restore()
        field("Step 1").assertIsFocused().assertIsDisplayed()
        assertEquals("Unsaved second instruction", text("Step 1"))
        assertSelection("Step 1", TextRange(8, 14))
        assertEquals("Keep this note", text("Note for step 1"))
        assertEquals("A sheet being lifted", text("Image description for step 1"))
        field("Step 1").performTextInput("changed")
        assertEquals("Unsaved changed instruction", text("Step 1"))
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Leave without saving").performScrollTo().performClick()
        assertEquals(original, app.routineRepository.loadCatalog().routines)
    }

    @Test fun removedFocusedNoteIsNotRestoredOrTransferredToAnotherField() {
        launch()
        field("Note for step 2").performScrollTo().performTextInputSelection(TextRange(5))
        field("Remove note from step 2").performScrollTo().performClick()
        restore()
        field("Note for step 2").assertDoesNotExist()
        compose.onAllNodes(isFocused()).assertCountEquals(0)
        assertEquals("Second instruction", text("Step 2"))
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertNull(app.routineRepository.loadCatalog().routines.single { it.id == ROUTINE_ID }.steps[1].supportingInstruction)
    }

    @Test fun movingFocusKeepsSelectionsWithoutReopeningAnInactiveField() {
        launch()
        field("Routine name").performScrollTo().performTextInputSelection(TextRange(3))
        field("Note for step 2").performScrollTo().performTextInputSelection(TextRange(4, 8))
        restore()
        field("Routine name").assertIsNotFocused()
        assertSelection("Routine name", TextRange(3))
        field("Note for step 2").assertIsFocused()
        assertSelection("Note for step 2", TextRange(4, 8))
        compose.runOnIdle { focusManager.clearFocus() }
        compose.onAllNodes(hasSetTextAction() and isFocused()).assertCountEquals(0)
        val inactiveSelection = field("Note for step 2").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        restore()
        compose.onAllNodes(hasSetTextAction() and isFocused()).assertCountEquals(0)
        assertSelection("Note for step 2", inactiveSelection)
    }

    private companion object { const val ROUTINE_ID = "22222222-2222-4222-8222-222222222222" }
}
