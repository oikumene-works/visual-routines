package io.github.ewoc2026.visualroutines

import android.annotation.TargetApi
import android.app.UiAutomation
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ewoc2026.visualroutines.ui.theme.VisualRoutinesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks the new management and chooser targets without reading or writing product data. */
@RunWith(AndroidJUnit4::class)
class ExampleCopyAccessibilityTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun exampleChoiceHasNamedReachableActions() {
        val state = accessibilityState(resourceExampleRepository())
        state.openManageRoutines()
        compose.enableAccessibilityChecks()
        compose.setContent {
            VisualRoutinesTheme {
                when (state.screen) {
                    AppScreen.ChooseRoutine -> ChooseRoutineScreen(state)
                    else -> ManageRoutinesScreen(state)
                }
            }
        }
        val fromExample = context.getString(R.string.copy_routine_action)
        compose.onNodeWithText(context.getString(R.string.create_routine_action)).performScrollTo()
            .assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText(fromExample).performScrollTo()
            .assertIsDisplayed().assertHasClickAction()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithText(fromExample).performClick()
        compose.onNodeWithText(context.getString(R.string.copy_chooser_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.copy_chooser_guidance)).performScrollTo()
            .assertIsDisplayed()
        for (example in resourceExamples()) {
            compose.onNodeWithTag("copy-sources").performScrollToKey(example.id)
            compose.onNodeWithText(example.name).performScrollTo()
                .assertIsDisplayed().assertHasClickAction()
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.onAllNodes(
            SemanticsMatcher("has an empty content description") { node ->
                SemanticsProperties.ContentDescription in node.config &&
                    node.config[SemanticsProperties.ContentDescription].any(String::isBlank)
            },
            useUnmergedTree = true,
        ).assertCountEquals(0)
        val salad = context.getString(R.string.example_salad_name)
        compose.onNodeWithText(salad).performScrollTo().performClick()
        assertEquals("$salad (" + context.getString(R.string.routine_copy_label) + ")", (state.screen as AppScreen.CreateRoutine).draft.title)
    }

    /** Run one announced transition at a time; a human report is required for spoken acceptance. */
    @Test
    @TargetApi(Build.VERSION_CODES.N)
    fun pacedHumanListenTransition() {
        val transition = InstrumentationRegistry.getArguments().getString("human_transition")
        assumeTrue("Requires an explicit listening transition", transition in listOf("chooser", "editor"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val services = Settings.Secure.getString(
            instrumentation.targetContext.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        assumeTrue("TalkBack must be enabled", services.contains("talkback", ignoreCase = true))
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val state = accessibilityState(resourceExampleRepository())
        if (transition == "chooser") state.openManageRoutines() else state.openCopyChooser()
        compose.setContent { VisualRoutinesApp(state) }
        val exercise = context.getString(R.string.example_exercise_name)
        val action = if (transition == "chooser") context.getString(R.string.copy_routine_action) else exercise
        if (transition == "editor") compose.onNodeWithTag("copy-sources").performScrollToKey("prepare-for-exercise")
        compose.onNodeWithText(action).performScrollTo().assertIsDisplayed()
        // Let initial window speech settle before deliberately focusing the action.
        Thread.sleep(5_000)
        val node = focus(automation, if (transition == "chooser") context.getString(R.string.copy_routine_accessible)
            else action, clickable = true)
        Thread.sleep(5_000)
        assertTrue("Could not activate $action", node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        val title = if (transition == "chooser") R.string.copy_chooser_title else R.string.create_routine_title
        compose.onNodeWithText(context.getString(title)).assertIsDisplayed()
        Thread.sleep(7_000)
        if (transition == "editor") {
            focus(automation, (state.screen as AppScreen.CreateRoutine).draft.title)
            Thread.sleep(5_000)
            focus(automation, context.getString(R.string.example_exercise_change_clothes))
            Thread.sleep(5_000)
        }
    }

    private fun focus(automation: UiAutomation, label: String, clickable: Boolean = false): AccessibilityNodeInfo {
        var found: AccessibilityNodeInfo? = null
        compose.waitUntil("Accessible node for $label", 5_000) {
            automation.clearCache()
            val labelled = automation.rootInActiveWindow?.descendants()?.firstOrNull {
                it.isVisibleToUser && it.hasLabel(label)
            }
            found = if (clickable) {
                generateSequence(labelled) { it.parent }.take(4).firstOrNull { it.isClickable }
            } else labelled
            found != null
        }
        val node = requireNotNull(found)
        automation.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?.performAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS)
        assertTrue("Could not focus $label", node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS))
        compose.waitUntil("Focus settles on $label", 5_000) {
            automation.clearCache()
            automation.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)?.let {
                it.descendants().any { descendant -> descendant.hasLabel(label) }
            } == true
        }
        return node
    }
}

private fun AccessibilityNodeInfo.hasLabel(label: String): Boolean =
    text?.contains(label) == true || contentDescription?.contains(label) == true

private fun AccessibilityNodeInfo.descendants(): List<AccessibilityNodeInfo> = buildList {
    val pending = ArrayDeque<AccessibilityNodeInfo>()
    pending.add(this@descendants)
    while (pending.isNotEmpty()) {
        val node = pending.removeFirst()
        add(node)
        repeat(node.childCount) { node.getChild(it)?.let(pending::addLast) }
    }
}
