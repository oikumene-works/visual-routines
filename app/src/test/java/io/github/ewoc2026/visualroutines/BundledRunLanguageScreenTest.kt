package io.github.ewoc2026.visualroutines

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Local UI evidence with synthetic Finnish content and an English interface. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BundledRunLanguageScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()

    @Test fun pausedNameRunnerAndCompletionKeepTheirLanguageWhileRepeatUsesTheCurrentOne() {
        val source = TestBundledLanguages().apply { selectedLanguage = "fi" }
        val example = source.finnish.first()
        source.freshState(app).apply {
            startRoutine(example.id)
            done()
            skip()
            confirmPause()
        }
        source.selectedLanguage = "en"
        val restored = source.freshState(app)
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent { VisualRoutinesApp(restored) }

        compose.onNodeWithText("Paused routine, ${example.name}. Step 3 of ${example.steps.size}")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("${example.name}. Discard unfinished run").performScrollTo().performClick()
        checkTitle(example.name, "fi")
        compose.onNodeWithText("Keep progress").performScrollTo().performClick()
        compose.onNodeWithText("Continue from step 3").performScrollTo().performClick()
        compose.onNodeWithText(example.steps[2].instruction).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.done_action)).assertIsDisplayed()
        repeat(example.steps.size - 2) {
            compose.onNodeWithText(app.getString(R.string.done_action)).performClick()
        }
        checkTitle(example.name, "fi")
        compose.onNodeWithText("Routine finished").assertIsDisplayed()
        assertNull(restored.activeSession)
        compose.onNodeWithText(app.getString(R.string.repeat_this_routine_action)).performScrollTo().performClick()
        compose.onNodeWithText(source.english.first().steps.first().instruction).assertIsDisplayed()
        checkTitle(source.english.first().name, "en")
        assertEquals("en", restored.activeSession?.bundledContentLanguage)
        assertTrue(requireNotNull(restored.activeSession).statuses.isEmpty())
    }

    private fun checkTitle(name: String, language: String) {
        val node = compose.onNodeWithText(name).assertIsDisplayed()
        val text = node.fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val span = text.spanStyles.single()
        assertEquals(name, text.text.substring(span.start, span.end))
        assertEquals(language, span.item.localeList!![0].toLanguageTag())
    }
}
