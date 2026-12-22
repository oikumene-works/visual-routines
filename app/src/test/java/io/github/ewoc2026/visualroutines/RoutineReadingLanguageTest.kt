package io.github.ewoc2026.visualroutines

import android.text.Spanned
import android.text.style.LocaleSpan
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.file.Files
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Compatibility, draft defaults and language annotations without a speech-engine dependency. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoutineReadingLanguageTest {
    private val routineId = "11111111-1111-4111-8111-111111111111"
    private val stepId = "22222222-2222-4222-8222-222222222222"
    private fun storeFile() = Files.createTempDirectory("vr-reading-language").resolve("routines.json").toFile()
    private fun repository(file: java.io.File) = JsonRoutineRepository(JsonRoutineStore(file), PublishedExampleCatalog.all)

    @Test fun savedValuesMatchLanguageTagsAndKeepTheLegacyDefault() {
        for (language in RoutineReadingLanguage.entries) {
            val value = language.languageTag ?: "default"
            assertEquals("\"$value\"", Json.encodeToString(RoutineReadingLanguage.serializer(), language))
        }
    }

    @Test fun everyReadingLanguageResolvesTheRightDescriptionForEachAsset() {
        val app = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
        val resources = app.resources
        val assets = BundledImageLibrary.all
        val interfaces = AppLanguageChoice.entries.mapNotNull { it.tag }
        for (language in RoutineReadingLanguage.entries) {
            val tag = language.languageTag
            if (tag == null || tag in interfaces) {
                assertNull(language.standaloneDescriptions)
                continue
            }
            // Reading-only resources live in values/. A locale directory implies a whole interface.
            val descriptions = requireNotNull(language.standaloneDescriptions) { "Missing descriptions for $tag" }
            assertEquals(assets.map { it.assetId }.toSet(), descriptions.keys)
            for (asset in assets) {
                val name = resources.getResourceEntryName(asset.defaultDescriptionResourceId)
                val translated = descriptions.getValue(asset.assetId)
                assertEquals("${name}_$tag", resources.getResourceEntryName(translated))
                assertTrue(resources.getString(translated).isNotBlank())
            }
            assertNull(app.bundledRoutineContent.inLanguage(tag))
        }
    }

    @Test fun versionThreeKeepsTextOrderNotesAndImagesWithTalkBackDefault() {
        val file = storeFile()
        file.writeText("""{
          "formatVersion":3,"routines":[{"id":"$routineId","title":"Oma ohje",
          "steps":[{"id":"$stepId","instruction":"Ota pyyhe.","note":"Sininen pyyhe.",
          "image":{"source":"imported","assetId":"retained-image","semanticRole":"informative","descriptionOverride":"Pyyhe."}}]}]}
        """.trimIndent())
        val loaded = repository(file).loadCatalog().routines.first()
        assertEquals(RoutineReadingLanguage.TalkBackDefault, loaded.readingLanguage)
        assertEquals("Oma ohje", loaded.name)
        assertEquals(listOf(stepId), loaded.steps.map { it.id })
        assertEquals("Ota pyyhe.", loaded.steps.single().instruction)
        assertEquals("Sininen pyyhe.", loaded.steps.single().supportingInstruction)
        assertEquals(RoutineStepImage(RoutineImageSource.IMPORTED, "retained-image", RoutineImageSemanticRole.INFORMATIVE, "Pyyhe."), loaded.steps.single().image)
        assertTrue(file.readText().contains("\"formatVersion\": 4"))
        val migrated = file.readBytes()
        assertEquals(loaded, repository(file).loadCatalog().routines.first())
        assertArrayEquals(migrated, file.readBytes())
    }

    @Test fun eachChoicePersistsAcrossFreshRepositoryAndExplicitUpdates() {
        val file = storeFile()
        val steps = listOf(RoutineStepContent("Ota pyyhe.", id = stepId))
        repository(file).createRoutine(routineId, "Oma ohje", steps, RoutineReadingLanguage.Finnish)
        for (language in RoutineReadingLanguage.entries) {
            repository(file).updateRoutine(routineId, "Oma ohje", steps, language)
            val stored = repository(file).loadCatalog().routines.first()
            assertEquals(language, stored.readingLanguage)
            assertEquals("Ota pyyhe.", stored.steps.single().instruction)
            assertEquals(stepId, stored.steps.single().id)
        }
    }

    @Test fun unknownLanguageAndLanguageInLegacyFormatArePreservedWithoutRewrite() {
        val file = storeFile()
        repository(file).createRoutine(routineId, "Test", listOf(RoutineStepContent("Test.", id = stepId)), RoutineReadingLanguage.Finnish)
        val valid = file.readText()
        for (invalid in listOf(valid.replace("\"fi\"", "\"future-language\""), valid.replace("\"formatVersion\": 4", "\"formatVersion\": 3"))) {
            file.writeText(invalid)
            assertNotNull(repository(file).loadCatalog().userRoutineLoadError)
            assertEquals(invalid, file.readText())
        }
    }

    @Test fun newDraftUsesTheInterfaceAndCopyUsesTheSourceLanguage() {
        val app = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
        val source = TestBundledLanguages().apply { selectedLanguage = "fi" }
        val state = source.freshState(app)
        state.openCreateRoutine()
        assertEquals(RoutineReadingLanguage.Finnish, (state.screen as AppScreen.CreateRoutine).draft.readingLanguage)
        state.cancelCreateRoutine()
        state.openCreateRoutineFromManage(RoutineReadingLanguage.English)
        assertEquals(RoutineReadingLanguage.English, (state.screen as AppScreen.CreateRoutine).draft.readingLanguage)
        state.cancelCreateRoutine()
        state.openRoutineCopy(source.finnish.first().id)
        val draft = (state.screen as AppScreen.CreateRoutine).draft
        source.selectedLanguage = "en"
        assertEquals(RoutineReadingLanguage.Finnish, draft.readingLanguage)
        assertEquals(source.finnish.first().steps.map { it.instruction }, draft.steps.map { it.instruction })
        assertTrue(state.createRoutine(draft.title, draft.steps))
        val saved = source.freshState(app).routines.first()
        assertEquals(RoutineReadingLanguage.Finnish, saved.readingLanguage)
        val storedSteps = saved.steps
        state.openEditRoutine(saved.id)
        assertEquals(RoutineReadingLanguage.Finnish, (state.screen as AppScreen.EditRoutine).draft.readingLanguage)
        state.updateAllowRoutineEditing(false)
        assertFalse(state.updateRoutine(saved.id, saved.name, draft.steps, RoutineReadingLanguage.English))
        assertEquals(storedSteps, source.freshState(app).routines.first().steps)
        assertEquals(RoutineReadingLanguage.Finnish, source.freshState(app).routines.first().readingLanguage)
    }

    @Test fun savedDraftAndOlderDraftKeepAnExplicitLanguageChoice() {
        val draft = CreateRoutineDraft("Oma ohje", listOf(RoutineStepContent("Ota pyyhe.")), RoutineReadingLanguage.Finnish)
        val screen = RestorableEditorScreen.Create(draft, CreateRoutineReturnDestination.Home, routineId)
        assertEquals(screen, decodeEditorScreen(encodeEditorScreen(screen)))
        val old = encodeEditorScreen(screen).toMutableList().apply { set(0, "editor-screen-v2"); removeAt(5) }
        val restored = decodeEditorScreen(old) as RestorableEditorScreen.Create
        assertEquals(draft.copy(readingLanguage = RoutineReadingLanguage.TalkBackDefault), restored.draft)
        assertEquals(routineId, restored.routineId)
    }

    @Test fun finnishPositionAndMarksStayOutsideTheEnglishSpan() {
        val instruction = "Take the duvet out of the duvet cover."
        for (mark in listOf("Merkitty ohitetuksi", "Merkitty tehdyksi")) {
            val message = readingAnnouncement(
                "Toinen askel yhdeksästä", instruction, RoutineReadingLanguage.English, mark,
            ) as Spanned
            assertEquals("Toinen askel yhdeksästä. $mark. $instruction", message.toString())
            val span = message.getSpans(0, message.length, LocaleSpan::class.java).single()
            assertEquals("en", span.locales[0].language)
            assertEquals(instruction, message.subSequence(message.getSpanStart(span), message.getSpanEnd(span)).toString())
        }
    }

    @Test fun textAndAnnouncementTagOnlyTheAuthoredWords() {
        for (language in RoutineReadingLanguage.entries.filter { it.languageTag != null }) {
            val text = readingText("Ota pyyhe.", language)
            assertEquals("Ota pyyhe.", text.text)
            val span = text.spanStyles.single()
            assertEquals(0, span.start)
            assertEquals(text.length, span.end)
            assertEquals(language.languageTag, span.item.localeList!![0].toLanguageTag())
            val message = readingAnnouncement("Step 1 of 2", text.text, language) as Spanned
            val locale = message.getSpans(0, message.length, LocaleSpan::class.java).single()
            assertEquals(language.languageTag, locale.locales[0].language)
            assertEquals("Ota pyyhe.", message.subSequence(message.getSpanStart(locale), message.getSpanEnd(locale)).toString())
            assertEquals("Step 1 of 2. Ota pyyhe.", message.toString())
        }
        assertTrue(readingText("Ota pyyhe.", RoutineReadingLanguage.TalkBackDefault).spanStyles.isEmpty())
        assertFalse(readingAnnouncement("Step 1 of 2", "Ota pyyhe.", RoutineReadingLanguage.TalkBackDefault) is Spanned)
    }
}
