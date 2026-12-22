package io.github.ewoc2026.visualroutines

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
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ewoc2026.visualroutines.ui.theme.VisualRoutinesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacyPolicyAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun settingsProvidesPrivacyPolicyAction() {
        val state = accessibilityState(resourceExampleRepository())
        composeTestRule.setContent {
            VisualRoutinesTheme {
                SettingsScreen(state)
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.privacy_policy_title))
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()

        assertEquals(AppScreen.PrivacyPolicy, state.screen)
    }

    @Test
    fun policyContentIsScrollableAndAccessible() {
        val state = accessibilityState(resourceExampleRepository())
        composeTestRule.enableAccessibilityChecks()
        composeTestRule.setContent {
            VisualRoutinesTheme {
                PrivacyPolicyScreen(state)
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.privacy_policy_local_data_heading))
            .performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText(context.getString(R.string.privacy_policy_contact_heading))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }
}
