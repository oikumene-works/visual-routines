package io.github.ewoc2026.visualroutines

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageEditorStateTest {
    @Test
    fun saverRoundTripPreservesEveryEditorImageField() {
        val steps = listOf(
            EditorStep(
                id = "first-step",
                instruction = "Take the sheet off the mattress.",
                note = "Put it with the laundry.",
                image = EditorStepImage(
                    source = RoutineImageSource.BUNDLED,
                    assetId = "bed-linen-remove-sheet",
                    semanticRole = RoutineImageSemanticRole.INFORMATIVE,
                    descriptionOverride = "The old fitted sheet being pulled from the mattress.",
                ),
            ),
            EditorStep(
                id = "second-step",
                instruction = "Finish the bed with the bedspread.",
                image = EditorStepImage(
                    source = RoutineImageSource.BUNDLED,
                    assetId = "missing-bundled-image",
                    semanticRole = RoutineImageSemanticRole.REDUNDANT,
                    descriptionOverride = "Retained in case the role changes back.",
                ),
            ),
            EditorStep(
                id = "third-step",
                instruction = "Choose the image role.",
                note = "",
                image = EditorStepImage(
                    source = RoutineImageSource.BUNDLED,
                    assetId = "bed-linen-insert-duvet-cover",
                ),
            ),
            EditorStep(
                id = "fourth-step",
                instruction = "Keep this step text-only.",
            ),
        )

        assertEquals(steps, decodeEditorSteps(encodeEditorSteps(steps)))
    }

    @Test
    fun removedImagesFollowTheirStepsButOnlyVisibleContentAffectsSavingAndExit() {
        val draft = CreateRoutineDraft(steps = listOf(RoutineStepContent("Start."), RoutineStepContent("End.")))
        val removed = listOf(
            EditorStepImage(RoutineImageSource.IMPORTED, "unfinished"),
            EditorStepImage(RoutineImageSource.BUNDLED, "bed-linen-remove-sheet", RoutineImageSemanticRole.INFORMATIVE, ""),
        )
        val steps = draft.steps.mapIndexed { i, step -> step.toEditorStep().copy(removedImage = removed[i]) }
        val restored = requireNotNull(decodeEditorSteps(encodeEditorSteps(steps.moved(0, 1))))
        assertEquals(removed.reversed(), restored.map { it.removedImage })
        assertTrue(restored.all { it.canSave() && it.toRoutineStepContent().image == null })
        assertNull(draft.exitRisk(false, draft.title, draft.readingLanguage, steps, false))
        assertEquals(EditorExitRisk.Changes, draft.exitRisk(true, draft.title, draft.readingLanguage, restored, false))
    }

    @Test
    fun saverRestoresLegacyTextOnlyEditorState() {
        val restored = decodeEditorSteps(
            listOf(
                "first-step",
                "Take the sheet off the mattress.",
                "1",
                "Put it with the laundry.",
                "second-step",
                "Put on a clean sheet.",
                "0",
                "",
            ),
        )

        assertEquals(
            listOf(
                EditorStep(
                    id = "first-step",
                    instruction = "Take the sheet off the mattress.",
                    note = "Put it with the laundry.",
                ),
                EditorStep(
                    id = "second-step",
                    instruction = "Put on a clean sheet.",
                ),
            ),
            restored,
        )
        assertNull(decodeEditorSteps(listOf("incomplete")))
    }

    @Test
    fun editorScreenSaverPreservesCreateAndEditRoutesWithInitialImages() {
        val create = RestorableEditorScreen.Create(
            draft = prefilledCreateRoutineDraft,
            returnDestination = CreateRoutineReturnDestination.ManageRoutines,
            routineId = "33333333-3333-4333-8333-333333333333",
        )
        val edit = RestorableEditorScreen.Edit(
            routineId = "11111111-1111-4111-8111-111111111111",
            draft = CreateRoutineDraft(
                title = "Change bed linen",
                steps = listOf(
                    RoutineStepContent(
                        id = "22222222-2222-4222-8222-222222222222",
                        instruction = "Finish the bed with the bedspread.",
                        image = RoutineStepImage(
                            source = RoutineImageSource.BUNDLED,
                            assetId = "bed-linen-finish-with-bedspread",
                            semanticRole = RoutineImageSemanticRole.REDUNDANT,
                        ),
                    ),
                ),
            ),
        )

        assertEquals(create, decodeEditorScreen(encodeEditorScreen(create)))
        assertEquals(edit, decodeEditorScreen(encodeEditorScreen(edit)))
        assertNull(decodeEditorScreen(listOf("editor-screen-v1", "create")))
    }

    @Test
    fun legacyEditorRouteKeepsItsDraftAndGainsAStableCreateIdentity() {
        val legacy = listOf(
            "editor-screen-v1", "create", "", "ManageRoutines", "My draft",
            "0", "", "Take the cloth.", "0", "", "0", "", "", "", "0", "",
        )
        val restored = decodeEditorScreen(legacy) as RestorableEditorScreen.Create

        assertEquals(CreateRoutineDraft("My draft", listOf(RoutineStepContent("Take the cloth.")), RoutineReadingLanguage.TalkBackDefault), restored.draft)
        assertEquals(CreateRoutineReturnDestination.ManageRoutines, restored.returnDestination)
        assertEquals(restored.routineId, java.util.UUID.fromString(restored.routineId).toString())
        assertEquals(restored, decodeEditorScreen(encodeEditorScreen(restored)))
        assertNull(decodeEditorScreen(legacy.toMutableList().apply { set(0, "editor-screen-v2") }))
    }

    @Test
    fun draftMappingAndReorderingKeepImageAttachedToStableStep() {
        val storedImage = RoutineStepImage(
            source = RoutineImageSource.BUNDLED,
            assetId = "bed-linen-remove-duvet-cover",
            semanticRole = RoutineImageSemanticRole.INFORMATIVE,
            descriptionOverride = "A duvet being removed from its old cover.",
        )
        val first = RoutineStepContent(
            id = "first-step",
            instruction = "Take the duvet out of the duvet cover.",
            image = storedImage,
        ).toEditorStep()
        val second = RoutineStepContent(
            id = "second-step",
            instruction = "Put the old cover with the laundry.",
        ).toEditorStep()

        val moved = listOf(first, second).moved(0, 1)

        assertEquals("first-step", moved.last().id)
        assertEquals("bed-linen-remove-duvet-cover", moved.last().image?.assetId)
        assertEquals(
            RoutineStepContent(
                id = "first-step",
                instruction = "Take the duvet out of the duvet cover.",
                image = storedImage,
            ),
            moved.last().toRoutineStepContent(),
        )
    }

    @Test
    fun imageRequiresExplicitRoleAndNonBlankOverrideBeforeSave() {
        val unclassified = EditorStep(
            instruction = "Put the duvet in a clean duvet cover.",
            image = EditorStepImage(
                source = RoutineImageSource.BUNDLED,
                assetId = "bed-linen-insert-duvet-cover",
            ),
        )
        val blankOverride = unclassified.copy(
            image = requireNotNull(unclassified.image).copy(
                semanticRole = RoutineImageSemanticRole.INFORMATIVE,
                descriptionOverride = " ",
            ),
        )
        val ready = blankOverride.copy(
            image = requireNotNull(blankOverride.image).copy(
                descriptionOverride = "A duvet being guided into a clean cover.",
            ),
        )
        val unavailableButStructurallyValid = EditorStep(
            instruction = "Keep this complete text instruction.",
            image = EditorStepImage(
                source = RoutineImageSource.BUNDLED,
                assetId = "missing-bundled-image",
                semanticRole = RoutineImageSemanticRole.INFORMATIVE,
            ),
        )

        assertFalse(unclassified.canSave())
        assertFalse(blankOverride.canSave())
        assertTrue(ready.canSave())
        assertTrue(unavailableButStructurallyValid.canSave())
        assertThrows(IllegalArgumentException::class.java) {
            unclassified.toRoutineStepContent()
        }
    }

    @Test
    fun prefilledDraftStaysNonPersistedUntilSaveThenRestoresAllFourImages() {
        val file = Files.createTempDirectory("vr-image-editor").resolve("routines.json").toFile()
        val repository = JsonRoutineRepository(JsonRoutineStore(file), PublishedExampleCatalog.all)
        val state = testState(FakeSessionStore(), repository)

        state.openCreateRoutine(prefilledCreateRoutineDraft)

        assertFalse(file.exists())
        assertEquals(4, prefilledCreateRoutineDraft.steps.count { it.image != null })
        assertTrue(prefilledCreateRoutineDraft.steps.any { it.image == null })
        assertNull(prefilledCreateRoutineDraft.steps[1].note)
        assertEquals(
            "Put the old bed linen in the laundry basket.",
            prefilledCreateRoutineDraft.steps[4].instruction,
        )
        assertEquals(
            BundledImageLibrary.all.map { it.assetId }.filter { it.startsWith("bed-linen-") }.toSet(),
            prefilledCreateRoutineDraft.steps.mapNotNull { it.image?.assetId }.toSet(),
        )
        assertTrue(
            prefilledCreateRoutineDraft.steps
                .mapNotNull(RoutineStepContent::image)
                .any { it.semanticRole == RoutineImageSemanticRole.REDUNDANT },
        )

        assertTrue(
            state.createRoutine(
                prefilledCreateRoutineDraft.title,
                prefilledCreateRoutineDraft.steps,
            ),
        )

        assertTrue(file.readText().contains("\"formatVersion\": 4"))
        val restoredRoutine = JsonRoutineRepository(JsonRoutineStore(file), PublishedExampleCatalog.all)
            .loadCatalog()
            .routines
            .first { it.id in state.userRoutineIds }
        assertEquals(
            prefilledCreateRoutineDraft.steps.map { it.image },
            restoredRoutine.steps.map { it.image },
        )
    }
}
