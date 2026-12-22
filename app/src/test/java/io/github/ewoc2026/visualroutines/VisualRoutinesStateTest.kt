package io.github.ewoc2026.visualroutines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualRoutinesStateTest {
    private fun newState(
        sessionStore: RunStorage,
        routineRepository: RoutineRepository = BundledRoutineRepository(PublishedExampleCatalog.all),
        settingsStore: SettingsStore = InMemorySettingsStore(),
    ) = testState(sessionStore, routineRepository, settingsStore)

    private val firstRoutine = PublishedExampleCatalog.all.first()
    private val secondRoutine = PublishedExampleCatalog.all.last()

    @Test
    fun pauseAndContinueReturnToTheSameStep() {
        val store = FakeSessionStore()
        val state = newState(store)
        state.startRoutine(firstRoutine.id)
        state.done()

        state.requestPause()
        state.confirmPause()
        state.continueRoutine()

        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(firstRoutine.steps[1].id, state.activeSession?.currentStepId)
        assertEquals(firstRoutine.steps[1].id, store.saved?.currentStepId)
    }

    @Test
    fun startingAnotherRoutineKeepsBothCursors() {
        val state = newState(FakeSessionStore())
        state.startRoutine(firstRoutine.id)
        state.done()
        val first = state.currentRun
        state.confirmPause()
        state.startRoutine(secondRoutine.id)
        assertNull(state.dialog)
        assertEquals(first, state.progress.runs[firstRoutine.id])
        assertEquals(secondRoutine.id, state.currentRun?.routineId)
        assertEquals(2, state.unfinishedRuns.size)
    }

    @Test
    fun aStaleStartRequestRevealsTheSavedRunWithoutRepeatingPauseFocus() {
        val state = newState(FakeSessionStore())
        state.startRoutine(firstRoutine.id)
        state.done()
        val run = state.currentRun
        state.confirmPause()
        val pause = requireNotNull(state.homeReveal)
        assertEquals(firstRoutine.id, pause.routineId)
        assertEquals(requireNotNull(run).id, pause.pausedRunId)
        state.startRoutine(firstRoutine.id)
        state.revealed(pause)
        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.dialog)
        assertEquals(run, state.unfinishedRuns.single())
        assertEquals(firstRoutine.id, state.homeReveal?.routineId)
        assertNull(state.homeReveal?.pausedRunId)
    }

    @Test
    fun duplicateStartWhileRunningDoesNotResetProgress() {
        val state = newState(FakeSessionStore())
        state.startRoutine(firstRoutine.id)
        state.skip()
        val run = state.currentRun
        state.startRoutine(firstRoutine.id)
        assertNull(state.dialog)
        assertEquals(run, state.currentRun)
    }

    @Test
    fun requestingResetShowsResetConfirmation() {
        val state = newState(FakeSessionStore())
        state.openHomeWithPausedSession(firstRoutine.id, stepNumber = 3)

        state.requestReset(state.unfinishedRuns.single())

        assertEquals(AppDialog.Reset(state.unfinishedRuns.single()), state.dialog)
        assertEquals(firstRoutine.id, state.activeSession?.routineId)
        assertEquals(firstRoutine.steps[2].id, state.activeSession?.currentStepId)
    }

    @Test
    fun confirmingResetClearsPersistedSessionAndReturnsHome() {
        val store = FakeSessionStore()
        val state = newState(store)
        state.openHomeWithPausedSession(firstRoutine.id, stepNumber = 3)
        state.requestReset(state.unfinishedRuns.single())

        state.confirmReset(state.dialog as AppDialog.Reset)

        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.dialog)
        assertNull(state.activeSession)
        assertNull(store.saved)
        assertTrue(store.wasCleared)
    }

    @Test
    fun dismissingResetKeepsProgressOnHome() {
        val store = FakeSessionStore()
        val state = newState(store)
        state.openHomeWithPausedSession(firstRoutine.id, stepNumber = 3)
        state.requestReset(state.unfinishedRuns.single())

        state.dismissDialog()

        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.dialog)
        assertEquals(firstRoutine.id, state.activeSession?.routineId)
        assertEquals(firstRoutine.steps[2].id, state.activeSession?.currentStepId)
        assertEquals(state.activeSession, store.saved)
    }

    @Test
    fun completingFinalStepClearsPersistedSession() {
        val store = FakeSessionStore(
            saved = ActiveSession(
                routineId = secondRoutine.id,
                currentStepId = secondRoutine.steps.last().id,
            ),
        )
        val state = newState(store)

        state.continueRoutine()
        state.skip()

        assertNull(state.activeSession)
        assertNull(store.saved)
        assertEquals(AppScreen.Complete(secondRoutine.id), state.screen)
        assertTrue(store.wasCleared)
    }

    @Test
    fun validationRunnerTargetStoresPlausiblePriorProgress() {
        val store = FakeSessionStore()
        val state = newState(store)

        val opened = state.openRunnerAt(firstRoutine.id, stepNumber = 3)

        assertTrue(opened)
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(firstRoutine.steps[2].id, state.activeSession?.currentStepId)
        assertEquals(
            mapOf(
                firstRoutine.steps[0].id to StepStatus.DONE,
                firstRoutine.steps[1].id to StepStatus.DONE,
            ),
            state.activeSession?.statuses,
        )
        assertEquals(state.activeSession, store.saved)
    }

    @Test
    fun validationRunnerResumeOpensThePersistedCursorWithoutRewritingIt() {
        val persistedSession = ActiveSession(
            routineId = firstRoutine.id,
            currentStepId = firstRoutine.steps[2].id,
            statuses = mapOf(firstRoutine.steps[0].id to StepStatus.DONE),
        )
        val store = FakeSessionStore(saved = persistedSession)
        val state = newState(store)

        val resumed = state.resumeValidationRunner()

        assertTrue(resumed)
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(persistedSession, state.activeSession)
        assertEquals(persistedSession, store.saved)
    }

    @Test
    fun validationPausedHomeTargetShowsActiveSessionOnHome() {
        val state = newState(FakeSessionStore())

        val opened = state.openHomeWithPausedSession(secondRoutine.id, stepNumber = 2)

        assertTrue(opened)
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(secondRoutine.id, state.activeSession?.routineId)
        assertEquals(secondRoutine.steps[1].id, state.activeSession?.currentStepId)
    }

    @Test
    fun validationStartPreservesAnotherRun() {
        val state = newState(FakeSessionStore())
        assertTrue(state.openHomeWithPausedSession(firstRoutine.id, 3))
        val earlier = state.unfinishedRuns.single()
        assertTrue(state.openRoutineStart(secondRoutine.id))
        assertEquals(AppScreen.RoutineStart(secondRoutine.id), state.screen)
        assertNull(state.dialog)
        assertEquals(earlier, state.unfinishedRuns.single())
    }

    @Test
    fun validationCompleteTargetClearsPersistedSession() {
        val store = FakeSessionStore(saved = ActiveSession(firstRoutine.id, firstRoutine.steps[1].id))
        val state = newState(store)

        val opened = state.openComplete(firstRoutine.id)

        assertTrue(opened)
        assertNull(state.activeSession)
        assertNull(store.saved)
        assertEquals(AppScreen.Complete(firstRoutine.id), state.screen)
    }

    @Test
    fun stateUsesRepositoryRoutineOrder() {
        val userRoutine = Routine(
            id = "11111111-1111-4111-8111-111111111111",
            name = "Change bed linen",
            steps = listOf(
                RoutineStep(
                    id = "11111111-1111-4111-8111-111111111112",
                    instruction = "Take the old sheet off the mattress.",
                ),
            ),
        )
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = FakeRoutineRepository(RoutineCatalog(listOf(userRoutine) + PublishedExampleCatalog.all)),
        )

        assertEquals(userRoutine.id, state.routines.first().id)
        assertEquals("prepare-for-exercise", state.routines[1].id)
    }

    @Test
    fun openingManageRoutinesShowsManageScreen() {
        val state = newState(FakeSessionStore())

        state.openManageRoutines()

        assertEquals(AppScreen.ManageRoutines, state.screen)
    }

    @Test
    fun privacyPolicyReturnsToSettings() {
        val state = newState(FakeSessionStore())

        state.openSettings()
        state.openPrivacyPolicy()

        assertEquals(AppScreen.PrivacyPolicy, state.screen)

        state.backToSettings()

        assertEquals(AppScreen.Settings, state.screen)
    }

    @Test
    fun publicSettingsPagesRemainAvailableWithEditingOnOrOffAndPreserveSettingsAndProgress() {
        for (editing in listOf(true, false)) for ((openPage, expectedScreen) in listOf(
            VisualRoutinesState::openEditingSettings to AppScreen.EditingSettings,
            VisualRoutinesState::openAppearanceSettings to AppScreen.AppearanceSettings,
            VisualRoutinesState::openUserGuide to AppScreen.UserGuide,
            VisualRoutinesState::openPrivacyPolicy to AppScreen.PrivacyPolicy,
            VisualRoutinesState::openErrorLogSettings to AppScreen.ErrorLogSettings,
            VisualRoutinesState::openFeedback to AppScreen.Feedback,
        )) {
            val state = newState(FakeSessionStore())
            state.updateAllowRoutineEditing(editing)
            state.openHomeWithPausedSession("prepare-for-exercise", 2)
            val settings = state.homeSettings
            val progress = state.activeSession
            val routines = state.routines
            state.openSettings()
            openPage(state)
            assertEquals(expectedScreen, state.screen)
            state.backToSettings()
            assertEquals(AppScreen.Settings, state.screen)
            assertEquals(settings, state.homeSettings)
            assertEquals(progress, state.activeSession)
            assertEquals(routines, state.routines)
        }
    }

    @Test
    fun loggingSetterRequiresEditingAndPermissionChangesRetainTheSavedChoice() {
        for (enabled in listOf(false, true)) {
            var saved = HomeSettings(allowRoutineEditing = false, technicalErrorLoggingEnabled = enabled)
            var writes = 0
            val store = object : SettingsStore {
                override fun load() = saved
                override fun save(settings: HomeSettings) { saved = settings; writes++ }
            }
            val state = newState(FakeSessionStore(), settingsStore = store)
            state.openErrorLogSettings()
            state.updateTechnicalErrorLogging(!enabled)
            assertEquals(0, writes)
            assertEquals(enabled, state.homeSettings.technicalErrorLoggingEnabled)
            state.updateAllowRoutineEditing(true)
            assertEquals(enabled, saved.technicalErrorLoggingEnabled)
            state.updateTechnicalErrorLogging(!enabled)
            assertEquals(!enabled, saved.technicalErrorLoggingEnabled)
            state.updateAllowRoutineEditing(false)
            val before = writes
            state.updateTechnicalErrorLogging(enabled)
            assertEquals(before, writes)
            assertEquals(!enabled, saved.technicalErrorLoggingEnabled)
            assertEquals(AppScreen.ErrorLogSettings, state.screen)
        }
    }

    @Test
    fun homeSettingsPersistAndHideBundledRoutinesWithoutHidingUserRoutines() {
        val userRoutine = testUserRoutine()
        val settingsStore = InMemorySettingsStore()
        val repository = FakeRoutineRepository(
            RoutineCatalog(
                routines = listOf(userRoutine) + PublishedExampleCatalog.all,
                userRoutineIds = setOf(userRoutine.id),
            ),
        )
        val state = newState(FakeSessionStore(), repository, settingsStore)

        state.openSettings()
        state.updateShowExampleRoutines(false)
        state.updateAllowRoutineEditing(false)

        assertEquals(AppScreen.Settings, state.screen)
        assertEquals(listOf(userRoutine), state.homeRoutines)
        assertEquals(
            HomeSettings(showExampleRoutines = false, allowRoutineEditing = false),
            settingsStore.load(),
        )

        val restoredState = newState(FakeSessionStore(), repository, settingsStore)

        assertEquals(state.homeSettings, restoredState.homeSettings)
        assertEquals(listOf(userRoutine), restoredState.homeRoutines)
    }

    @Test
    fun homeVisibilityEntryAndUpdatesAreBlockedWithoutEditingPermission() {
        for (show in listOf(false, true)) {
            val saved = HomeSettings(showExampleRoutines = show, allowRoutineEditing = false)
            var writes = 0
            val store = object : SettingsStore {
                override fun load() = saved
                override fun save(settings: HomeSettings) { writes++ }
            }
            val state = newState(FakeSessionStore(), settingsStore = store)
            state.openHomeWithPausedSession(firstRoutine.id, 1)
            val progress = state.activeSession
            state.openSettings()
            state.openHomeSettings()
            state.updateShowExampleRoutines(!show)

            assertEquals(AppScreen.Settings, state.screen)
            assertEquals(saved, state.homeSettings)
            assertEquals(0, writes)
            assertEquals(progress, state.activeSession)
            assertEquals(if (show) PublishedExampleCatalog.all else emptyList<Routine>(), state.homeRoutines)
        }
    }

    @Test
    fun revokingEditingOnHomeSettingsReturnsToSettingsWithoutChangingVisibility() {
        val store = InMemorySettingsStore()
        val state = newState(FakeSessionStore(), settingsStore = store)
        state.openSettings()
        state.openHomeSettings()
        assertEquals(AppScreen.HomeSettings, state.screen)
        state.updateShowExampleRoutines(false)
        state.updateAllowRoutineEditing(false)
        assertEquals(AppScreen.Settings, state.screen)
        state.updateShowExampleRoutines(true)
        assertEquals(HomeSettings(false, false), store.load())
        state.updateAllowRoutineEditing(true)
        state.openHomeSettings()
        state.updateShowExampleRoutines(true)
        state.backToSettings()
        assertEquals(HomeSettings(), store.load())
        assertEquals(AppScreen.Settings, state.screen)
    }

    @Test
    fun disabledRoutineEditingBlocksManagementActions() {
        val userRoutine = testUserRoutine()
        val repository = FakeRoutineRepository(
            RoutineCatalog(
                routines = listOf(userRoutine) + PublishedExampleCatalog.all,
                userRoutineIds = setOf(userRoutine.id),
            ),
        )
        val state = newState(FakeSessionStore(), repository)

        state.updateAllowRoutineEditing(false)
        state.openManageRoutines()
        state.openCreateRoutine()
        state.openEditRoutine(userRoutine.id)
        state.requestDeleteRoutine(userRoutine.id)
        state.moveUserRoutine(userRoutine.id, offset = 1)
        val created = state.createRoutine("A routine", listOf(RoutineStepContent("A step")))

        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.dialog)
        assertEquals(false, created)
        assertNull(repository.createdTitle)
        assertNull(repository.updatedRoutineId)
        assertNull(repository.deletedRoutineId)
    }

    @Test
    fun cancellingCreateRoutineFromManageReturnsToManage() {
        val state = newState(FakeSessionStore())
        state.openManageRoutines()
        state.openCreateRoutineFromManage(RoutineReadingLanguage.English)

        state.cancelCreateRoutine()

        assertEquals(AppScreen.ManageRoutines, state.screen)
    }

    @Test
    fun creatingRoutineUpdatesCatalogAndReturnsHome() {
        val repository = FakeRoutineRepository(RoutineCatalog(PublishedExampleCatalog.all))
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = repository,
        )
        state.openCreateRoutine()

        val created = state.createRoutine(
            title = "  Change bed linen  ",
            steps = listOf(
                RoutineStepContent(
                    instruction = "  Take the old sheet off the mattress.  ",
                    note = "  Put it in the laundry basket.  ",
                ),
                RoutineStepContent("Put a clean sheet on the mattress."),
            ),
        )

        assertTrue(created)
        assertEquals(AppScreen.Home, state.screen)
        assertEquals("Change bed linen", state.routines.first().name)
        assertEquals("Take the old sheet off the mattress.", state.routines.first().steps.first().instruction)
        assertEquals("Put it in the laundry basket.", state.routines.first().steps.first().supportingInstruction)
        assertTrue(repository.createdRoutineIds.single().isUuidLikeForTest())
        assertEquals("Change bed linen", repository.createdTitle)
        assertEquals(
            listOf(
                RoutineStepContent(
                    instruction = "Take the old sheet off the mattress.",
                    note = "Put it in the laundry basket.",
                ),
                RoutineStepContent("Put a clean sheet on the mattress."),
            ),
            repository.createdSteps,
        )
    }

    @Test
    fun creatingRoutineReusesStableIdAfterReportedFailure() {
        val repository = FakeRoutineRepository(RoutineCatalog(PublishedExampleCatalog.all)).apply {
            createFailuresRemaining = 1
        }
        val state = newState(FakeSessionStore(), repository)
        state.openCreateRoutine()
        val steps = listOf(RoutineStepContent("Take the old sheet off the mattress."))

        assertFalse(state.createRoutine("Change bed linen", steps))
        assertTrue(state.createRoutine("Change bed linen", steps))

        assertEquals(2, repository.createdRoutineIds.size)
        assertEquals(repository.createdRoutineIds.first(), repository.createdRoutineIds.last())
        assertEquals(repository.createdRoutineIds.singleDistinct(), state.routines.first().id)
    }

    @Test
    fun aNewEditorDoesNotReuseTheIdentityOfACancelledOrSavedDraft() {
        val repository = FakeRoutineRepository(RoutineCatalog(PublishedExampleCatalog.all)).apply {
            createFailuresRemaining = 1
        }
        val state = newState(FakeSessionStore(), repository)
        val steps = listOf(RoutineStepContent("Take the cloth."))
        state.openCreateRoutine()
        assertFalse(state.createRoutine("Cancelled draft", steps))
        state.cancelCreateRoutine()

        state.openCreateRoutine()
        assertTrue(state.createRoutine("First saved routine", steps))
        state.openCreateRoutine()
        assertTrue(state.createRoutine("Second saved routine", steps))

        assertEquals(3, repository.createdRoutineIds.toSet().size)
    }

    @Test
    fun openingCreateRoutineCanCarryPrefilledDraft() {
        val state = newState(FakeSessionStore())
        val draft = CreateRoutineDraft(
            title = "Change bed linen",
            steps = listOf(
                RoutineStepContent("Take the old sheet off the mattress."),
                RoutineStepContent("Put a clean sheet on the mattress."),
            ),
        )

        state.openCreateRoutine(draft)

        val screen = state.screen as AppScreen.CreateRoutine
        assertEquals(draft, screen.draft)
        assertEquals(CreateRoutineReturnDestination.Home, screen.returnDestination)
        assertTrue(screen.routineId.isUuidLikeForTest())
    }

    @Test
    fun creatingRoutineRejectsBlankFields() {
        val repository = FakeRoutineRepository(RoutineCatalog(PublishedExampleCatalog.all))
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = repository,
        )
        state.openCreateRoutine()
        val editor = state.screen

        val created = state.createRoutine(
            "Change bed linen",
            listOf(
                RoutineStepContent("Take the old sheet off."),
                RoutineStepContent(" "),
            ),
        )

        assertEquals(false, created)
        assertEquals(editor, state.screen)
        assertNull(repository.createdTitle)
    }

    @Test
    fun creatingRoutineRejectsBlankNote() {
        val repository = FakeRoutineRepository(RoutineCatalog(PublishedExampleCatalog.all))
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = repository,
        )
        state.openCreateRoutine()
        val editor = state.screen

        val created = state.createRoutine(
            "Change bed linen",
            listOf(RoutineStepContent("Take the old sheet off.", " ")),
        )

        assertEquals(false, created)
        assertEquals(editor, state.screen)
        assertNull(repository.createdTitle)
    }

    @Test
    fun openingEditRoutinePreservesStepContentInDraft() {
        val image = RoutineStepImage(
            source = RoutineImageSource.BUNDLED,
            assetId = "bed-linen-remove-sheet",
            semanticRole = RoutineImageSemanticRole.INFORMATIVE,
            descriptionOverride = "A fitted sheet being pulled from a mattress corner.",
        )
        val userRoutine = testUserRoutine(
            note = "Put the old sheet in the laundry basket.",
            image = image,
        )
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = FakeRoutineRepository(
                RoutineCatalog(
                    routines = listOf(userRoutine) + PublishedExampleCatalog.all,
                    userRoutineIds = setOf(userRoutine.id),
                ),
            ),
        )

        state.openEditRoutine(userRoutine.id)

        val screen = state.screen as AppScreen.EditRoutine
        assertEquals(
            RoutineStepContent(
                instruction = "Take the old sheet off the mattress.",
                note = "Put the old sheet in the laundry basket.",
                id = userRoutine.steps.single().id,
                image = image,
            ),
            screen.draft.steps.single(),
        )
    }

    @Test
    fun editingUserRoutineUpdatesItAndReturnsToManage() {
        val userRoutine = testUserRoutine()
        val repository = FakeRoutineRepository(
            RoutineCatalog(
                routines = listOf(userRoutine) + PublishedExampleCatalog.all,
                userRoutineIds = setOf(userRoutine.id),
            ),
        )
        val state = newState(FakeSessionStore(), repository)

        state.openManageRoutines()
        state.openEditRoutine(userRoutine.id)
        val existingStep = (state.screen as AppScreen.EditRoutine).draft.steps.single()
        val saved = state.updateRoutine(
            userRoutine.id,
            "Change bed linen",
            listOf(
                existingStep.copy(
                    instruction = "Put a clean sheet on the mattress.",
                    note = "Smooth out the corners.",
                ),
            ),
        )

        assertTrue(saved)
        assertEquals(AppScreen.ManageRoutines, state.screen)
        assertEquals("Put a clean sheet on the mattress.", state.routine(userRoutine.id).steps.single().instruction)
        assertEquals("Smooth out the corners.", state.routine(userRoutine.id).steps.single().supportingInstruction)
        assertEquals(userRoutine.id, repository.updatedRoutineId)
        assertEquals(userRoutine.steps.single().id, repository.updatedSteps?.single()?.id)
    }

    @Test
    fun deletingUserRoutineRequiresConfirmationAndRemovesIt() {
        val userRoutine = testUserRoutine()
        val repository = FakeRoutineRepository(
            RoutineCatalog(
                routines = listOf(userRoutine) + PublishedExampleCatalog.all,
                userRoutineIds = setOf(userRoutine.id),
            ),
        )
        val state = newState(FakeSessionStore(), repository)

        state.openManageRoutines()
        state.requestDeleteRoutine(userRoutine.id)

        assertEquals(AppDialog.DeleteRoutine(userRoutine.id), state.dialog)

        state.confirmDeleteRoutine(userRoutine.id)

        assertNull(state.dialog)
        assertEquals(AppScreen.ManageRoutines, state.screen)
        assertTrue(userRoutine.id !in state.userRoutineIds)
        assertEquals(userRoutine.id, repository.deletedRoutineId)
    }

    @Test
    fun activeUserRoutineCannotBeEditedOrDeleted() {
        val userRoutine = testUserRoutine()
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = FakeRoutineRepository(
                RoutineCatalog(
                    routines = listOf(userRoutine) + PublishedExampleCatalog.all,
                    userRoutineIds = setOf(userRoutine.id),
                ),
            ),
        )
        state.startRoutine(userRoutine.id)
        state.openManageRoutines()

        state.openEditRoutine(userRoutine.id)
        state.requestDeleteRoutine(userRoutine.id)

        assertEquals(AppScreen.ManageRoutines, state.screen)
        assertNull(state.dialog)
    }

    @Test
    fun movingUserRoutineUpdatesItsHomeOrder() {
        val firstUserRoutine = testUserRoutine()
        val secondUserRoutine = Routine(
            id = "33333333-3333-4333-8333-333333333333",
            name = "Prepare for a walk",
            steps = listOf(
                RoutineStep(
                    id = "33333333-3333-4333-8333-333333333334",
                    instruction = "Put on comfortable shoes.",
                ),
            ),
        )
        val state = newState(
            sessionStore = FakeSessionStore(),
            routineRepository = FakeRoutineRepository(
                RoutineCatalog(
                    routines = listOf(firstUserRoutine, secondUserRoutine) + PublishedExampleCatalog.all,
                    userRoutineIds = setOf(firstUserRoutine.id, secondUserRoutine.id),
                ),
            ),
        )

        state.openManageRoutines()
        state.openReorderRoutines()
        state.moveUserRoutine(secondUserRoutine.id, offset = -1)

        assertEquals(AppScreen.ReorderRoutines, state.screen)
        assertEquals(
            listOf(secondUserRoutine.id, firstUserRoutine.id),
            state.routines.filter { it.id in state.userRoutineIds }.map(Routine::id),
        )
    }

    @Test
    fun invalidSavedSessionIsIgnoredWhenRepositoryDoesNotContainRoutine() {
        val state = newState(
            sessionStore = FakeSessionStore(saved = ActiveSession("missing", "missing-step")),
            routineRepository = FakeRoutineRepository(RoutineCatalog(PublishedExampleCatalog.all)),
        )

        assertNull(state.activeSession)
    }
}

