package io.github.ewoc2026.visualroutines

import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.os.LocaleList
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

/** Separate the app-specific preference from the resources in use and exercise the real Settings rows. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppLanguageTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }
    private val launches = mutableListOf<Intent>()
    private lateinit var host: View
    private var failure: RuntimeException? = null
    private val context by lazy {
        object : ContextWrapper(app) {
            override fun getPackageName() = "example.alternate.installation"
            override fun startActivity(intent: Intent) {
                failure?.let { throw it }
                launches += intent
            }
        }
    }

    private fun launch(scale: Float = 1f): VisualRoutinesState {
        val state = testState(app, app.routineRepository).apply {
            startRoutine("change-bed-linen")
            done()
            confirmPause()
            updateAllowRoutineEditing(false)
            openSettings()
        }
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            host = LocalView.current
            CompositionLocalProvider(
                LocalContext provides context,
                LocalLifecycleOwner provides owner,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) { VisualRoutinesApp(state) }
        }
        return state
    }

    private fun chooseInAndroid(tag: String) {
        compose.runOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
        }
    }

    private fun enableReader() {
        val manager = shadowOf(app.getSystemService(AccessibilityManager::class.java))
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun SemanticsNodeInteraction.checkReaderFocus(expected: Boolean) {
        val id = fetchSemanticsNode().id
        compose.runOnIdle {
            val info = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
            assertEquals("Accessibility focus on node $id", expected, info.isAccessibilityFocused)
        }
    }

    private fun setWindowFocus(focused: Boolean) {
        compose.runOnIdle {
            Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(focused)
        }
        compose.runOnIdle { assertEquals(focused, host.hasWindowFocus()) }
    }

    @Test fun languageReturnFocusesTheUpdatedButtonOnlyOnce() {
        enableReader()
        launch()
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        val row = compose.onNodeWithTag("app-language").performScrollTo()
        row.checkReaderFocus(false)
        row.performClick()
        chooseInAndroid("fi-FI")
        row.assertTextEquals("Sovelluksen kieli", "Valittu erikseen").checkReaderFocus(true)

        val back = compose.onNodeWithContentDescription("Takaisin")
        val backId = back.fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(backId, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        }
        chooseInAndroid("fi-FI")
        back.checkReaderFocus(true)
        row.checkReaderFocus(false)
        // Returning without changing the selection is also a visit.
        row.performClick()
        chooseInAndroid("fi-FI")
        row.checkReaderFocus(true)
    }

    @Test fun languageReturnYieldsToANewerReaderMoveWhileTheWindowResumes() {
        enableReader()
        launch()
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        val row = compose.onNodeWithTag("app-language").performScrollTo().performClick()
        setWindowFocus(false)
        chooseInAndroid("fi-FI")
        row.assertTextEquals("Sovelluksen kieli", "Valittu erikseen").checkReaderFocus(false)
        val back = compose.onNodeWithContentDescription("Takaisin")
        val backId = back.fetchSemanticsNode().id
        compose.mainClock.autoAdvance = false
        try {
            setWindowFocus(true)
            compose.runOnIdle {
                val provider = requireNotNull(host.accessibilityNodeProvider)
                assertTrue(provider.performAction(backId, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            }
            compose.mainClock.advanceTimeBy(600)
            back.checkReaderFocus(true)
            row.checkReaderFocus(false)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        // A later visit still has its own return request.
        row.performClick()
        chooseInAndroid("fi-FI")
        row.checkReaderFocus(true)
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun returningFromAppearanceFocusesItsWholeSettingsRow() {
        enableReader()
        launch(2f)
        val entry = compose.onNodeWithTag("settings-appearance").performScrollTo()
        entry.checkReaderFocus(false)
        entry.performClick()
        setWindowFocus(false)
        compose.onNodeWithContentDescription("Takaisin").performClick()
        entry.assertWholeRowVisible()
        entry.checkReaderFocus(false)
        setWindowFocus(true)
        entry.checkReaderFocus(true)
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun largePhoneReturnShowsTheUpdatedLanguageRow() = checkSystemReturn(2f)

    @Test @Config(qualifiers = "fi-w960dp-h600dp-land-mdpi")
    fun tabletReturnShowsTheUpdatedLanguageRow() = checkSystemReturn(1.3f)

    @Test @Config(qualifiers = "fi-w960dp-h600dp-land-mdpi")
    fun readerFollowsTheLanguageButtonAcrossTwoLocaleChanges() = checkSystemReturn(2f, reader = true)

    private fun checkSystemReturn(scale: Float, reader: Boolean = false) {
        if (reader) enableReader()
        val state = testState(app, app.routineRepository).apply {
            updateAllowRoutineEditing(false)
            openSettings()
            openAppearanceSettings()
        }
        RuntimeEnvironment.setFontScale(scale)
        val restoration = StateRestorationTester(compose)
        val focused = mutableStateOf(true)
        var resources = app.resources
        restoration.setContent {
            host = LocalView.current
            val window = object : WindowInfo by LocalWindowInfo.current {
                override val isWindowFocused get() = focused.value
            }
            CompositionLocalProvider(
                LocalContext provides context,
                LocalResources provides resources,
                LocalLifecycleOwner provides owner,
                LocalWindowInfo provides window,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) {
                // The returning window may initially have more space than the focused one.
                Box(Modifier.padding(bottom = if (focused.value) 30.dp else 0.dp)) {
                    VisualRoutinesApp(state)
                }
            }
        }
        fun returnFromPicker(tag: String) {
            if (reader) setWindowFocus(false)
            compose.runOnIdle {
                owner.lifecycle.currentState = Lifecycle.State.CREATED
                focused.value = false
                val locales = LocaleList.forLanguageTags(tag)
                app.getSystemService(LocaleManager::class.java).applicationLocales = locales
                resources = if (locales.isEmpty) app.resources else {
                    val configuration = Configuration(app.resources.configuration).apply { setLocale(locales[0]) }
                    app.createConfigurationContext(configuration).resources
                }
            }
            restoration.emulateSavedInstanceStateRestore()
            compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            if (reader) {
                compose.onNodeWithTag("app-language").checkReaderFocus(false)
                // The Android host and the simulated Compose window must both regain focus.
                setWindowFocus(true)
            }
            compose.runOnIdle { focused.value = true }
        }

        val row = compose.onNodeWithTag("app-language")
        val theme = compose.onNodeWithTag("appearance-system")
        theme.assertIsDisplayed()
        row.performScrollTo().assertTextEquals("Sovelluksen kieli", "Seuraa laitteen kieltä").performClick()
        assertEquals(1, launches.size)
        returnFromPicker("en-FI")
        row.assertTextEquals("App language", "Set separately")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertWholeRowVisible()
        if (reader) row.checkReaderFocus(true)

        row.performClick()
        assertEquals(2, launches.size)
        returnFromPicker("")
        row.assertTextEquals("Sovelluksen kieli", "Seuraa laitteen kieltä").assertWholeRowVisible()
        if (reader) row.checkReaderFocus(true)

        // A later recreation or ordinary resume must leave the user's new position alone.
        theme.performScrollTo()
        val position = theme.fetchSemanticsNode().boundsInRoot
        restoration.emulateSavedInstanceStateRestore()
        chooseInAndroid("")
        assertEquals(position, theme.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
    }

    @Test fun explicitFinnishAndFollowingFinnishAreDifferentEvenWithNoRecreation() {
        val state = launch()
        val progress = state.activeSession
        val settings = state.homeSettings
        compose.onNodeWithText("Kieli: laitteen mukaan, suomi").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        val row = compose.onNodeWithTag("app-language")
        row.performScrollTo().assertTextEquals("Sovelluksen kieli", "Seuraa laitteen kieltä")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        val intent = launches.single()
        assertEquals(Settings.ACTION_APP_LOCALE_SETTINGS, intent.action)
        assertEquals("package:example.alternate.installation", intent.dataString)
        assertNull(intent.extras)
        assertNull(intent.clipData)
        chooseInAndroid("fi")
        row.assertTextEquals("Sovelluksen kieli", "Valittu erikseen")
        compose.onNodeWithContentDescription("Takaisin").performClick()
        compose.onNodeWithText("Kieli: valittu erikseen, suomi").performScrollTo().assertIsDisplayed()
        // The user can also change the preference outside VR while the main Settings list is open.
        chooseInAndroid("")
        compose.onNodeWithText("Kieli: laitteen mukaan, suomi").performScrollTo().assertIsDisplayed()
        assertEquals(settings, state.homeSettings)
        assertEquals(progress, state.activeSession)
        assertEquals(progress, app.savedRuns().values.single().session)
    }

    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi")
    fun explicitEnglishIsShownOnBothScreensAndCancellingLeavesItSelected() {
        app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("en")
        launch()
        compose.onNodeWithText("Language: set separately, English").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        val row = compose.onNodeWithTag("app-language").performScrollTo()
        row.assertTextEquals("App language", "Set separately").performClick()
        compose.runOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        row.assertTextEquals("App language", "Set separately")
        row.performClick()
        chooseInAndroid("")
        row.assertTextEquals("App language", "Follows device language")
    }

    @Test @Config(qualifiers = "sv-w360dp-h720dp-mdpi")
    fun unsupportedDeviceLanguageShowsTheEnglishFallback() {
        launch()
        compose.onNodeWithText("Language: device default, English").performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi")
    fun unavailableOrRestrictedSettingsRevealAnAccessibleMessageAndAllowRetry() {
        val state = launch(2f)
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        val row = compose.onNodeWithTag("app-language")
        val message = compose.onNodeWithText(
            "Kieliasetuksia ei voitu avata. Kokeile vaihtaa Visual Routinesin kieli laitteen asetuksissa.",
        )
        var previousId: Int? = null
        for (error in listOf(ActivityNotFoundException(), SecurityException())) {
            failure = error
            row.performScrollTo().performClick()
            message.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            assertNotEquals(previousId, message.fetchSemanticsNode().id)
            previousId = message.fetchSemanticsNode().id
            assertEquals(AppScreen.AppearanceSettings, state.screen)
        }
        failure = null
        row.performScrollTo().performClick()
        message.assertDoesNotExist()
        assertEquals(1, launches.size)
    }

    @Test @Config(sdk = [29])
    fun olderAndroidCanSelectAndClearFinnishWithoutChangingTheDisplayedLanguage() {
        val state = launch()
        val progress = state.activeSession
        val settings = state.homeSettings
        val summary = compose.onNodeWithText("Kieli: laitteen mukaan, suomi")
        val row = compose.onNodeWithTag("app-language")
        val appearance = compose.onNodeWithTag("settings-appearance")
        try {
            summary.performScrollTo().assertIsDisplayed()
            appearance.performScrollTo().performClick()
            compose.onNodeWithTag("appearance-system").assertIsSelected()
            row.performScrollTo().performClick()
            compose.onNodeWithText("Laitteen kieli").assertIsSelected()
            compose.onNodeWithText("Takaisin").performScrollTo().performClick()
            compose.onNode(isDialog()).assertDoesNotExist()
            row.assertTextEquals("Sovelluksen kieli", "Seuraa laitteen kieltä").performClick()
            compose.onNodeWithText("Suomi").performScrollTo().performClick()
            compose.onNode(isDialog()).assertDoesNotExist()
            assertEquals("fi", AppCompatDelegate.getApplicationLocales().toLanguageTags())
            row.assertTextEquals("Sovelluksen kieli", "Valittu erikseen")
            compose.onNodeWithContentDescription("Takaisin").performClick()
            compose.onNodeWithText("Kieli: valittu erikseen, suomi").performScrollTo().assertIsDisplayed()
            appearance.performClick()
            row.performScrollTo().performClick()
            compose.onNodeWithText("Suomi").assertIsSelected()
            compose.onNodeWithText("Laitteen kieli").performScrollTo().performClick()
            assertTrue(AppCompatDelegate.getApplicationLocales().isEmpty)
            row.assertTextEquals("Sovelluksen kieli", "Seuraa laitteen kieltä")
            compose.onNodeWithContentDescription("Takaisin").performClick()
            summary.performScrollTo().assertIsDisplayed()
            assertFalse(openAppLanguageSettings(context))
            assertTrue(launches.isEmpty())
            assertEquals(progress, state.activeSession)
            assertEquals(settings, state.homeSettings)
        } finally {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        }
    }

    private fun checkPicker(scale: Float) {
        val state = launch(scale)
        compose.onNodeWithTag("settings-appearance").performScrollTo().performClick()
        compose.onNodeWithTag("app-language").performScrollTo().performClick()
        val inDialog = hasAnyAncestor(isDialog())
        compose.onNode(inDialog and hasText(app.getString(R.string.app_language_title)))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onAllNodes(inDialog and radio).assertCountEquals(3)
        val labels = listOf(app.getString(R.string.app_language_follow_device) to null,
            "Suomi" to "fi", "English" to "en")
        for ((label, tag) in labels) {
            val option = compose.onNode(inDialog and hasText(label))
                .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                .assert(radio).assertHasClickAction()
            if (tag == null) option.assertIsSelected() else option.assertIsNotSelected()
            val text = option.fetchSemanticsNode().config[SemanticsProperties.Text].single()
            assertEquals(tag, text.spanStyles.singleOrNull()?.item?.localeList?.get(0)?.toLanguageTag())
        }
        val layouts = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        val texts = compose.onAllNodes(inDialog and layouts, useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(5, texts.size)
        for (node in texts) {
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val result = results.single()
            // The paragraph can be wider than a short label. Measure the rendered lines.
            val label = result.layoutInput.text.text
            assertTrue(label, result.multiParagraph.height <= result.size.height + 1f)
            repeat(result.lineCount) { line ->
                assertFalse(label, result.isLineEllipsized(line))
                assertTrue(label, result.getLineLeft(line) >= -1f)
                assertTrue(label, result.getLineRight(line) <= result.size.width + 1f)
            }
        }
        compose.onNode(inDialog and hasText(app.getString(R.string.back_action)))
            .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.AppearanceSettings, state.screen)
        assertTrue(AppCompatDelegate.getApplicationLocales().isEmpty)
    }

    @Test @Config(sdk = [29], qualifiers = "en-w320dp-h640dp-mdpi")
    fun phone() = checkPicker(1f)
    @Test @Config(sdk = [29], qualifiers = "fi-w832dp-h320dp-land-mdpi")
    fun widePhone() = checkPicker(1f)
    @Test @Config(sdk = [29], qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun tablet() = checkPicker(1f)
    @Test @Config(sdk = [29], qualifiers = "en-w1280dp-h800dp-land-mdpi")
    fun wideTablet() = checkPicker(1f)
    @Test @Config(sdk = [29], qualifiers = "fi-w320dp-h640dp-mdpi")
    fun largePhone() = checkPicker(2f)
    @Test @Config(sdk = [29], qualifiers = "fi-w832dp-h320dp-land-mdpi")
    fun largeWidePhone() = checkPicker(2f)
    @Test @Config(sdk = [29], qualifiers = "en-w800dp-h1280dp-mdpi")
    fun largeTablet() = checkPicker(2f)
    @Test @Config(sdk = [29], qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun largeWideTablet() = checkPicker(2f)
}
