package io.github.ewoc2026.visualroutines

import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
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

/** Reachability, accessible names and live regions. Actual speech needs a separate listener. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PerRoutineScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val disk = RecordingAtomicDocumentBackend()
    private val f = ProgressFixture()
    private val steps = (1..5).map { RoutineStepContent("Instruction $it") }
    private val first = UUID.randomUUID().toString()
    private val second = UUID.randomUUID().toString()
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val announcement = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
    private lateinit var host: View
    private fun fresh() = testState(f.open(disk, content = app.routineRepository.bundledContent), app.routineRepository)

    private fun enableTouchExploration() {
        val accessibility = shadowOf(app.getSystemService(AccessibilityManager::class.java))
        accessibility.setEnabled(true)
        accessibility.setTouchExplorationEnabled(true)
    }

    private fun hasAccessibilityFocus(id: Int) =
        requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(id)).isAccessibilityFocused

    private fun launch(state: VisualRoutinesState, scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            host = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
    }

    private fun button(label: String) = compose.onNodeWithText(label).performScrollTo()
        .assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)

    private fun assertResumeVisible(description: String, step: Int) {
        // Check the automatic return before any performScrollTo can hide a regression.
        val title = compose.onNodeWithContentDescription(description).assert(heading)
        val resume = compose.onNodeWithText(app.getString(R.string.resume_from_step, step))
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
        val viewport = compose.onNodeWithTag("home-routines").getUnclippedBoundsInRoot()
        val titleBounds = title.getUnclippedBoundsInRoot()
        val actionBounds = resume.getUnclippedBoundsInRoot()
        assertTrue(
            "Heading $titleBounds, resume $actionBounds, viewport $viewport",
            titleBounds.top >= viewport.top && titleBounds.bottom <= actionBounds.top &&
                actionBounds.bottom <= viewport.bottom,
        )
        title.assertIsDisplayed()
        resume.assertIsDisplayed()
    }

    private fun twoCards(scale: Float, finnish: Boolean) {
        for (id in listOf(first, second)) app.seedLegacyRoutine(id, "Bussille", steps)
        val state = fresh()
        val correction = (state.screen as AppScreen.CorrectNames).view
        correction.choose()
        correction.select(correction.rows.last())
        correction.confirm()
        correction.home()
        val order = state.homeRoutines.take(2).map { it.id }
        val target = order.last()
        val other = order.first()
        with(state) {
            updateShowExampleRoutines(false)
            // Pause in reverse order. Names alone cannot identify the intended card.
            openHomeWithPausedSession(target, 4)
            openHomeWithPausedSession(other, 2)
        }
        val before = state.progress.runs.getValue(other)
        state.continueRoutine(state.progress.runs.getValue(target))
        launch(state, scale)
        compose.runOnIdle { state.requestPause(); state.confirmPause() }
        compose.waitForIdle()
        val a = if (finnish) "Keskeneräinen suoritus, Bussille (1). Toinen askel viidestä"
            else "Paused routine, Bussille (1). Step 2 of 5"
        val b = if (finnish) "Keskeneräinen suoritus, Bussille. Neljäs askel viidestä"
            else "Paused routine, Bussille. Step 4 of 5"
        assertResumeVisible(b, 4)
        assertNull(state.homeReveal)
        val firstHeading = compose.onNodeWithContentDescription(a).assert(heading)
        val secondHeading = compose.onNodeWithContentDescription(b).assert(heading)
        secondHeading.assert(!SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused))
        assertTrue(firstHeading.getUnclippedBoundsInRoot().top < secondHeading.getUnclippedBoundsInRoot().top)
        compose.onNodeWithText(app.getString(R.string.home_supporting_text)).assertDoesNotExist()
        compose.onNodeWithText("Bussille").assertDoesNotExist()
        val discard = app.getString(R.string.discard_run_action)
        disk.failSync = true
        compose.onAllNodesWithText(discard).assertCountEquals(2)[1].performScrollTo().performClick()
        compose.onNode(hasText(discard) and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.discard_failed)).assert(announcement).performScrollTo().assertIsDisplayed()
        assertNotNull(state.progress.runs[target]?.discard)
        assertEquals(before, state.progress.runs[other])
        disk.failSync = false
        disk.readFailuresAfterCommit = 3
        button(app.getString(R.string.retry_discard)).performClick()
        compose.onNodeWithText(app.getString(R.string.discard_unconfirmed)).assert(announcement)
            .performScrollTo().assertIsDisplayed()
        disk.readFailuresAfterCommit = 0
        button(app.getString(R.string.retry_discard)).performClick()
        secondHeading.assertDoesNotExist()
        compose.onNodeWithText("Bussille").performScrollTo().assertIsDisplayed()
        button(app.getString(R.string.resume_from_step, 2)).performClick()
        assertEquals(before, state.currentRun)
        assertEquals(before, fresh().unfinishedRuns.single())
    }

    @Test
    fun pauseTargetsOnlyTheReturnedHeadingWithTouchExploration() {
        enableTouchExploration()
        for (id in listOf(first, second)) app.seedLegacyRoutine(id, "Bussille", steps)
        val state = fresh()
        val correction = (state.screen as AppScreen.CorrectNames).view
        correction.choose()
        correction.select(correction.rows.last())
        correction.confirm()
        correction.home()
        val order = state.homeRoutines.take(2).map { it.id }
        with(state) {
            updateShowExampleRoutines(false)
            for (id in order) openHomeWithPausedSession(id, 2)
        }
        val titles = compose.onAllNodesWithContentDescription("Paused routine, Bussille", substring = true)
        val focusable = SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused)
        launch(state, 1f)
        titles.assertCountEquals(2)
        val initialIds = titles.fetchSemanticsNodes().map { it.id }
        compose.runOnIdle { assertFalse(initialIds.any(::hasAccessibilityFocus)) }
        compose.runOnIdle { state.continueRoutine(state.progress.runs.getValue(order.last())) }
        compose.runOnIdle { state.requestPause() }
        compose.runOnIdle { state.confirmPause() }
        compose.waitForIdle()
        titles[0].assert(!focusable)
        titles[1].assert(heading).assertIsDisplayed().assert(!focusable)
        assertNull(state.homeReveal)
        val firstId = titles[0].fetchSemanticsNode().id
        val secondId = titles[1].fetchSemanticsNode().id
        compose.runOnIdle {
            assertFalse(hasAccessibilityFocus(firstId))
            assertTrue(hasAccessibilityFocus(secondId))
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(firstId, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            // A later scroll request for the same card must respect the reader's new position.
            state.openRoutine(order.last())
        }
        compose.runOnIdle { assertTrue(hasAccessibilityFocus(firstId)) }
    }

    @Test fun phonePortrait() = twoCards(1f, false)
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun phoneLandscape() = twoCards(1f, false)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortrait() = twoCards(1f, false)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscape() = twoCards(1f, false)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun phoneLarge() = twoCards(2f, true)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun phoneLandscapeLarge() = twoCards(2f, true)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = twoCards(2f, true)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun tabletLandscapeLarge() = twoCards(2f, true)

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun threeChoicesAtLargeTextAndVolatilePauseRemainReachable() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        val state = fresh().apply { openRoutine(first) }
        disk.failSync = true
        launch(state, 2f)
        button("Aloita").performClick()
        compose.onNodeWithText("Etenemisen tallennus ei nyt onnistu.").assert(heading).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.start_without_saving_explanation)).performScrollTo().assertIsDisplayed()
        button("Yritä tallentaa uudelleen")
        button("Älä aloita rutiinia").performClick()
        assertEquals(AppScreen.RoutineStart(first), state.screen)
        button("Aloita").performClick()
        button("Aloita ilman tallennusta").performClick()
        compose.runOnIdle { state.requestPause() }
        compose.onNodeWithText(app.getString(R.string.pause_without_saving)).performScrollTo().assertIsDisplayed()
        button("Palaa etusivulle").performClick()
        compose.onNodeWithText(app.getString(R.string.home_without_saving)).performScrollTo().assertIsDisplayed()
        button("Jatka askeleesta 1").performClick()
        assertTrue(requireNotNull(state.currentRun).withoutSaving)
        assertNull(disk.committedBytes())
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun uncertainStartShowsNameAndRetryWithoutOfferingAnUnsavedDuplicate() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        val state = fresh().apply { openRoutine(first) }
        disk.readFailuresAfterCommit = 3
        launch(state, 2f)
        button("Aloita").performClick()
        compose.onNode(hasText("Bussille") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Sovellus ei pystynyt varmistamaan, tallentuiko tämän rutiinin ensimmäinen askel jatkamiskohdaksi.")
            .assert(heading).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Aloita ilman tallennusta").assertDoesNotExist()
        button("Palaa etusivulle")
        button("Yritä tallentaa uudelleen").performClick()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(1, disk.startWriteCount)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun readFailureLeavesTheDocumentIntactAndRetryRebuildsTheCards() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        fresh().openHomeWithPausedSession(first, 2)
        val saved = requireNotNull(disk.committedBytes())
        val damaged = byteArrayOf(123)
        AtomicDocumentIo(disk).replace(damaged)
        val state = fresh()
        launch(state, 2f)
        val alert = compose.onNodeWithText(app.getString(R.string.progress_unreadable), substring = true)
        alert.assert(announcement).assertIsDisplayed()
        button("Yritä uudelleen").performClick()
        assertArrayEquals(damaged, disk.committedBytes())
        AtomicDocumentIo(disk).replace(saved)
        button("Yritä uudelleen").performClick()
        alert.assertDoesNotExist()
        button("Jatka askeleesta 2")
    }

    private fun checkFinishGuidance(scale: Float) {
        app.routineRepository.createRoutine(first, "Morning", steps.take(1))
        val state = fresh().apply { startRoutine(first) }
        launch(state, scale)
        disk.failSync = true
        compose.runOnIdle { state.done() }
        val hint = "The next time you open the app, you may see this run marked “Paused routine” on Home.\n\n" +
            "If so, you can choose Discard unfinished run on that card and confirm."
        compose.onNodeWithText(hint).assert(announcement).performScrollTo().assertIsDisplayed()
            .assertDiscardGuidance("Discard unfinished run")
        button("Return to routine list").performClick()
        assertEquals(AppScreen.Home, state.screen)
    }

    @Test fun phoneFinishGuidanceLarge() = checkFinishGuidance(2f)
    @Test @Config(qualifiers = "w832dp-h384dp-land-mdpi") fun widePhoneFinishGuidance() = checkFinishGuidance(1f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletFinishGuidance() = checkFinishGuidance(1f)
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun wideTabletFinishGuidanceLarge() = checkFinishGuidance(2f)

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun failureRecoveryAndUnverifiedFinishStayAccessible() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        val state = fresh().apply { startRoutine(first) }
        launch(state, 2f)
        disk.failSync = true
        compose.runOnIdle { state.done() }
        val warning = compose.onNodeWithText("Etenemisen tallennus ei nyt onnistu. Viimeisimmät askelmerkinnät eivät välttämättä säily.")
        warning.assert(announcement).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { state.requestPause() }
        compose.onNodeWithText(app.getString(R.string.pause_save_failed, 1)).performScrollTo().assertIsDisplayed()
        button("Palaa etusivulle").performClick()
        compose.onNodeWithText(app.getString(R.string.home_save_failed)).performScrollTo().assertIsDisplayed()
        button("Jatka askeleesta 2").performClick()
        disk.failSync = false
        compose.runOnIdle { state.done() }
        warning.assertDoesNotExist()
        compose.onNodeWithText("Etenemisen tallennus toimii taas.").assert(announcement)
        compose.runOnIdle { state.done(); state.done(); disk.failSync = true; state.skip() }
        val hint = "Kun avaat sovelluksen uudelleen, tämä suoritus saattaa näkyä etusivulla keskeneräisenä.\n\n" +
            "Jos näin käy, voit valita sen kohdalta Poista keskeneräinen suoritus ja vahvistaa poiston."
        compose.onNodeWithText(hint).assert(announcement).performScrollTo().assertIsDisplayed()
            .assertDiscardGuidance("Poista keskeneräinen suoritus")
        button("Tee tämä rutiini uudelleen")
        button("Palaa etusivulle").performClick()
        assertEquals(AppScreen.Home, state.screen)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun returnIncludesTheSaveWarningBetweenHeadingAndResume() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        app.routineRepository.createRoutine(second, "Ilta", steps)
        val state = fresh().apply {
            openHomeWithPausedSession(first, 1)
            startRoutine(second)
        }
        disk.failSync = true
        launch(state, 2f)
        compose.runOnIdle { state.done(); state.requestPause() }
        button("Palaa etusivulle").performClick()
        compose.waitForIdle()
        val title = "Keskeneräinen suoritus, Ilta. Toinen askel viidestä"
        assertResumeVisible(title, 2)
        val warning = compose.onNodeWithText(app.getString(R.string.home_save_failed))
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithContentDescription(title).getUnclippedBoundsInRoot().bottom <= warning.top)
        assertTrue(warning.bottom <= compose.onNodeWithText("Jatka askeleesta 2").getUnclippedBoundsInRoot().top)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun returningToALongListRevealsTheCorrectCardWithoutChangingOrder() {
        enableTouchExploration()
        repeat(16) {
            app.routineRepository.createRoutine(UUID.randomUUID().toString(), "Rutiini $it", steps)
        }
        val state = fresh()
        val ids = state.homeRoutines.take(16).map { it.id }
        val last = ids.last()
        ids.forEach { state.openHomeWithPausedSession(it, if (it == last) 2 else 1) }
        state.continueRoutine(state.progress.runs.getValue(last))
        launch(state, 2f)
        compose.runOnIdle { state.requestPause() }
        button("Palaa etusivulle").performClick()
        val name = state.routine(last).name
        compose.waitForIdle()
        val title = "Keskeneräinen suoritus, $name. Toinen askel viidestä"
        assertResumeVisible(title, 2)
        val lastHeading = compose.onNodeWithContentDescription(title).fetchSemanticsNode().id
        // Model the window regaining focus after the dialog, even if the list has already scrolled.
        compose.runOnIdle {
            if (!host.hasWindowFocus()) {
                assertNotNull(state.homeReveal)
                assertFalse(hasAccessibilityFocus(lastHeading))
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
        }
        compose.runOnIdle {
            assertTrue(host.hasWindowFocus())
            assertNull(state.homeReveal)
            assertTrue(hasAccessibilityFocus(lastHeading))
        }
        assertEquals(ids, state.unfinishedRuns.map { it.routineId })
    }

    @Test @Config(qualifiers = "fi-w832dp-h320dp-land-mdpi")
    fun oversizedCardStartsAtTheHeadingAndAllowsManualScrollingToResume() {
        val name = "Matka kirjastoon ja takaisin pitkän koulupäivän jälkeen ".repeat(6).trim()
        app.routineRepository.createRoutine(first, "Bussille", steps)
        app.seedLegacyRoutine(second, name, steps)
        val state = fresh().apply {
            openHomeWithPausedSession(first, 1)
            openHomeWithPausedSession(second, 2)
            continueRoutine(progress.runs.getValue(second))
        }
        launch(state, 2f)
        compose.runOnIdle { state.requestPause(); state.confirmPause() }
        compose.waitForIdle()
        val title = compose.onNodeWithContentDescription("Keskeneräinen suoritus, $name. Toinen askel viidestä")
            .assert(heading).assertIsDisplayed().getUnclippedBoundsInRoot()
        val viewport = compose.onNodeWithTag("home-routines").getUnclippedBoundsInRoot()
        assertTrue(title.bottom - title.top > viewport.bottom - viewport.top)
        assertEquals(viewport.top, title.top)
        assertNull(state.homeReveal)
        button("Jatka askeleesta 2").performClick()
        assertEquals(second, state.currentRun?.routineId)
    }

    private fun temporaryUsage(scale: Float, finish: Boolean) {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        fresh().openHomeWithPausedSession(first, 4)
        val saved = requireNotNull(disk.committedBytes())
        val damaged = byteArrayOf(123)
        AtomicDocumentIo(disk).replace(damaged)
        val state = fresh()
        assertFalse(state.canEdit(first))
        state.updateAllowRoutineEditing(false)
        launch(state, scale)
        val warning = app.getString(R.string.progress_unreadable)
        compose.onNodeWithText(warning, substring = true).assert(announcement).performScrollTo().assertIsDisplayed()
        button(app.getString(R.string.retry_read_routines_action)).performClick()
        button(app.getString(R.string.choose_without_saving)).performClick()
        compose.onNodeWithText("Bussille").performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.routine_start_pause_note)).assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.temporary_start_note)).performScrollTo().assertIsDisplayed()
        button(app.getString(R.string.start_without_saving)).performClick()
        compose.onNodeWithText(app.getString(R.string.done_next_action)).performClick()
        compose.runOnIdle { state.requestPause() }
        button(app.getString(R.string.pause_action)).performClick()
        button(app.getString(R.string.resume_from_step, 2))
        assertArrayEquals(damaged, disk.committedBytes())
        AtomicDocumentIo(disk).replace(saved)
        button(app.getString(R.string.retry_read_routines_action)).performClick()
        compose.onNodeWithText(warning, substring = true).assertDoesNotExist()
        button(app.getString(R.string.resume_from_step, 2))
        compose.onNodeWithText(app.getString(R.string.resume_from_step, 4)).assertDoesNotExist()
        if (finish) {
            button(app.getString(R.string.resume_from_step, 2)).performClick()
            compose.runOnIdle { repeat(4) { state.done() } }
            compose.onNodeWithText(app.getString(R.string.repeat_this_routine_action)).assertDoesNotExist()
            button(app.getString(R.string.return_to_routine_list_action)).performClick()
        } else {
            val discard = app.getString(R.string.discard_run_action)
            button(discard).performClick()
            compose.onNodeWithText(app.getString(R.string.discard_unsaved_explanation)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(app.getString(R.string.discard_run_explanation)).assertDoesNotExist()
            compose.onNode(hasText(discard) and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        }
        button(app.getString(R.string.resume_from_step, 4))
        assertArrayEquals(saved, disk.committedBytes())
    }

    @Test fun temporaryPhone() = temporaryUsage(1f, finish = false)
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun temporaryPhoneWide() = temporaryUsage(1f, finish = true)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun temporaryTablet() = temporaryUsage(1f, finish = true)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun temporaryTabletWide() = temporaryUsage(1f, finish = false)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun temporaryPhoneLarge() = temporaryUsage(2f, finish = true)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun temporaryPhoneWideLarge() = temporaryUsage(2f, finish = false)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun temporaryTabletLarge() = temporaryUsage(2f, finish = false)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun temporaryTabletWideLarge() = temporaryUsage(2f, finish = true)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun aSingleUnavailableRunLeavesUnrelatedStartsAvailable() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        app.routineRepository.createRoutine(second, "Ilta", steps)
        fresh().openHomeWithPausedSession(first, 2)
        val original = ProgressJson.decode(requireNotNull(disk.committedBytes()))
        val saved = original.runs.getValue(first)
        val unavailable = saved.copy(session = saved.session.copy(currentStepId = UUID.randomUUID().toString()))
        AtomicDocumentIo(disk).replace(ProgressJson.encode(original.copy(runs = mapOf(first to unavailable))))
        val state = fresh()
        launch(state, 2f)
        compose.onNodeWithText("Kaikkia keskeytyneitä rutiineja ei voitu näyttää.").assert(announcement).assertIsDisplayed()
        compose.onNodeWithText("Tee rutiini ilman tallennusta").assertDoesNotExist()
        compose.onNodeWithText("Bussille").assertDoesNotExist()
        assertFalse(state.canEdit(first))
        assertTrue(state.canEdit(second))
        compose.onNodeWithText("Ilta").performScrollTo().performClick()
        button("Aloita").performClick()
        assertEquals(second, state.currentRun?.routineId)
        assertEquals(unavailable, ProgressJson.decode(requireNotNull(disk.committedBytes())).runs[first])
    }

    @Test fun editorRestorationMustNotBypassARecentlySavedRun() {
        app.routineRepository.createRoutine(first, "Bussille", steps)
        val restoration = StateRestorationTester(compose)
        var state = fresh().apply { openEditRoutine(first) }
        restoration.setContent { VisualRoutinesApp(state) }
        compose.onNodeWithText("Save").assertExists()
        compose.runOnIdle {
            fresh().openHomeWithPausedSession(first, 3)
            state = fresh()
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Save").assertDoesNotExist()
        button("Continue from step 3")
        assertFalse(state.canEdit(first))
    }
}
