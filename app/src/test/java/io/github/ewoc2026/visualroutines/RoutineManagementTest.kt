package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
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

/** Checks the management list, card traversal and links to the matching Home actions. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineManagementTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val backend = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(backend), "routine management test")
    private val repository = JsonRoutineRepository(
        store, app.bundledRoutineContent,
    )
    private val longName = "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
    private val manage = "Hallitse rutiineja"
    private val fromScratch = "Tyhjästä"
    private val fromAnother = "Toisen pohjalta"
    private val chooserTitle = "Valitse rutiini uuden pohjaksi"
    private val guidance = "Rutiini kopioidaan, ja voit muokata kopiota ennen tallentamista. " +
        "Alkuperäinen rutiini säilyy ennallaan."
    private val reorder = "Muuta rutiinien järjestystä"
    private val empty = "Sinulla ei ole vielä omia rutiineja."
    private val hint = "Et voi muokata rutiinia tai poistaa sitä, kun suoritus on kesken. " +
        "Tee rutiini loppuun tai valitse etusivulla Poista keskeneräinen suoritus."
    private val paused = UUID.randomUUID().toString()
    private val editable = UUID.randomUUID().toString()

    private fun freshState() = testState(app, repository)

    private fun create(name: String, count: Int, id: String = UUID.randomUUID().toString()) {
        store.seedLegacyRoutine(id, name, (1..count).map { RoutineStepContent("Askel $it") })
    }

    private fun launch(scale: Float, pausedRun: Boolean = false): VisualRoutinesState {
        val state = freshState()
        if (pausedRun) {
            state.startRoutine(paused)
            state.done()
            state.confirmPause()
        }
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        compose.onNodeWithContentDescription(manage).assertIsDisplayed().performClick()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        val heading = compose.onNodeWithText(manage).assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        checkText(heading)
        button("Takaisin", 1f)
        return state
    }

    private fun checkText(node: SemanticsNodeInteraction) {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) { i ->
            assertFalse(layout.isLineEllipsized(i))
            val left = layout.getLineLeft(i)
            val right = layout.getLineRight(i)
            assertTrue("${layout.layoutInput.text} line $i spans $left..$right of ${layout.size.width} px",
                left >= -1f && right <= layout.size.width + 1f)
        }
    }

    private fun index(value: Float) = SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, value)

    private fun button(label: String, order: Float, scroll: Boolean = false): SemanticsNodeInteraction {
        val node = compose.onNodeWithContentDescription(label)
        if (scroll) node.performScrollTo()
        return node.assertIsDisplayed().assertIsEnabled().assertHasClickAction().assert(index(order))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    private fun cardText(text: String, order: Float) {
        val node = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed().assert(index(order))
        checkText(node)
    }

    private fun checkCreationActions() {
        compose.onNodeWithText("Luo rutiini").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertHasNoClickAction()
        val buttons = listOf(fromScratch, fromAnother).map { label ->
            val action = compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
                .assertIsEnabled().assertHasClickAction().assertHeightIsAtLeast(48.dp)
                .assertContentDescriptionEquals(if (label == fromScratch) "Luo rutiini tyhjästä"
                    else "Luo rutiini toisen rutiinin pohjalta")
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            checkText(compose.onNodeWithText(label, useUnmergedTree = true))
            action
        }
        assertTrue(buttons.first().getUnclippedBoundsInRoot().bottom <= buttons.last().getUnclippedBoundsInRoot().top)
    }

    private fun exampleTab() = compose.onNode(
        hasText("Esimerkkirutiinit") or hasContentDescription("Esimerkkirutiinit"),
    )

    private fun checkExampleChooser() {
        compose.onNodeWithText(fromAnother).performScrollTo().performClick()
        checkText(compose.onNodeWithText(chooserTitle).assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
        checkText(compose.onNodeWithText(guidance).performScrollTo().assertIsDisplayed())
        val groups = listOf(compose.onNodeWithText("Omat rutiinit"), exampleTab())
        for (group in groups) {
            group.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
        checkText(compose.onNodeWithText("Omat rutiinit", useUnmergedTree = true))
        checkText(compose.onNode(
            hasText("Esimerkkirutiinit") or hasText("Esimerkki-\nrutiinit"), useUnmergedTree = true,
        ))
        val fixed = groups.map { it.getUnclippedBoundsInRoot() }
        compose.onNodeWithText("Omat rutiinit").assertIsSelected()
        compose.onNodeWithTag("copy-sources").performScrollToKey(editable)
        checkText(compose.onNodeWithText(longName, useUnmergedTree = true).assertIsDisplayed())
        compose.onNode(hasText(longName) and hasText("12 askelta")).assertHasClickAction()
            .assertContentDescriptionEquals("$longName. Askelia on 12.")
        assertEquals(fixed, groups.map { it.getUnclippedBoundsInRoot() })
        exampleTab().performClick()
        for (example in resourceExamples()) {
            compose.onNodeWithTag("copy-sources").performScrollToKey(example.id)
            val label = hasText(example.name) and hasText("${example.steps.size} askelta")
            compose.onNode(label).performScrollTo().assertIsDisplayed().assertHasClickAction()
                .assertHeightIsAtLeast(48.dp)
            checkText(compose.onNodeWithText(example.name, useUnmergedTree = true))
        }
        compose.onNodeWithContentDescription("Takaisin").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText(manage).assertIsDisplayed()
    }

    private fun checkList(scale: Float) {
        create("Aamu", 2, paused)
        repeat(8) { create("Oma rutiini $it", 1) }
        create(longName, 12, editable)
        val state = launch(scale, pausedRun = true)
        val progress = requireNotNull(state.activeSession)
        val original = backend.readFully()
        button(reorder, 2f)
        checkCreationActions()
        checkExampleChooser()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        compose.onNodeWithText(empty).assertDoesNotExist()
        cardText("Aamu", 0f)
        cardText("2 askelta", 1f)
        cardText(hint, 2f)
        compose.onNodeWithContentDescription("Muokkaa rutiinia ”Aamu”").assertDoesNotExist()
        compose.onNodeWithContentDescription("Poista rutiini ”Aamu”").assertDoesNotExist()
        cardText(longName, 0f)
        cardText("12 askelta", 1f)
        val edit = button("Muokkaa rutiinia ”$longName”", 2f, scroll = true)
        val delete = button("Poista rutiini ”$longName”", 3f, scroll = true)
        assertTrue(edit.getUnclippedBoundsInRoot().right <= delete.getUnclippedBoundsInRoot().left)
        button("Takaisin", 1f).performClick()
        assertEquals(AppScreen.Home, state.screen)
        compose.onNodeWithText("Poista keskeneräinen suoritus").performScrollTo().assertIsDisplayed()
        assertArrayEquals(original, backend.readFully())
        assertEquals(progress, freshState().activeSession)
    }

    @Test fun oneStepCopyChoiceKeepsTheVisibleCountAndSpeaksTheNumberLast() {
        create("Aamu", 1)
        launch(1f)
        compose.onNodeWithText(fromAnother).performScrollTo().performClick()
        compose.onNode(hasText("Aamu") and hasText("1 askel")).performScrollTo()
            .assertHasClickAction().assertContentDescriptionEquals("Aamu. Askelia on 1.")
    }

    @Test fun phonePortrait() = checkList(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkList(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkList(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkList(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkList(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkList(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkList(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkList(2f)

    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi")
    fun emptyPersonalListWithExamplesKeepsBothCreationActions() {
        val state = launch(2f)
        assertTrue(state.routines.isNotEmpty())
        assertTrue(state.userRoutineIds.isEmpty())
        compose.onNodeWithContentDescription(reorder).assertDoesNotExist()
        checkCreationActions()
        checkText(compose.onNodeWithText(empty).performScrollTo().assertIsDisplayed())
        compose.onNodeWithText(fromAnother).performScrollTo().performClick()
        exampleTab().assertIsSelected()
        compose.onNodeWithText("Omat rutiinit").performClick().assertIsSelected()
        val title = "Tässä ryhmässä ei vielä ole rutiineja."
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText(title))
        checkText(compose.onNodeWithText(title).assertIsDisplayed())
        val body = "Voit valita pohjan Esimerkkirutiinit-ryhmästä."
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText(body))
        checkText(compose.onNodeWithText(body).assertIsDisplayed())
    }

    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi")
    fun allFinnishInstructionsWrapAndRemainReachableWithLargeText() {
        val state = freshState()
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        for (example in state.exampleRoutines) {
            compose.onNodeWithText(example.name).performScrollTo().performClick()
            compose.onNodeWithText("Aloita").performScrollTo().performClick()
            for ((index, step) in example.steps.withIndex()) {
                val instruction = compose.onNodeWithText(step.instruction, useUnmergedTree = true)
                    .performScrollTo().assertIsDisplayed()
                checkText(instruction)
                val action = if (index == example.steps.lastIndex) "Tehty" else "Tehty → seuraava askel"
                compose.onNodeWithText(action).assertIsDisplayed().performClick()
            }
            compose.onNodeWithText("Palaa etusivulle").performScrollTo().performClick()
        }
    }

    @Test fun hiddenExamplesRemainAvailableAlongsidePausedPersonalRoutines() {
        create("Aamu", 2, paused)
        val state = launch(1f, pausedRun = true)
        val original = backend.readFully()
        val progress = requireNotNull(state.activeSession)
        compose.runOnIdle { state.updateShowExampleRoutines(false) }
        assertEquals(listOf("Aamu"), state.homeRoutines.map { it.name })
        compose.onNodeWithText(fromAnother).performScrollTo().performClick()
        compose.onNodeWithText("Omat rutiinit").assertIsSelected()
        compose.onNodeWithText("Aamu").assertHasClickAction()
        exampleTab().performClick()
        compose.onNodeWithText("Aamu").assertDoesNotExist()
        val source = state.exampleRoutines.last()
        compose.onNodeWithTag("copy-sources").performScrollToKey(source.id)
        compose.onNodeWithText(source.name).performScrollTo().performClick()
        val draft = (state.screen as AppScreen.CreateRoutine).draft
        assertEquals("${source.name} (kopio)", draft.title)
        assertEquals(source.steps.map { it.instruction }, draft.steps.map { it.instruction })
        assertEquals(RoutineReadingLanguage.Finnish, draft.readingLanguage)
        compose.onNodeWithText("Rutiinin nimi").assert(hasText(draft.title))
        compose.onNodeWithContentDescription("Takaisin").performClick()
        assertEquals(AppScreen.ChooseRoutine, state.screen)
        exampleTab().assertIsSelected()
        compose.onNodeWithText(source.name).assertIsDisplayed()
        assertArrayEquals(original, backend.readFully())
        assertEquals(progress, freshState().activeSession)
    }

    @Test fun oneRoutineOpensTheMatchingEditorAndHasNoOrderAction() {
        create(longName, 1, editable)
        val state = launch(1f)
        compose.onNodeWithContentDescription(reorder).assertDoesNotExist()
        compose.onNodeWithText(empty).assertDoesNotExist()
        compose.onNodeWithText(hint).assertDoesNotExist()
        cardText("1 askel", 1f)
        val excess = routineNameLength(longName) - ROUTINE_NAME_LIMIT
        cardText("Nimi ylittää 60 merkin rajan $excess merkillä. Voit pitää nimen tai lyhentää sitä.", 1.5f)
        button("Muokkaa rutiinia ”$longName”", 2f, scroll = true).performClick()
        val editor = state.screen as AppScreen.EditRoutine
        assertEquals(editable, editor.routineId)
        assertEquals(longName, editor.draft.title)
    }

    @Test fun discardingTheRunRestoresTheActionsOnTheSameRoutine() {
        create("Aamu", 2, paused)
        val state = launch(1f, pausedRun = true)
        val original = backend.readFully()
        cardText(hint, 2f)
        compose.onNodeWithText(hint).assertDiscardGuidance("Poista keskeneräinen suoritus")
        button("Takaisin", 1f).performClick()
        compose.onNodeWithText("Poista keskeneräinen suoritus").performScrollTo().performClick()
        compose.onNode(hasText("Poista keskeneräinen suoritus") and hasAnyAncestor(isDialog()))
            .performScrollTo().performClick()
        compose.onNodeWithContentDescription(manage).performClick()
        compose.onNodeWithText(hint).assertDoesNotExist()
        button("Muokkaa rutiinia ”Aamu”", 2f, scroll = true)
        button("Poista rutiini ”Aamu”", 3f, scroll = true)
        assertNull(state.activeSession)
        assertNull(freshState().activeSession)
        assertArrayEquals(original, backend.readFully())
    }
}
