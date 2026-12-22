package io.github.ewoc2026.visualroutines

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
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

/** UI events and measured layouts in local Compose. No physical keyboard or speech evidence. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NameCorrectionScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val disk = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(disk), "name correction")
    private val repository = JsonRoutineRepository(store, app.bundledRoutineContent)
    private val availableHeight = mutableStateOf(Dp.Unspecified)
    private lateinit var host: View
    private var back: OnBackPressedDispatcher? = null
    private fun id(number: Int) = UUID(1, number.toLong()).toString()
    private fun launch(count: Int, editing: Boolean = true, scale: Float = 1f,
        name: String = "Aamutoimet", before: (VisualRoutinesState) -> Unit = {}): VisualRoutinesState {
        val routines = (1..count + 1).map { number ->
            storedRoutine(id(number), if (number > count) "Bussille" else name,
                listOf(RoutineStepContent("Askel $number.", "Ohje $number.")), RoutineReadingLanguage.Finnish)
        }
        store.update { StoredRoutineDocument(routines = routines) }
        val state = testState(FakeSessionStore(), repository, InMemorySettingsStore(
            HomeSettings(allowRoutineEditing = editing, showExampleRoutines = false)))
        before(state)
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            host = LocalView.current
            back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                Box(Modifier.heightIn(max = availableHeight.value)) { VisualRoutinesApp(state) }
            }
        }
        return state
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_NAME_PREVIEWS") != "1") return
        val file = File("build/reports/routine-names/$name.png")
        file.parentFile!!.mkdirs()
        compose.onRoot().captureRoboImage(file.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun list() = compose.onNodeWithTag("name-correction")
    private fun show(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        list().performScrollToNode(matcher)
        return compose.onNode(matcher).performScrollTo().assertIsDisplayed()
    }
    private fun show(text: String) = show(hasText(text))
    private fun click(label: String) {
        show(label).assertIsEnabled().assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
    }
    private fun heading(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        show(text).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) {
            assertFalse(layout.isLineEllipsized(it))
            assertTrue(layout.getLineLeft(it) >= -1f && layout.getLineRight(it) <= layout.size.width + 1f)
        }
    }
    private fun systemBack() = compose.runOnIdle { requireNotNull(back).onBackPressed() }
    private fun field() = compose.onNode(hasSetTextAction())

    @Test fun editingOffKeepsSettingsAndHomeReachableAndReturnsToTheSamePair() {
        val state = launch(2, editing = false)
        val before = disk.committedBytes()
        heading("Kahdella rutiinilla on sama nimi")
        capture("pair")
        show("1. Askel 1.")
        show("Ohje 2.")
        compose.onNodeWithText("Vaihda rutiinin 2 nimi").assertDoesNotExist()
        systemBack()
        compose.onNodeWithText("Bussille").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Aamutoimet").assertDoesNotExist()
        compose.onNodeWithText("Tarkista nimet – 2 rutiinia nimeltä Aamutoimet").performClick()
        click("Avaa asetukset")
        assertFalse(state.homeSettings.allowRoutineEditing)
        compose.onNodeWithText("Näytä tämä ohje myös ensi kerralla").performScrollTo().assertExists()
        repeat(3) { compose.onNodeWithTag("settings-title").performSemanticsAction(SemanticsActions.OnClick) { it() } }
        compose.onNodeWithContentDescription("Salli muokkaus, Pois päältä").performClick()
        compose.onNodeWithContentDescription("Takaisin").performClick()
        systemBack()
        assertArrayEquals(before, disk.committedBytes())
        click("Numeroi nimet")
        heading("Mikä rutiini säilyttää nimensä?")
        list().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.PaneTitle))
        capture("choose")
        click("Valitse rutiini 1")
        heading("Lisätäänkö rutiinin 2 nimeen numero?")
        capture("preview")
        show("Rutiinin 2 uudeksi nimeksi tulee Aamutoimet (2).")
        assertArrayEquals(before, disk.committedBytes())
        click("Tallenna uusi nimi")
        heading("Rutiineilla on nyt eri nimet")
        capture("done")
        show("Muokkaus on edelleen sallittu. Voit kytkeä sen pois päältä asetuksissa.")
        click("Etusivulle")
        compose.onNodeWithText("Aamutoimet (2)").performScrollTo().assertIsDisplayed()
        assertTrue(state.homeSettings.allowRoutineEditing)
        assertEquals(2, disk.startWriteCount)
    }

    // Simulate the space lost to the keyboard in two layouts. Never scroll to the actions
    // before checking their bounds, since that would hide the original regression.
    private fun checkEditorAfterResize(height: Dp, inline: Boolean) {
        launch(2, scale = 2f)
        click("Vaihda rutiinin 1 nimi")
        val initial = list().getUnclippedBoundsInRoot()
        compose.runOnIdle { availableHeight.value = height + 60.dp }
        compose.waitForIdle()
        compose.runOnIdle { availableHeight.value = height }
        val viewport = list().getUnclippedBoundsInRoot()
        val visibleHeight = viewport.bottom - viewport.top
        assertTrue(visibleHeight < initial.bottom - initial.top && visibleHeight <= height)
        val input = field().assertIsFocused().getUnclippedBoundsInRoot()
        val save = compose.onNodeWithText("Tallenna").assertIsEnabled().getUnclippedBoundsInRoot()
        val cancel = compose.onNodeWithText("Peruuta").assertIsEnabled().getUnclippedBoundsInRoot()
        for (bounds in listOf(input, save, cancel)) {
            assertTrue("Editor $bounds in $viewport", bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
        }
        assertTrue(input.bottom <= save.top && input.bottom <= cancel.top)
        if (inline) assertTrue(save.top == cancel.top && save.right < cancel.left)
        else assertTrue(save.bottom < cancel.top)
        compose.onNodeWithText("Peruuta").performClick()
        field().assertDoesNotExist()
        assertEquals(1, disk.startWriteCount)
    }

    @Test fun portraitKeepsBothActionsInViewAfterResize() = checkEditorAfterResize(340.dp, inline = false)

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun landscapeFitsBothActionsOnOneLineAfterResize() = checkEditorAfterResize(210.dp, inline = true)

    @Test @Config(qualifiers = "fi-w800dp-h1280dp-port-mdpi")
    fun tabletPortraitKeepsBothActionsInView() = checkEditorAfterResize(420.dp, inline = false)

    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun tabletLandscapeKeepsBothActionsInView() = checkEditorAfterResize(320.dp, inline = true)

    @Test @Config(qualifiers = "fi-w480dp-h360dp-land-mdpi")
    fun longReviewActionStacksInANarrowLandscapeWindow() {
        launch(2, scale = 2f, name = "ä".repeat(60))
        click("Numeroi nimet")
        click("Valitse rutiini 1")
        val review = show("Tarkista uudet nimet").getUnclippedBoundsInRoot()
        val cancel = compose.onNodeWithText("Peruuta").getUnclippedBoundsInRoot()
        assertTrue(review.bottom < cancel.top && review.left == cancel.left && review.right == cancel.right)
        click("Peruuta")
        assertEquals(1, disk.startWriteCount)
    }

    @Test @Config(qualifiers = "fi-w720dp-h360dp-land-mdpi")
    fun manualThenNumberedCorrectionAtDoubleTextPreservesTheNumbersAndFeedback() {
        val state = launch(3, scale = 2f)
        heading("Kolmella rutiinilla on sama nimi")
        capture("three-large")
        click("Vaihda rutiinin 1 nimi")
        capture("input-large")
        field().assertIsFocused().assertTextContains("Aamutoimet")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(10)))
        field().performTextReplacement("bussille")
        click("Tallenna")
        show("Tämänniminen rutiini on jo olemassa. Anna toinen nimi.")
        field().performTextReplacement("Aamutoimet arkipäivinä")
        click("Tallenna")
        heading("Kahdella rutiinilla on vielä sama nimi")
        show("Rutiinin 1 uusi nimi on Aamutoimet arkipäivinä. Voit taas käyttää sitä.")
        click("Numeroi nimet")
        click("Valitse rutiini 2")
        show("Rutiinin 3 uudeksi nimeksi tulee Aamutoimet (3).")
        click("Tallenna uusi nimi")
        show("Rutiinin 1 uusi nimi on Aamutoimet arkipäivinä.")
        show("Rutiinin 2 nimi on edelleen Aamutoimet.")
        show("Rutiinin 3 uusi nimi on Aamutoimet (3).")
        click("Etusivulle")
        assertEquals(AppScreen.Home, state.screen)
        assertEquals("Aamutoimet (3)", state.routine(id(3)).name)
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun tenIndependentExpansionsSurviveCancelAndBack() {
        launch(10, scale = 2f)
        heading("Ten routines have the same name")
        capture("ten-large")
        show("9 names left to change.")
        show(hasContentDescription("Show steps for routine 1")).performClick()
        show(hasContentDescription("Show steps for routine 2")).performClick()
        show("1. Askel 1.")
        show("1. Askel 2.")
        click("Number names")
        show("Ohje 2.")
        click("Choose routine 2")
        click("Cancel")
        show("1. Askel 1.")
        show("1. Askel 2.")
        click("Rename routine 2")
        field().performTextReplacement("Discard this")
        systemBack()
        click("Number names")
        systemBack()
        heading("Ten routines have the same name")
        assertEquals(1, disk.startWriteCount)
    }

    @Test @Config(qualifiers = "en-w1280dp-h800dp-land-mdpi")
    fun previewAllNinetyEightNamesAndKeepTheLastOne() {
        launch(99, scale = 2f)
        heading("99 routines have the same name")
        capture("many-large")
        click("Number names")
        list().performScrollToKey(id(99))
        compose.onNodeWithText("Choose routine 99").performScrollTo().performClick()
        show("Routine 99 will keep the name Aamutoimet.")
        click("Show all new names (98)")
        list().performScrollToKey(id(98))
        compose.onNodeWithText("Routine 98 will be called Aamutoimet (98).").performScrollTo().assertIsDisplayed()
        assertEquals(1, disk.startWriteCount)
        click("Save 98 new names")
        heading("The routines now have different names")
        show("Routine 99 is still called Aamutoimet.")
        show("Show all new names (98)")
        click("Home")
        assertEquals(2, disk.startWriteCount)
        val names = store.load().routines.map { it.title }
        assertEquals(100, names.toSet().size)
        assertEquals("Aamutoimet", names[98])
    }

    @Test fun shorterBaseAndRetryKeepTheFullOriginalAndRequireExplicitConfirmation() {
        val name = "ä".repeat(60)
        launch(2, name = name)
        click("Numeroi nimet")
        click("Valitse rutiini 1")
        show("Poista nimestä vielä 4 merkkiä.")
        field().performTextReplacement("Uusi")
        click("Tarkista uudet nimet")
        show("Rutiinin 2 uudeksi nimeksi tulee Uusi (2).")
        disk.failSync = true
        click("Tallenna uusi nimi")
        show("Nimien tallentaminen ei onnistunut. Yritä uudelleen.")
        assertEquals(name, store.load().routines[1].title)
        disk.failSync = false
        disk.readFailuresAfterCommit = 2
        click("Tallenna uusi nimi")
        assertEquals(3, disk.startWriteCount)
        click("Tarkista ja yritä tarvittaessa uudelleen")
        heading("Rutiineilla on nyt eri nimet")
        assertEquals(3, disk.startWriteCount)
        assertEquals(listOf(name, "Uusi (2)", "Bussille"), store.load().routines.map { it.title })
    }

    private fun enableReader() {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
    }

    private fun SemanticsNodeInteraction.moveReaderHere() {
        val target = fetchSemanticsNode().id
        compose.runOnIdle {
            if (!host.hasWindowFocus()) {
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(target, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        }
    }

    private fun SemanticsNodeInteraction.assertRejectedName(message: String) {
        val field = assertIsDisplayed().assertIsFocused().fetchSemanticsNode().id
        compose.runOnIdle {
            val info = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(field))
            assertTrue(info.isVisibleToUser && info.isEditable && info.isFocused)
            assertTrue("Reading focus did not follow input focus", info.isAccessibilityFocused)
            assertTrue(info.isContentInvalid)
            assertEquals(message, info.error.toString())
        }
        compose.onNodeWithText(message, useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
    }

    @Test fun focusingTheEditorDoesNotAnnounceItsImageButtons() {
        enableReader()
        launch(1) {
            it.openCreateRoutine(CreateRoutineDraft("Aamutoimet", List(3) { RoutineStepContent("Step $it") }))
        }
        compose.runOnIdle {
            val buttons = (host as ViewGroup).descendants.filterIsInstance<android.widget.Button>().toList()
            assertEquals(3, buttons.size)
            val entering = AccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
            host.dispatchPopulateAccessibilityEvent(entering)
            assertTrue("Unexpected button names on editor focus: ${entering.text}", entering.text.isEmpty())
            for (button in buttons) {
                val own = AccessibilityEvent(AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
                button.dispatchPopulateAccessibilityEvent(own)
                assertEquals(listOf("Lisää kuva"), own.text.map { it.toString() })
            }
        }
    }

    @Test fun rejectedSaveReturnsBothKindsOfFocusToTheNameAndExposesOneError() {
        enableReader()
        val state = launch(1, scale = 2f) {
            it.openCreateRoutine(CreateRoutineDraft("Aamutoimet", List(3) { RoutineStepContent("Step $it") }))
        }
        val draft = state.screen
        val name = compose.onAllNodes(hasSetTextAction()).onFirst()
        val message = app.getString(R.string.name_taken)
        repeat(2) {
            val save = compose.onNodeWithText("Tallenna").performScrollTo()
            save.moveReaderHere()
            save.performClick()
            name.assertRejectedName(message)
            assertSame(draft, state.screen)
            assertEquals(1, disk.startWriteCount)
        }
        name.performTextReplacement("Ilta")
        name.assertIsFocused().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        compose.onNodeWithText(message, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Tallenna").performScrollTo().performClick()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(3, store.load().routines.last().steps.size)
    }

    @Test @Config(qualifiers = "en-w720dp-h360dp-land-mdpi")
    fun renamingAnExistingRoutineKeepsItsOwnNameAvailableAfterAConflict() {
        enableReader()
        val state = launch(1) { it.openEditRoutine(id(2)) }
        val original = store.load().routines
        val writes = disk.startWriteCount
        val name = compose.onNodeWithText("Routine name")
        name.performTextReplacement("Aamutoimet")
        val save = compose.onNodeWithText("Save").performScrollTo()
        save.moveReaderHere()
        save.performClick()
        name.assertRejectedName("A routine already has this name. Enter a different name.")
        assertEquals(original, store.load().routines)

        // A later layout must not undo the reader's own navigation.
        val back = compose.onNodeWithContentDescription("Back")
        back.moveReaderHere()
        availableHeight.value = 320.dp
        val target = back.assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle { assertTrue(host.hasReaderFocus(target)) }
        name.performTextReplacement("Bussille")
        save.performScrollTo().performClick()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        assertEquals(original, store.load().routines)
        assertEquals(writes, disk.startWriteCount)
    }

    @Test fun ordinaryEditorShowsTypedNameErrorsAndKeepsTheUnchangedDraft() {
        val state = launch(1) { it.openCreateRoutine(CreateRoutineDraft("Aamutoimet", listOf(RoutineStepContent("Go")))) }
        val draft = state.screen
        fun save() = compose.onNodeWithText("Tallenna").performScrollTo().performClick()
        fun input() = compose.onAllNodes(hasSetTextAction()).onFirst()
        save()
        input().assertIsFocused().assertTextContains("Aamutoimet")
        compose.onNodeWithText("Tämänniminen rutiini on jo olemassa. Anna toinen nimi.").assertIsDisplayed()
        input().performTextReplacement("👩‍🔬".repeat(61))
        save()
        compose.onNodeWithText("Poista nimestä vielä yksi merkki.").assertIsDisplayed()
        input().performTextReplacement("\u200b")
        save()
        compose.onNodeWithText("Kirjoita nimi, jossa on ainakin yksi näkyvä merkki.").assertIsDisplayed()
        assertSame(draft, state.screen)
        assertEquals(1, disk.startWriteCount)
        input().performTextReplacement("Ilta")
        save()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals("Go", store.load().routines.last().steps.single().instruction)
    }
}