private class FakeRoutineRepository(
    initialCatalog: RoutineCatalog,
) : RoutineRepository {
    private var catalog = initialCatalog
    override val bundledContent = EnglishBundledRoutineContentSource(
        initialCatalog.routines.filterNot { it.id in initialCatalog.userRoutineIds },
    )
    val createdRoutineIds = mutableListOf<String>()
    var createFailuresRemaining: Int = 0
    var createdTitle: String? = null
        private set
    var createdSteps: List<RoutineStepContent>? = null
        private set
    var updatedRoutineId: String? = null
        private set
    var updatedSteps: List<RoutineStepContent>? = null
        private set
    var deletedRoutineId: String? = null
        private set

    override fun loadCatalog(): RoutineCatalog = catalog

    override fun createRoutine(
        routineId: String,
        title: String,
        steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage,
    ): RoutineCatalog {
        createdRoutineIds += routineId
        createdTitle = title
        createdSteps = steps
        if (createFailuresRemaining > 0) {
            createFailuresRemaining -= 1
            throw RoutineStoreException("Injected create failure.")
        }
        val routine = Routine(
            id = routineId,
            name = title,
            readingLanguage = readingLanguage,
            steps = steps.mapIndexed { index, step ->
                RoutineStep(
                    id = step.id ?: "22222222-2222-4222-8222-${(index + 1).toString().padStart(12, '0')}",
                    instruction = step.instruction,
                    supportingInstruction = step.note,
                    image = step.image,
                )
            },
        )
        return catalog.copy(
            routines = listOf(routine) + catalog.routines,
            userRoutineIds = catalog.userRoutineIds + routine.id,
        ).also { catalog = it }
    }

    override fun updateRoutine(
        routineId: String,
        title: String,
        steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage,
    ): RoutineCatalog {
        updatedRoutineId = routineId
        updatedSteps = steps
        val updatedRoutine = Routine(
            id = routineId,
            name = title,
            readingLanguage = readingLanguage,
            steps = steps.mapIndexed { index, step ->
                RoutineStep(
                    id = step.id ?: "22222222-2222-4222-8222-${(index + 1).toString().padStart(12, '0')}",
                    instruction = step.instruction,
                    supportingInstruction = step.note,
                    image = step.image,
                )
            },
        )
        return catalog.copy(
            routines = catalog.routines.map { routine ->
                if (routine.id == routineId) updatedRoutine else routine
            },
        ).also { catalog = it }
    }

    override fun deleteRoutine(routineId: String): RoutineCatalog {
        deletedRoutineId = routineId
        return catalog.copy(
            routines = catalog.routines.filterNot { it.id == routineId },
            userRoutineIds = catalog.userRoutineIds - routineId,
        ).also { catalog = it }
    }

    override fun reorderUserRoutines(routineIds: List<String>): RoutineCatalog {
        val userRoutinesById = catalog.routines
            .filter { it.id in catalog.userRoutineIds }
            .associateBy(Routine::id)
        require(routineIds.toSet() == catalog.userRoutineIds)
        return catalog.copy(
            routines = routineIds.map(userRoutinesById::getValue) +
                catalog.routines.filterNot { it.id in catalog.userRoutineIds },
        ).also { catalog = it }
    }
}

private fun List<String>.singleDistinct(): String = distinct().single()

private fun String.isUuidLikeForTest(): Boolean {
    return Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
    ).matches(this)
}

private fun testUserRoutine(
    note: String? = null,
    image: RoutineStepImage? = null,
): Routine {
    return Routine(
        id = "11111111-1111-4111-8111-111111111111",
        name = "Change bed linen",
        steps = listOf(
            RoutineStep(
                id = "11111111-1111-4111-8111-111111111112",
                instruction = "Take the old sheet off the mattress.",
                supportingInstruction = note,
                image = image,
            ),
        ),
    )
}
