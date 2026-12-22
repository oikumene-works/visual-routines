package io.github.ewoc2026.visualroutines

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

/** Finnish editing paths, including step-specific accessible labels and feedback after renumbering. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FinnishRoutineEditorTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val backend = RecordingAtomicDocumentBackend()
    private val repository = JsonRoutineRepository(
        JsonRoutineStore(AtomicDocumentIo(backend), "editor test"), resourceExamples(),
    )
    private val id = UUID.randomUUID().toString()
    private val descriptionVisibility = "Kuvan kuvaus ei näy rutiinia tehdessä kuten tarkennus näkyy."
    private val originalImage = RoutineStepImage(
        RoutineImageSource.BUNDLED, "bed-linen-remove-sheet", RoutineImageSemanticRole.INFORMATIVE, "Oma kuvaus.",
    )
    private val steps = listOf(
        RoutineStepContent("Ota takki.", note = "Se on eteisessä.", image = originalImage),
        RoutineStepContent("Ota avain."),
    )

    private lateinit var host: View

    private fun launch(scale: Float = 1f, create: Boolean = false, initialSteps: List<RoutineStepContent> = steps) {
        RuntimeEnvironment.setFontScale(scale)
        if (!create) repository.createRoutine(id, "Bussille", initialSteps)
        val state = testState(app, repository)
        if (create) state.openManageRoutines() else state.openEditRoutine(id)
        compose.setContent {
            host = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        if (create) action("Tyhjästä").performClick()
    }

    private fun field(text: String) = compose.onNodeWithText(text)
    private fun action(text: String) = field(text).performScrollTo().assertIsDisplayed()
        .assertHasClickAction().assertHeightIsAtLeast(48.dp)
    private fun icon(text: String) = compose.onNodeWithContentDescription(text).performScrollTo()
        .assertIsDisplayed().assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    private fun checkText(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(text, layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) {
            assertFalse(text, layout.isLineEllipsized(it))
            assertTrue(text, layout.getLineLeft(it) >= -1f && layout.getLineRight(it) <= layout.size.width + 1f)
        }
    }

    private fun feedback(message: String) {
        compose.onNodeWithContentDescription(message).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
        checkText(message)
    }

    private fun imageAction() = compose.onNodeWithTag("step-1-image-action").performScrollTo().assertIsDisplayed()
        .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

    private fun checkRestoreLayout() {
        imageAction().performClick()
        feedback("Kuva on poistettu askeleesta 1.")
        // Check before scrolling. Removal at the lower edge can put the new row below the viewport.
        val restore = field("Palauta kuva").assertHasClickAction().assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val viewport = compose.onNodeWithTag("routine-editor-scroll").getUnclippedBoundsInRoot()
        val add = compose.onNodeWithTag("step-1-image-action").getUnclippedBoundsInRoot()
        val undo = restore.getUnclippedBoundsInRoot()
        assertTrue("Add $add outside $viewport", add.top >= viewport.top && add.bottom <= viewport.bottom)
        assertTrue("Restore $undo outside $viewport", undo.top >= viewport.top && undo.bottom <= viewport.bottom)
        checkText("Palauta kuva")
        val note = field("Poista tarkennus askeleesta 1").getUnclippedBoundsInRoot()
        val order = compose.onNodeWithTag("step-1-order-actions", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(note.bottom <= add.top && note.bottom <= undo.top)
        assertTrue(add.right <= undo.left || add.bottom <= undo.top)
        assertTrue(add.bottom <= order.top && undo.bottom <= order.top)
        restore.performClick()
        feedback("Kuva on palautettu askeleeseen 1.")
        field("Palauta kuva").assertDoesNotExist()
        field("Oma kuvaus.").assertExists()
        action("Vaihda kuva")
        checkText("Vaihda kuva")
    }

    private fun checkLayout(scale: Float) {
        launch(scale)
        field("Muokkaa rutiinia").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        checkText("Muokkaa rutiinia")
        field("Rutiinin nimi").performScrollTo().assert(hasText("Bussille"))
        val language = compose.onNodeWithTag("routine-reading-language").performScrollTo()
        checkText("Askelohjeiden lukukieli (TalkBack)")
        checkText("TalkBackin oletus")
        language.performClick()
        compose.onNodeWithTag("reading-language-TalkBackDefault").assertIsSelected()
        for (choice in listOf("English" to "Englanti (English)", "TalkBackDefault" to "TalkBackin oletus", "Finnish" to "Suomi")) {
            compose.onNodeWithTag("reading-language-${choice.first}").performScrollTo().assertIsDisplayed()
                .assert(hasText(choice.second)).assertHasClickAction().assertHeightIsAtLeast(48.dp)
            if (choice.first == "English") checkText(choice.second)
        }
        compose.onNodeWithTag("reading-language-Finnish").performClick()
        language.assert(hasText("Suomi"))
        field("Askeleet (2)").performScrollTo().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        field("Askel 1").performScrollTo().assert(hasText("Ota takki."))
        field("Tarkennus, askel 1").performScrollTo().assert(hasText("Se on eteisessä."))
        val hint = field(descriptionVisibility).performScrollTo()
        checkText(descriptionVisibility)
        val choice = compose.onNode(hasContentDescription("Kyllä, kuva tarvitsee kuvauksen.", substring = true))
        assertTrue(hint.getUnclippedBoundsInRoot().bottom <= choice.getUnclippedBoundsInRoot().top)
        action("Poista tarkennus askeleesta 1")
        val imageBox = imageAction().getUnclippedBoundsInRoot()
        val noteBox = field("Poista tarkennus askeleesta 1").getUnclippedBoundsInRoot()
        assertTrue(noteBox.right <= imageBox.left || noteBox.bottom <= imageBox.top)
        checkRestoreLayout()
        action("Vaihda kuva").performClick()
        val title = "Valitse kuva askeleeseen 1"
        field(title).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        checkText(title)
        action("Valitse kuva laitteelta").assertIsEnabled()
        checkText("Valitse kuva laitteelta")
        val pickerHelp = "Valitse JPEG- tai PNG-kuva. Rutiinissa käytetään kuvasta tallennettua kopiota. " +
            "Alkuperäinen kuva säilyy tallennuspaikassaan."
        field(pickerHelp).performScrollTo()
        checkText(pickerHelp)
        val choices = compose.onNodeWithTag("step-image-choices")
        choices.performScrollToKey(originalImage.assetId)
        compose.onNode(hasContentDescription("Lakanan irrottaminen.", substring = true))
            .assertIsSelected().assertHasClickAction()
        choices.performScrollToKey("everyday-handbag")
        compose.onNode(hasContentDescription("Käsilaukku.", substring = true))
            .assertIsNotSelected().assertHasClickAction().assertIsDisplayed()
        choices.performScrollToIndex(0)
        action("Palaa valitsematta kuvaa")
        checkText("Palaa valitsematta kuvaa")
        action("Palaa valitsematta kuvaa").performClick()
        field("Oma kuvaus.").assertExists()
        icon("Siirrä askel 1 ylemmäs").assertIsNotEnabled()
        icon("Siirrä askel 1 alemmas").assertIsEnabled()
        icon("Siirrä askel 2 alemmas").assertIsNotEnabled()
        action("Lisää tarkennus askeleeseen 2").performClick()
        feedback("Voit nyt kirjoittaa tarkennuksen askeleeseen 2.")
        field("Tarkennus, askel 2").performScrollTo().assertIsNotFocused()
        action("Poista tarkennus askeleesta 2").performClick()
        feedback("Askeleesta 2 poistettiin tarkennus.")
        action("Lisää askel").performClick()
        feedback("Askel 3 lisättiin.")
        field("Askel 3").performScrollTo().assertIsNotFocused()
        action("Tallenna").assertIsNotEnabled()
        icon("Poista askel 3").performClick()
        feedback("Askel 3 poistettiin. Jäljellä on 2 askelta.")
        icon("Poista askel 2").performClick()
        feedback("Askel 2 poistettiin. Jäljellä on 1 askel.")
        icon("Poista askel 1").assertIsNotEnabled()
        action("Poistu muokkauksesta").assertIsEnabled()
        action("Tallenna").performClick()
        val saved = repository.loadCatalog().routines.single { it.id == id }
        assertEquals(RoutineReadingLanguage.Finnish, saved.readingLanguage)
        assertEquals("Se on eteisessä.", saved.steps.single().supportingInstruction)
        assertEquals(originalImage, saved.steps.single().image)
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun shortKeyboardViewportShowsDescriptionLabelAndWritingLine() {
        launch(2f)
        val action = compose.onNodeWithTag("step-1-description-action")
        action.performScrollTo().performClick() // Restore the bundled description.
        action.performScrollTo().performClick() // Start a new description.
        checkDescriptionAboveKeyboard(
            "Voit kirjoittaa askeleen 1 kuvalle oman kuvauksen.",
            "Ääneen luettava kuvaus, askel 1",
            "Takaisin",
        )
    }

    @Test @Config(qualifiers = "en-w832dp-h384dp-land-mdpi")
    fun englishImageDescriptionFitsTheSameShortKeyboardViewport() {
        launch(2f)
        action("Use bundled description").performClick()
        action("Write my own image description").performClick()
        checkDescriptionAboveKeyboard(
            "You can now write your own description for the image in step 1.",
            "Image description for step 1",
            "Back",
        )
    }

    private fun checkDescriptionAboveKeyboard(invitation: String, label: String, back: String) {
        field(invitation).assertIsFocused()
        // The A36 left 146 dp for the app bar and editor above the landscape keyboard.
        val host = compose.onRoot().fetchSemanticsNode().root as View
        val scroll = compose.onNodeWithTag("routine-editor-scroll")
        val originalTop = scroll.getUnclippedBoundsInRoot().top
        fun keyboard(height: Int) {
            compose.runOnIdle {
                val type = WindowInsets.Type.ime()
                host.dispatchApplyWindowInsets(
                    WindowInsets.Builder()
                        .setInsets(type, Insets.of(0, 0, 0, height))
                        .setVisible(type, height > 0)
                        .build(),
                )
            }
            compose.waitForIdle()
        }

        keyboard(host.height - 146)
        val viewport = scroll.getUnclippedBoundsInRoot()
        assertEquals(146.dp, viewport.bottom)
        fun checkVisible(text: String) {
            val bounds = field(text).assertIsFocused().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("Field $bounds outside $viewport", bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
        }
        checkVisible(invitation)
        compose.onNodeWithContentDescription(back).assertHeightIsAtLeast(48.dp)
        field(invitation).performTextInput("A")
        checkVisible(label)
        keyboard(0)
        assertEquals(originalTop, scroll.getUnclippedBoundsInRoot().top)
        field(label).assertIsFocused()
    }

    @Test fun phonePortrait() = checkLayout(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkLayout(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkLayout(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkLayout(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkLayout(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkLayout(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkLayout(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkLayout(2f)

    @Test fun restoreSurvivesCanceledChooserReorderAndFailedSave() {
        launch()
        val before = backend.readFully()
        imageAction().performClick()
        imageAction().performClick()
        action("Palaa valitsematta kuvaa").performClick()
        field("Askel 2").performScrollTo().performTextReplacement("Ota avaimet.")
        icon("Siirrä askel 1 alemmas").performClick()
        backend.failSync = true
        action("Tallenna").performClick()
        assertArrayEquals(before, backend.readFully())
        action("Palauta kuva").performClick()
        feedback("Kuva on palautettu askeleeseen 2.")
        field("Oma kuvaus.").assertExists()
        backend.failSync = false
        action("Tallenna").performClick()
        val saved = repository.loadCatalog().routines.single { it.id == id }.steps
        assertEquals("Ota avaimet.", saved.first().instruction)
        assertNull(saved.first().image)
        assertEquals(originalImage, saved.last().image)
    }

    @Test fun choosingAnImageAfterRemovalStartsFreshAndReplacingItResetsItsRole() {
        launch()
        fun select(index: Int) {
            val asset = BundledImageLibrary.all[index]
            compose.onNodeWithTag("step-image-choices").performScrollToKey(asset.assetId)
            val name = app.getString(asset.nameResourceId)
            compose.onNode(hasContentDescription("$name.", substring = true)).performScrollTo().performClick()
        }
        action("Vaihda kuva").performClick()
        select(0)
        field("Oma kuvaus.").assertExists()
        field("Askeleen 1 kuva on vaihdettu.").assertDoesNotExist()
        imageAction().performClick()
        imageAction().performClick()
        select(0)
        feedback("Kuva on lisätty askeleeseen 1.")
        field("Palauta kuva").assertDoesNotExist()
        field("Oma kuvaus.").assertDoesNotExist()
        compose.onNode(hasContentDescription("Ei, askelohje riittää", substring = true))
            .performScrollTo().performClick()
        action("Tallenna").assertIsEnabled()
        action("Vaihda kuva").performClick()
        select(1)
        feedback("Askeleen 1 kuva on vaihdettu.")
        action("Tallenna").assertIsNotEnabled()
        imageAction().performClick()
        action("Palauta kuva").performClick()
        action("Tallenna").assertIsNotEnabled()
        imageAction().performClick()
        action("Tallenna").performClick()
        assertNull(repository.loadCatalog().routines.single { it.id == id }.steps.first().image)
    }

    @Test fun choosingKeysAndChangingTheRoutineLanguageKeepsTheUsersOwnDescription() {
        launch()
        val step = compose.onNodeWithTag("step-2-image-action")
        step.performScrollTo().performClick()
        field("Valitse kuva askeleeseen 2").assertIsDisplayed()
        val list = compose.onNodeWithTag("step-image-choices")
        for (asset in BundledImageLibrary.all) {
            list.performScrollToKey(asset.assetId)
            val name = app.getString(asset.nameResourceId)
            val description = app.getString(asset.defaultDescriptionResourceId)
            compose.onNodeWithContentDescription("$name. $description").assertHasClickAction()
                .assertIsNotSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        }
        list.performScrollToKey("everyday-keys")
        compose.onNode(hasContentDescription("Avaimet.", substring = true)).performClick()
        feedback("Kuva on lisätty askeleeseen 2.")
        compose.onAllNodesWithText(descriptionVisibility).assertCountEquals(2)
        compose.onAllNodes(hasContentDescription("Kyllä, kuva tarvitsee kuvauksen.", substring = true))[1]
            .performScrollTo().performClick()
        field("Kaksi hopeanväristä avainta samassa avainrenkaassa.").assertExists()
        compose.onNodeWithTag("routine-reading-language").performScrollTo().performClick()
        compose.onNodeWithTag("reading-language-English").performClick()
        field("Two silver keys on a round key ring.").assertExists()
        field("Oma kuvaus.").assertExists()
        compose.onNodeWithTag("step-2-description-action").performScrollTo().performClick()
        val invitation = "Voit kirjoittaa askeleen 2 kuvalle oman kuvauksen."
        val warning = "Kirjoita kuvaus tai käytä valmista kuvausta."
        field(invitation).assertIsFocused().assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        field(warning).assertDoesNotExist()
        field("Tallenna").assertIsNotEnabled()
        field(invitation).performTextReplacement(" ")
        field(warning).assertExists()
        field("Tallenna").assertIsNotEnabled()
        compose.onNodeWithTag("step-2-description-action").performScrollTo().performClick()
        field("Tallenna").assertIsEnabled()
        compose.onNodeWithTag("step-2-description-action").performScrollTo().performClick()
        field(warning).assertDoesNotExist()
        field(invitation).assertIsFocused().performTextReplacement("House keys.")
        field("Ääneen luettava kuvaus, askel 2").assertIsFocused()
        field("Tallenna").assertIsEnabled()
        step.performScrollTo().performClick()
        action("Palauta kuva").performClick()
        action("Tallenna").performClick()
        val saved = repository.loadCatalog().routines.single { it.id == id }.steps.last().image
        assertEquals(RoutineStepImage(RoutineImageSource.BUNDLED, "everyday-keys",
            RoutineImageSemanticRole.INFORMATIVE, "House keys."), saved)
    }

    private fun launchWithReader(initialSteps: List<RoutineStepContent>) {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
        launch(2f, initialSteps = initialSteps)
        compose.runOnIdle {
            if (!host.hasWindowFocus()) {
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
        }
        compose.runOnIdle { assertTrue(host.hasWindowFocus()) }
    }

    private fun moveTwice(down: Boolean) = withVirtualNodeIdentity {
        val moving = RoutineStepContent("Ota avain.")
        val others = listOf(steps.first(), RoutineStepContent("Sulje ovi.", note = "Muista myös turvalukko."))
        launchWithReader(if (down) listOf(moving) + others else others + moving)
        val direction = if (down) "alemmas" else "ylemmäs"
        fun button(number: Int) = compose.onNodeWithContentDescription("Siirrä askel $number $direction")
        val id = button(if (down) 1 else 3).performScrollTo().assertIsDisplayed().fetchSemanticsNode().id
        val provider = compose.runOnIdle { requireNotNull(host.accessibilityNodeProvider) }
        compose.runOnIdle {
            assertTrue(provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        }
        // Activate the very same node twice. Looking it up by position or scrolling would mask a lost target.
        for (number in listOf(2, if (down) 3 else 1)) {
            compose.mainClock.autoAdvance = false
            try {
                compose.runOnIdle {
                    assertTrue(host.hasReaderFocus(id))
                    assertTrue(provider.performAction(id, AccessibilityNodeInfo.ACTION_CLICK, null))
                }
                // A later scroll cannot undo a reader fallback triggered by even one missing frame.
                repeat(5) { frame ->
                    compose.mainClock.advanceTimeByFrame()
                    compose.runOnIdle { assertTrue("Lost move button on frame $frame", host.hasReaderFocus(id)) }
                }
            } finally {
                compose.mainClock.autoAdvance = true
            }
            val current = button(number).assertIsDisplayed()
            assertEquals(id, current.fetchSemanticsNode().id)
            val bounds = current.getUnclippedBoundsInRoot()
            val viewport = compose.onNodeWithTag("routine-editor-scroll").getUnclippedBoundsInRoot()
            assertTrue("Move $bounds outside $viewport", bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
            compose.runOnIdle { assertTrue(host.hasReaderFocus(id)) }
            field("Askel $number").assert(hasText(moving.instruction))
            if (number == 2) current.assertIsEnabled() else current.assertIsNotEnabled()
        }
    }

    @Test fun moveDownTwiceKeepsTheSameReaderAction() = moveTwice(down = true)

    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi")
    fun moveUpTwiceKeepsTheSameReaderAction() = moveTwice(down = false)

    @Test fun moveYieldsWhenTheReaderHasAlreadyLeftTheStep() = withVirtualNodeIdentity {
        launchWithReader(listOf(RoutineStepContent("Ota avain."), steps.first()))
        val move = icon("Siirrä askel 1 alemmas").fetchSemanticsNode().id
        val name = field("Bussille").assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(move, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            assertTrue(provider.performAction(move, AccessibilityNodeInfo.ACTION_CLICK, null))
            assertTrue(provider.performAction(name, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            assertTrue(host.hasReaderFocus(name))
        }
        feedback("Askel siirrettiin. Nyt se on toinen kahdesta.")
        field("Bussille").assertIsDisplayed()
        compose.runOnIdle { assertTrue(host.hasReaderFocus(name)) }
    }

    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun movingBetweenVisibleRowsKeepsTheFormInPlace() {
        launch(initialSteps = listOf(RoutineStepContent("Ota avain."), RoutineStepContent("Sulje ovi.")))
        val name = field("Bussille").assertIsDisplayed()
        val before = name.getUnclippedBoundsInRoot()
        compose.onNodeWithContentDescription("Siirrä askel 1 alemmas").assertIsDisplayed().performClick()
        feedback("Askel siirrettiin. Nyt se on toinen kahdesta.")
        compose.onNodeWithContentDescription("Siirrä askel 2 alemmas").assertIsDisplayed()
        assertEquals(before, name.getUnclippedBoundsInRoot())
    }

    @Test fun createAndReorderKeepTheNoteWithItsInstruction() {
        launch(create = true)
        field("Luo rutiini").assertIsDisplayed()
        field("Rutiinin nimi").performScrollTo().performTextReplacement("Kotiin")
        field("Askel 1").performScrollTo().performTextReplacement("Nouse bussiin.")
        action("Lisää tarkennus askeleeseen 1").performClick()
        val invitation = "Voit nyt kirjoittaa tarkennuksen askeleeseen 1."
        feedback(invitation)
        action("Tallenna").assertIsNotEnabled()
        action("Poistu muokkauksesta")
        feedback(invitation)
        field("Tarkennus, askel 1").performScrollTo().performTextReplacement("Linja 5.")
        compose.onNodeWithContentDescription(invitation).assertDoesNotExist()
        action("Tallenna").assertIsEnabled()
        action("Lisää askel").performClick()
        field("Askel 2").performScrollTo().performTextReplacement("Istu alas.")
        icon("Siirrä askel 1 alemmas").performClick()
        feedback("Askel siirrettiin. Nyt se on toinen kahdesta.")
        field("Askel 2").assert(hasText("Nouse bussiin."))
        field("Tarkennus, askel 2").assert(hasText("Linja 5."))
        icon("Siirrä askel 2 ylemmäs").performClick()
        feedback("Askel siirrettiin. Nyt se on ensimmäinen kahdesta.")
        field("Tarkennus, askel 1").assert(hasText("Linja 5."))
        action("Tallenna").performClick()
        field("Kotiin").performScrollTo().assertIsDisplayed()
        val saved = repository.loadCatalog().routines.single { it.name == "Kotiin" }
        assertEquals(listOf("Nouse bussiin.", "Istu alas."), saved.steps.map { it.instruction })
        assertEquals("Linja 5.", saved.steps.first().supportingInstruction)
        assertNull(saved.steps.last().supportingInstruction)
    }
}
