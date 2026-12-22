package io.github.ewoc2026.visualroutines

import android.app.UiAutomation
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ewoc2026.visualroutines.ui.theme.VisualRoutinesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** No external mail app opens. Clipboard checks require an explicit instrumentation argument. */
@RunWith(AndroidJUnit4::class)
class FeedbackAccessibilityTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun feedbackActionsRemainNamedAndReachable() {
        compose.enableAccessibilityChecks()
        val state = accessibilityState(resourceExampleRepository())
        compose.setContent { VisualRoutinesTheme { FeedbackScreen(state) } }
        compose.onNodeWithText(context.getString(R.string.feedback_address, FEEDBACK_EMAIL)).performScrollTo().assertIsDisplayed()
        for (id in listOf(R.string.open_email_action, R.string.copy_email_action)) {
            compose.onNodeWithText(context.getString(id)).performScrollTo().assertIsDisplayed().assertHasClickAction()
            compose.onRoot().tryPerformAccessibilityChecks()
        }
    }

    /** Simulates an unavailable handler on the device without altering installed mail apps. */
    @Test
    @SdkSuppress(minSdkVersion = 28)
    fun unavailableEmailAppStillAllowsCopy() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("feedback_copy") == "true")
        val state = accessibilityState(resourceExampleRepository())
        var draft: Intent? = null
        compose.setContent {
            val activity = LocalContext.current
            val unavailable = remember(activity) {
                object : ContextWrapper(activity) {
                    override fun startActivity(intent: Intent) {
                        draft = intent
                        throw ActivityNotFoundException()
                    }
                }
            }
            CompositionLocalProvider(LocalContext provides unavailable) {
                VisualRoutinesTheme { FeedbackScreen(state) }
            }
        }
        compose.onNodeWithText(context.getString(R.string.open_email_action)).performScrollTo().performClick()
        val error = compose.onNodeWithText(context.getString(R.string.feedback_no_email_app))
        error.assertIsDisplayed()
        compose.runOnIdle {
            val request = requireNotNull(draft)
            assertEquals(Intent.ACTION_SENDTO, request.action)
            assertEquals(FEEDBACK_EMAIL, request.data?.schemeSpecificPart)
            assertEquals(context.getString(R.string.feedback_email_subject), request.getStringExtra(Intent.EXTRA_SUBJECT))
        }
        val copy = compose.onNodeWithText(context.getString(R.string.copy_email_action)).performScrollTo()
        withClipboardRestored { clipboard ->
            copy.performClick()
            compose.onNodeWithText(context.getString(R.string.feedback_address_copied)).assertIsDisplayed()
            error.assertDoesNotExist()
            val clip = requireNotNull(clipboard.primaryClip)
            assertTrue(clip.itemCount == 1 && clip.getItemAt(0).text.toString() == FEEDBACK_EMAIL)
        }
    }

    /** Explicit opt-in listening run; preserves the clipboard without retaining its contents. */
    @Test
    @SdkSuppress(minSdkVersion = 28)
    fun pacedFeedbackListen() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("human_listen") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(Settings.Secure.getString(context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains("talkback", true))
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        compose.setContent { VisualRoutinesTheme { FeedbackScreen(accessibilityState(resourceExampleRepository())) } }
        val open = context.getString(R.string.open_email_action)
        val copy = context.getString(R.string.copy_email_action)
        compose.onNodeWithText(open).performScrollTo()
        Thread.sleep(5_000)
        fun focus(label: String) {
            automation.clearCache()
            fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                node ?: return null
                if (node.text?.toString() == label) return node
                repeat(node.childCount) { find(node.getChild(it))?.let { found -> return found } }
                return null
            }
            val node = requireNotNull(find(automation.rootInActiveWindow))
            val target = generateSequence(node) { it.parent }.take(4).firstOrNull { it.isClickable } ?: node
            automation.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
                ?.performAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS)
            assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS))
        }
        focus(open)
        Thread.sleep(5_000)
        compose.onNodeWithText(copy).performScrollTo()
        focus(copy)
        Thread.sleep(5_000)
        withClipboardRestored {
            compose.onNodeWithText(copy).performClick()
            compose.onNodeWithText(context.getString(R.string.feedback_address_copied)).performScrollTo().assertIsDisplayed()
            Thread.sleep(7_000)
        }
    }

    @RequiresApi(28)
    private fun withClipboardRestored(check: (ClipboardManager) -> Unit) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val previousClip = clipboard.primaryClip
        try {
            check(clipboard)
        } finally {
            if (previousClip == null) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(previousClip)
        }
    }
}
