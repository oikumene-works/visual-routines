package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/** An unconfirmed write may already be on disk. Keep the previous order for an identical retry. */
internal enum class RoutineMoveResult { Moved, NotSaved, Unconfirmed, Ignored }

internal enum class NameSaveResult { Saved, NotSaved, Unconfirmed, Stale, NotAllowed }

/** Reveal one routine on Home. A verified pause or finish can also receive TalkBack focus. */
internal class HomeReveal(val routineId: String, val pausedRunId: UUID? = null)

internal data class CheckedFinish(val entry: Completion, val recorded: Boolean)

/** Each failed tap has a fresh identity, including a retry on the same card. */
internal class FailedFinishCheck(val runId: UUID)

internal class VisualRoutinesState(
    sessionStore: RunStorage,
    private val routineRepository: RoutineRepository,
    private val settingsStore: SettingsStore = InMemorySettingsStore(),
    private val historyStore: HistoryStore? = null,
    private val launchProgress: (suspend () -> Unit) -> Unit,
) {
    private var pendingCreateRoutineId: String? = null
    private var unresolvedDeletion by mutableStateOf<AppDialog.DeleteRoutine?>(null)

    private var routineCatalog = routineRepository.loadCatalog()
    private val bundledContentSource = routineRepository.bundledContent
    // The run can leave progress before the finish screen reads its title.
    private data class FinishedRoutine(val routine: Routine, val exampleLanguage: String?)
    private var completed: FinishedRoutine? = null
    private val completedRoutine get() = completed?.routine
    var showFinishWarning by mutableStateOf(false)
        private set
    var recordingFinish by mutableStateOf<RecordingFinish?>(null)
        private set
    var pendingNotice by mutableStateOf<PendingNotice?>(null)
        private set

    var routines: List<Routine> by mutableStateOf(routineCatalog.routines)
        private set

    var userRoutineIds: Set<String> by mutableStateOf(routineCatalog.userRoutineIds)
        private set

    /** A failed catalog read cannot establish that all names are distinct. */
    var personalNames by mutableStateOf(PersonalRoutineNames.from(routineCatalog))
        private set

    /** A rejected draft stays in the editor and can be corrected without losing the draft ID. */
    var nameProblem by mutableStateOf<RoutineNameProblem?>(null)
        private set

    var userRoutineLoadError: RoutineStoreException? by mutableStateOf(routineCatalog.userRoutineLoadError)
        private set

    // A later write error does not invalidate a previously loaded list.
    var routineReadFailures by mutableIntStateOf(if (routineCatalog.userRoutineLoadError == null) 0 else 1)
        private set

    var homeSettings: HomeSettings by mutableStateOf(settingsStore.load())
        private set

    private var editingGuidanceDismissedForVisit by mutableStateOf(false)

    val showEditingAccessGuidance: Boolean
        get() = homeSettings.showEditingAccessGuidance && !editingGuidanceDismissedForVisit

    private var settingsReturn: AppScreen.CorrectNames? = null

    var screen: AppScreen by mutableStateOf(
        if (homeSettings.errorLogIntroductionPending && homeSettings.allowRoutineEditing &&
            !homeSettings.technicalErrorLoggingEnabled) AppScreen.ErrorLogIntroduction
        else firstCorrection() ?: AppScreen.Home,
    )
        private set

    var dialog: AppDialog? by mutableStateOf(null)
        private set

    val progress = RunProgress(sessionStore, historyStore, routineRepository::loadCatalog)
    var progressReady by mutableStateOf(false)
        private set
    var progressBusy by mutableStateOf(false)
        private set
    var homeReveal by mutableStateOf<HomeReveal?>(null)
        private set
    var checkedFinishes by mutableStateOf<List<CheckedFinish>>(emptyList())
        private set
    var failedFinishCheck by mutableStateOf<FailedFinishCheck?>(null)
        private set
    var recoveredAt by mutableStateOf<UUID?>(null)
        private set
    private var runnerId by mutableStateOf<String?>(null)
    private var afterLoad: (() -> Unit)? = null
    private var expiryReadPending = false

    val currentRun: OpenRun? get() = runnerId?.let(progress.runs::get)
    val unfinishedRuns: List<OpenRun>
        get() = routines.mapNotNull { routine ->
            progress.runs[routine.id]?.takeUnless { progress.unavailable(routine.id) || needsName(routine.id) }
        }
    val runsToCheck: List<OpenRun>
        get() = routines.mapNotNull { routine ->
            progress.runs[routine.id]?.takeIf { it.needsFinishCheck && !needsName(routine.id) }
        }
    val startChoices: List<Routine>
        get() = if (progress.unreadable) emptyList() else availableRoutines
    val temporaryChoices: List<Routine>
        get() = if (progress.unreadable) availableRoutines else emptyList()
    private val availableRoutines: List<Routine>
        get() = homeRoutines.filterNot { it.id in progress.runs || progress.unavailable(it.id) }

    val personalChoices get() = routines.filter { it.id in userRoutineIds && !needsName(it.id) }

    fun needsName(id: String) = personalNames?.match(id) != null

    private fun firstCorrection() = personalNames?.groups?.firstOrNull()?.let {
        AppScreen.CorrectNames(NameCorrectionState(this, it))
    }

    /** All routes use the same group, including paused runs and individual history actions. */
    fun redirectMatchingName(id: String): Boolean {
        val group = personalNames?.group(id) ?: return false
        if (routineReadFailures == 0 && unresolvedDeletion == null) {
            dialog = null
            screen = AppScreen.CorrectNames(NameCorrectionState(this, group))
        }
        return true
    }

    fun canEdit(id: String): Boolean = progressReady && !progressBusy && homeSettings.allowRoutineEditing &&
        id in userRoutineIds && !needsName(id) && !progress.isProtected(id)

    init {
        reloadProgress()
    }

    /** Serialize user commands as well as file operations. A rapid double tap cannot skip a step. */
    private fun perform(action: suspend () -> Unit) {
        if (progressBusy) return
        progressBusy = true
        launchProgress {
            try {
                action()
                while (expiryReadPending) readAfterExpiry()
            } finally {
                progressBusy = false
            }
            val next = afterLoad
            afterLoad = null
            next?.invoke()
        }
    }

    fun whenProgressReady(action: () -> Unit) {
        if (progressBusy) afterLoad = action else action()
    }

    fun reloadProgress() = reloadProgress(null)

    fun retryFinishCheck(run: OpenRun) {
        if (screen != AppScreen.Home || dialog != null || run !in runsToCheck) return
        reloadProgress(run)
    }

    private fun reloadProgress(request: OpenRun?) {
        perform {
            val checking = if (request != null) runsToCheck else emptyList()
            if (unresolvedDeletion != null) checkRoutineList(routineRepository.loadCatalog())
            progress.reload(routineCatalog, startup = !progressReady)
            progressReady = true
            if (request != null && screen == AppScreen.Home) {
                failedFinishCheck = if (request in runsToCheck) FailedFinishCheck(request.id) else null
                checkedFinishes = verifiedFinishes(checking)
                // One read can resolve several cards. Follow the run whose button was pressed.
                homeReveal = when {
                    unfinishedRuns.any { it.id == request.id } -> HomeReveal(request.routineId, request.id)
                    failedFinishCheck != null || checkedFinishes.any { it.entry.id == request.id.toString() } ->
                        HomeReveal(request.routineId)
                    else -> null
                }
            }
        }
    }

    /** One read can resolve several cards. Match exact run identities before naming a result. */
    private fun verifiedFinishes(checking: List<OpenRun>): List<CheckedFinish> {
        val snapshot = progress.historySnapshot ?: return emptyList()
        val pending = snapshot.pending(historyClock?.today() ?: return emptyList())?.toSet() ?: return emptyList()
        val recorded = snapshot.history?.recorded?.toSet() ?: return emptyList()
        val receipts = snapshot.recording.staged.associateBy { it.id }
        return checking.mapNotNull { run ->
            val entry = receipts[run.id.toString()] ?: return@mapNotNull null
            if (entry.routineId != run.routineId || run.routineId in progress.runs ||
                progress.unavailable(run.routineId) || progress.unreadable) return@mapNotNull null
            when (entry) {
                in recorded -> CheckedFinish(entry, true)
                in pending -> CheckedFinish(entry, false)
                else -> null
            }
        }
    }

    fun clearCheckedFinishes() {
        checkedFinishes = emptyList()
    }

    /** Coalesce worker updates during a command without displacing a queued user action. */
    fun historyExpired() {
        if (progressBusy) expiryReadPending = true else perform { readAfterExpiry() }
    }

    private suspend fun readAfterExpiry() {
        expiryReadPending = false
        val snapshot = progress.refreshHistory()
        when (val current = screen) {
            is AppScreen.History -> current.view.afterExpiry(snapshot)
            is AppScreen.Pending -> current.view.afterExpiry(snapshot)
            else -> Unit
        }
        val finish = recordingFinish as? RecordingFinish.Attempt ?: return
        val policy = snapshot?.recording?.policy(finish.entry.routineId) ?: return
        if (!policy.retains(finish.entry.date, requireNotNull(historyClock).today())) {
            recordingFinish = finish.copy(result = RecordingResult.Expired, preserved = false)
        }
    }

    fun revealed(request: HomeReveal) {
        if (request === homeReveal) homeReveal = null
    }

    fun clearRecovery(token: UUID) {
        if (recoveredAt == token) recoveredAt = null
    }

    val homeRoutines: List<Routine>
        get() = routines.filter { routine ->
            routine.id != unresolvedDeletion?.routineId && !needsName(routine.id) &&
                (if (routine.id in userRoutineIds) routineReadFailures == 0 else homeSettings.showExampleRoutines)
        }

    /** Running and just-completed examples retain their content language independently of the catalog. */
    fun routine(id: String): Routine {
        if (screen == AppScreen.Complete(id)) completedRoutine?.let { return it }
        progress.runs[id]?.session?.let { routineForSession(it) }?.let { return it }
        return routines.first { it.id == id }
    }

    private fun routineForSession(session: ActiveSession): Routine? {
        val catalogRoutine = routines.find { it.id == session.routineId } ?: return null
        val language = exampleLanguage(session) ?: return catalogRoutine
        return bundledContentSource.inLanguage(language)?.find { it.id == session.routineId }
    }

    /** A personal name need not use the language chosen for the instructions. */
    fun exampleLanguage(session: ActiveSession): String? =
        if (session.routineId in userRoutineIds) null
        else session.bundledContentLanguage ?: LEGACY_BUNDLED_CONTENT_LANGUAGE

    val completedExampleLanguage get() = completed?.exampleLanguage

    fun openRoutine(routineId: String) {
        if (progressBusy || progress.unreadable || progress.unavailable(routineId)) return
        if (redirectMatchingName(routineId)) return
        if (routineId in progress.runs) {
            homeReveal = HomeReveal(routineId)
            backHome()
        } else screen = AppScreen.RoutineStart(routineId)
    }

    val historyClock get() = historyStore?.clock

    /** Re-read on entry, without recording anything or retiring receipts. */
    fun openPending() {
        val clock = historyClock ?: return
        if (screen != AppScreen.Home || dialog != null || progressBusy) return
        perform {
            val entries = progress.refreshHistory()?.pending(clock.today())
            if (screen == AppScreen.Home && dialog == null && !entries.isNullOrEmpty()) {
                val batch = PendingBatch(entries)
                if (batch.groups.size == 1 && redirectMatchingName(batch.groups.keys.single())) return@perform
                screen = AppScreen.Pending(PendingState(this, batch, clock))
            }
        }
    }

    fun runPendingCommand(view: PendingState, action: suspend () -> Unit) {
        if ((screen as? AppScreen.Pending)?.view === view) perform(action)
    }

    fun leavePending(view: PendingState, notice: PendingNotice? = null) {
        if ((screen as? AppScreen.Pending)?.view !== view) return
        pendingNotice = notice
        screen = AppScreen.Home
    }

    suspend fun deletePending(batch: PendingBatch): HistoryOutcome {
        val store = requireNotNull(historyStore)
        val pending = progress.refreshHistory()?.pending(store.clock.today()) ?: return HistoryOutcome.Unverified
        if (!homeSettings.allowRoutineEditing || batch.groups.keys.any(::needsName) ||
            !batch.matches(pending)) return HistoryOutcome.Stale
        if (!progress.releaseReceipts(routineCatalog, batch.entries)) return HistoryOutcome.Unchanged
        if (!homeSettings.allowRoutineEditing) return HistoryOutcome.Stale
        val result = store.deletePending(batch)
        val after = progress.refreshHistory()
        return if (result == HistoryOutcome.Unverified) batch.deletionOutcome(after, store.clock.today()) else result
    }

    /** An unavailable history is distinct from an empty one and offers a read retry. */
    fun historyEntry(id: String, today: HistoryDay): HistoryEntry {
        if (historyStore == null) return HistoryEntry.Hidden
        val saved = progress.historySnapshot?.records(id) ?: return HistoryEntry.Plain
        return when {
            saved.counts(today).recorded > 0 -> HistoryEntry.WithCompletions
            homeSettings.allowRoutineEditing || saved.enabled -> HistoryEntry.Plain
            else -> HistoryEntry.Hidden
        }
    }

    fun openSharedHistory() {
        val clock = historyClock ?: return
        if (screen != AppScreen.Home || dialog != null || progressBusy) return
        val view = SharedHistoryState(clock)
        screen = AppScreen.SharedHistory(view)
        refreshSharedHistory(view)
    }

    fun refreshSharedHistory(view: SharedHistoryState) {
        if ((screen as? AppScreen.SharedHistory)?.view === view) perform { progress.refreshHistory() }
    }

    fun openHistoryFromDay(source: SharedHistoryState, id: String) {
        if ((screen as? AppScreen.SharedHistory)?.view !== source || dialog != null || progressBusy) return
        val date = source.day ?: return
        val snapshot = progress.historySnapshot ?: return
        if (routines.none { it.id == id } || snapshot.recording.policy(id)?.retains(date, source.clock.today()) != true ||
            snapshot.history?.recorded?.any { it.routineId == id && it.date == date } != true) return
        if (redirectMatchingName(id)) return
        val view = RoutineHistoryState(id, this, source.clock, source)
        screen = AppScreen.History(view)
        view.refresh()
    }

    fun openHistory() {
        val start = screen as? AppScreen.RoutineStart ?: return
        val store = historyStore ?: return
        if (progressBusy || dialog != null || start.temporary) return
        if (redirectMatchingName(start.routineId)) return
        if (historyEntry(start.routineId, store.clock.today()) == HistoryEntry.Hidden) return
        val view = RoutineHistoryState(start.routineId, this, store.clock)
        screen = AppScreen.History(view)
        view.refresh()
    }

    fun runHistoryCommand(view: RoutineHistoryState, action: suspend () -> Unit) {
        if ((screen as? AppScreen.History)?.view === view) perform(action)
    }

    suspend fun applyHistoryChange(change: HistoryChange, checkOnly: Boolean): HistoryOutcome {
        val store = requireNotNull(historyStore)
        if (checkOnly) return store.checkChange(change)
        val removing = change.before.staged - change.after.staged.toSet()
        if (!progress.releaseReceipts(routineCatalog, removing)) return store.checkChange(change)
        return store.change(change)
    }

    fun leaveHistory(view: RoutineHistoryState) {
        if (!progressBusy && (screen as? AppScreen.History)?.view === view) {
            screen = view.fromDay?.let { AppScreen.SharedHistory(it) } ?: AppScreen.RoutineStart(view.id)
        }
    }

    /** This route never submits a write or treats an unreadable saved position as a fresh start. */
    fun chooseTemporaryRoutine() {
        if (!progressBusy && screen == AppScreen.Home && temporaryChoices.isNotEmpty()) {
            screen = AppScreen.ChooseTemporary
        }
    }

    fun previewTemporary(routineId: String) {
        if (screen == AppScreen.ChooseTemporary && redirectMatchingName(routineId)) return
        if (screen == AppScreen.ChooseTemporary && temporaryChoices.any { it.id == routineId }) {
            screen = AppScreen.RoutineStart(routineId, temporary = true)
        }
    }

    fun leaveStart() {
        if ((screen as? AppScreen.RoutineStart)?.temporary == true) {
            screen = if (temporaryChoices.isEmpty()) AppScreen.Home else AppScreen.ChooseTemporary
        } else backHome()
    }

    fun startTemporary(routineId: String) {
        if (screen != AppScreen.RoutineStart(routineId, temporary = true) || progressBusy ||
            !progress.unreadable || routineId in progress.runs || progress.unavailable(routineId)) return
        if (redirectMatchingName(routineId)) return
        progress.startWithoutSaving(UUID.randomUUID(), initialSession(routineId))
        enterRunner(routineId)
    }

    /** After a read failure, an absent document cannot confirm that the personal list is empty. */
    fun retryRoutineLoad() {
        if (routineReadFailures == 0) return
        checkRoutineList(routineRepository.loadCatalog())
        if (routineReadFailures == 0) firstCorrection()?.let { screen = it }
    }

    /** Reuse the image cleanup read if leaving a draft whose save may already have taken effect. */
    fun catalogOnEditorExit(recheckSave: Boolean): RoutineCatalog {
        val catalog = routineRepository.loadCatalog()
        if (recheckSave) checkRoutineList(catalog)
        return catalog
    }

    private fun checkRoutineList(catalog: RoutineCatalog) {
        if (catalog.userRoutineLoadError != null || catalog.userRoutineDocumentMissing) {
            userRoutineLoadError = catalog.userRoutineLoadError ?: userRoutineLoadError
            routineReadFailures++
            return
        }
        updateCatalog(catalog)
    }

    fun openManageRoutines() {
        if (!homeSettings.allowRoutineEditing) return
        screen = AppScreen.ManageRoutines
        dialog = null
        unresolvedDeletion?.let { showDeletionResult(it, routineRepository.loadCatalog(), dismiss = true) }
    }

    fun openSettings() {
        settingsReturn = screen as? AppScreen.CorrectNames
        dialog = null
        editingGuidanceDismissedForVisit = false
        screen = AppScreen.Settings
    }

    /** Opens ordinary management without changing permission or any saved setting. */
    fun openEditingSettings() {
        dialog = null
        screen = AppScreen.EditingSettings
    }

    /** Both choices close the card now; only permanent suppression changes saved settings. */
    fun dismissEditingAccessGuidance(showNextTime: Boolean) {
        editingGuidanceDismissedForVisit = true
        if (!showNextTime) updateHomeSettings(homeSettings.copy(showEditingAccessGuidance = false))
    }

    fun isTipExpanded(tip: AppTip): Boolean = tip.storageValue !in homeSettings.collapsedTips

    /** Tip preferences are independent of editing permission, including while editing is off. */
    fun updateTipExpanded(tip: AppTip, expanded: Boolean) {
        val collapsed = homeSettings.collapsedTips
        updateHomeSettings(homeSettings.copy(
            collapsedTips = if (expanded) collapsed - tip.storageValue else collapsed + tip.storageValue,
        ))
    }

    /** Opens the Home visibility controls only while routine editing is allowed. */
    fun openHomeSettings() {
        if (!homeSettings.allowRoutineEditing) return
        dialog = null
        screen = AppScreen.HomeSettings
    }

    /** Appearance remains available independently of ordinary routine editing permission. */
    fun openAppearanceSettings() {
        dialog = null
        screen = AppScreen.AppearanceSettings
    }

    /** The offline guide is available even when editing is off. */
    fun openUserGuide() {
        dialog = null
        screen = AppScreen.UserGuide
    }

    fun openPrivacyPolicy() {
        dialog = null
        screen = AppScreen.PrivacyPolicy
    }

    /** Logging information remains readable when ordinary editing is off. */
    fun openErrorLogSettings() {
        dialog = null
        screen = AppScreen.ErrorLogSettings
    }

    /** Opens the public contact page without changing editing permission or routine data. */
    fun openFeedback() {
        dialog = null
        screen = AppScreen.Feedback
    }

    fun backToSettings() {
        dialog = null
        screen = AppScreen.Settings
    }

    fun updateShowExampleRoutines(show: Boolean) {
        if (!homeSettings.allowRoutineEditing) return
        updateHomeSettings(homeSettings.copy(showExampleRoutines = show))
    }

    fun updateAllowRoutineEditing(allow: Boolean) {
        updateHomeSettings(homeSettings.copy(allowRoutineEditing = allow))
        // An already-open visibility page must not outlive its editing permission.
        if (!allow && screen == AppScreen.HomeSettings) backToSettings()
        if (!allow) (screen as? AppScreen.CorrectNames)?.view?.editingDisabled()
        if (!allow) (screen as? AppScreen.History)?.view?.cancelEditing()
        if (!allow) (screen as? AppScreen.Pending)?.view?.cancelEditing()
    }

    /** Permission changes alone never change logging; this separate action requires editing. */
    fun updateTechnicalErrorLogging(enabled: Boolean) {
        if (!homeSettings.allowRoutineEditing) return
        updateHomeSettings(homeSettings.copy(technicalErrorLoggingEnabled = enabled, errorLogIntroductionPending = false))
    }

    /** Saves either explicit first-launch decision together with its completion marker. */
    fun completeErrorLogIntroduction(enabled: Boolean) {
        if (screen != AppScreen.ErrorLogIntroduction || !homeSettings.errorLogIntroductionPending ||
            !homeSettings.allowRoutineEditing) return
        updateTechnicalErrorLogging(enabled)
        screen = firstCorrection() ?: AppScreen.Home
    }

    /** Changes appearance without navigating or resetting the retained dark style. */
    fun updateAppearanceMode(mode: AppearanceMode) {
        updateHomeSettings(homeSettings.copy(appearanceMode = mode))
    }

    /** Saves the dark style in every mode without changing the current appearance mode. */
    fun updateDarkThemeStyle(style: DarkThemeStyle) {
        updateHomeSettings(homeSettings.copy(darkThemeStyle = style))
    }

    fun openCreateRoutine(
        draft: CreateRoutineDraft = CreateRoutineDraft(
            readingLanguage = RoutineReadingLanguage.forLanguageTag(bundledContentSource.current().languageTag),
        ),
        returnDestination: CreateRoutineReturnDestination = CreateRoutineReturnDestination.Home,
        routineId: String = UUID.randomUUID().toString(),
    ) {
        if (!homeSettings.allowRoutineEditing) return
        pendingCreateRoutineId = routineId
        nameProblem = null
        dialog = null
        screen = AppScreen.CreateRoutine(draft, returnDestination, routineId)
    }

    /** Capture the interface language once. Copies and restored drafts already carry their own choice. */
    fun openCreateRoutineFromManage(editorLanguage: RoutineReadingLanguage) {
        openCreateRoutine(
            draft = CreateRoutineDraft(readingLanguage = editorLanguage),
            returnDestination = CreateRoutineReturnDestination.ManageRoutines,
        )
    }

    val exampleRoutines: List<Routine>
        get() = routines.filterNot { it.id in userRoutineIds }

    /** Refresh a retained screen without rereading personal storage or resetting a draft or session. */
    fun refreshBundledContent() {
        val current = bundledContentSource.current().routines
        if (exampleRoutines != current) {
            routines = routines.filter { it.id in userRoutineIds } + current
            routineCatalog = routineCatalog.copy(routines = routines)
        }
    }

    val canChooseCopySource: Boolean
        get() = homeSettings.allowRoutineEditing && progressReady && !progressBusy &&
            routineReadFailures == 0 && unresolvedDeletion == null && personalNames != null

    fun openCopyChooser() {
        if (!canChooseCopySource) return
        dialog = null
        screen = AppScreen.ChooseRoutine
    }

    /** A paused run protects editing its steps, but copying only reads the saved instructions. */
    fun openRoutineCopy(routineId: String) {
        if (redirectMatchingName(routineId)) return
        if (!canChooseCopySource) return
        val names = personalNames ?: return
        val content = bundledContentSource.current()
        val personal = routineId in userRoutineIds
        val source = (if (personal) routines else content.routines).find { it.id == routineId } ?: return
        val language = if (personal) source.readingLanguage else RoutineReadingLanguage.forLanguageTag(content.languageTag)
        openCreateRoutine(
            draft = CreateRoutineDraft(
                title = names.suggestCopyName(source.name, content.copyLabel),
                readingLanguage = language,
                steps = source.steps.map { step ->
                    RoutineStepContent(
                        id = UUID.randomUUID().toString(),
                        instruction = step.instruction,
                        note = step.supportingInstruction,
                        image = step.image,
                    )
                },
            ),
            returnDestination = CreateRoutineReturnDestination.CopyChooser,
        )
    }

    fun openReorderRoutines() {
        if (homeSettings.allowRoutineEditing && personalChoices.size > 1) {
            dialog = null
            screen = AppScreen.ReorderRoutines
        }
    }

    fun backToManageRoutines() {
        dialog = null
        screen = AppScreen.ManageRoutines
    }

    fun openEditRoutine(routineId: String) {
        if (redirectMatchingName(routineId)) return
        if (!homeSettings.allowRoutineEditing) return
        val routine = routines.find { it.id == routineId } ?: return
        if (!canEdit(routineId)) return

        nameProblem = null
        dialog = null
        screen = AppScreen.EditRoutine(
            routineId = routineId,
            draft = CreateRoutineDraft(
                title = routine.name,
                readingLanguage = routine.readingLanguage,
                steps = routine.steps.map { step ->
                    RoutineStepContent(
                        instruction = step.instruction,
                        note = step.supportingInstruction,
                        id = step.id,
                        image = step.image,
                    )
                },
            ),
        )
    }

    fun cancelCreateRoutine() {
        pendingCreateRoutineId = null
        dialog = null
        screen = when ((screen as? AppScreen.CreateRoutine)?.returnDestination) {
            CreateRoutineReturnDestination.CopyChooser -> when {
                !homeSettings.allowRoutineEditing -> AppScreen.Home
                routineReadFailures > 0 -> AppScreen.ManageRoutines
                else -> AppScreen.ChooseRoutine
            }
            CreateRoutineReturnDestination.ManageRoutines -> AppScreen.ManageRoutines
            CreateRoutineReturnDestination.Home,
            null -> AppScreen.Home
        }
    }

    fun cancelEditRoutine() {
        dialog = null
        screen = AppScreen.ManageRoutines
    }

    fun openRoutineStart(routineId: String): Boolean {
        if (routines.none { it.id == routineId }) return false
        dialog = null
        openRoutine(routineId)
        return true
    }

    fun openRunnerAt(routineId: String, stepNumber: Int) =
        setValidationSession(routineId, stepNumber, AppScreen.Runner)

    fun resumeValidationRunner(): Boolean {
        val run = unfinishedRuns.singleOrNull() ?: return false
        continueRoutine(run)
        return true
    }

    fun openHomeWithPausedSession(routineId: String, stepNumber: Int) =
        setValidationSession(routineId, stepNumber, AppScreen.Home)

    fun openComplete(routineId: String): Boolean {
        if (redirectMatchingName(routineId)) return false
        if (routines.none { it.id == routineId }) return false
        perform {
            val routine = routine(routineId)
            val run = progress.runs[routineId]
            if (run != null) progress.finish(routineCatalog, run)
            showComplete(routine, run)
        }
        return true
    }

    fun backHome() {
        if (progressBusy) return
        dialog = null
        runnerId = null
        val correction = settingsReturn.takeIf { screen == AppScreen.Settings }
        settingsReturn = null
        screen = correction ?: AppScreen.Home
    }

    fun createRoutine(title: String, steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage = (screen as? AppScreen.CreateRoutine)?.draft?.readingLanguage
            ?: RoutineReadingLanguage.forLanguageTag(bundledContentSource.current().languageTag)): Boolean {
        if (!homeSettings.allowRoutineEditing) return false
        nameProblem = personalNames?.problem(pendingCreateRoutineId, title)
        if (nameProblem != null) return false
        val normalizedTitle = title.trim()
        val normalizedSteps = steps.map(RoutineStepContent::normalized)
        if (
            normalizedTitle.isEmpty() ||
                normalizedSteps.isEmpty() ||
                normalizedSteps.any { it.instruction.isEmpty() || it.note?.isEmpty() == true }
        ) {
            return false
        }

        val routineId = pendingCreateRoutineId
            ?: UUID.randomUUID().toString().also { pendingCreateRoutineId = it }
        if (!progressReady || progressBusy || progress.unavailable(routineId) || routineId in progress.runs ||
            routineId in userRoutineIds && progress.isProtected(routineId)) return false
        return try {
            val catalog = routineRepository.createRoutine(routineId, normalizedTitle, normalizedSteps, readingLanguage)
            updateCatalog(catalog)
            pendingCreateRoutineId = null
            val editor = screen as? AppScreen.CreateRoutine
            screen = if (editor?.returnDestination == CreateRoutineReturnDestination.CopyChooser) {
                AppScreen.RoutineStart(routineId)
            } else {
                editor?.savedName = normalizedTitle
                AppScreen.Home
            }
            true
        } catch (rejection: NameRejected) {
            nameProblem = rejection.problem
            false
        } catch (error: RoutineStoreException) {
            userRoutineLoadError = error
            false
        }
    }

    fun updateRoutine(routineId: String, title: String, steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage = routines.find { it.id == routineId }?.readingLanguage
            ?: RoutineReadingLanguage.TalkBackDefault): Boolean {
        if (!canEdit(routineId)) return false
        nameProblem = personalNames?.problem(routineId, title)
        if (nameProblem != null) return false
        val normalizedSteps = steps.map(RoutineStepContent::normalized)
        if (
            title.isBlank() ||
                normalizedSteps.isEmpty() ||
                normalizedSteps.any { it.instruction.isEmpty() || it.note?.isEmpty() == true }
        ) {
            return false
        }

        return try {
            updateCatalog(routineRepository.updateRoutine(routineId, title, normalizedSteps, readingLanguage))
            screen = AppScreen.ManageRoutines
            true
        } catch (rejection: NameRejected) {
            nameProblem = rejection.problem
            false
        } catch (error: RoutineStoreException) {
            userRoutineLoadError = error
            false
        }
    }

    /** A paused run protects its steps, but a confirmed name-only change leaves those steps intact. */
    fun saveNameCorrection(change: RoutineNameChange): NameSaveResult {
        if (!homeSettings.allowRoutineEditing || !progressReady || progressBusy ||
            personalNames == null || routineReadFailures != 0 || unresolvedDeletion != null
        ) return NameSaveResult.NotAllowed
        return try {
            updateCatalog(routineRepository.correctNames(change))
            NameSaveResult.Saved
        } catch (_: NameRejected) {
            // The preview no longer describes the stored group. Give the next review fresh names.
            checkRoutineList(routineRepository.loadCatalog())
            NameSaveResult.Stale
        } catch (error: RoutineStoreException) {
            if (error.mayHaveCommitted) NameSaveResult.Unconfirmed else NameSaveResult.NotSaved
        }
    }

    /** Leaving with an unknown result must not expose stale names or repeat a write. */
    fun recheckNameSave() = checkRoutineList(routineRepository.loadCatalog())

    private fun canDeleteRoutine(routineId: String) =
        screen == AppScreen.ManageRoutines && canEdit(routineId)

    fun requestDeleteRoutine(routineId: String) {
        if (redirectMatchingName(routineId)) return
        if (dialog == null && canDeleteRoutine(routineId)) {
            perform { previewDeletion(routineId) }
        }
    }

    private suspend fun previewDeletion(id: String, changed: Boolean = false) {
        val snapshot = progress.refreshHistory()
        if (screen != AppScreen.ManageRoutines || !homeSettings.allowRoutineEditing || id !in userRoutineIds) return
        if (snapshot?.recording?.removingRoutine != null) return showInterruptedRemoval()
        val unavailable = historyStore != null && snapshot?.history == null
        val history = if (snapshot?.history != null) snapshot.forDeletion(id, requireNotNull(historyClock).today()) else null
        dialog = AppDialog.DeleteRoutine(id, history = history, unavailable = unavailable, changed = changed)
    }

    fun retryDeletionPreview(request: AppDialog.DeleteRoutine) {
        if (dialog === request && request.unavailable && canDeleteRoutine(request.routineId)) {
            perform { previewDeletion(request.routineId) }
        }
    }

    fun confirmDeleteRoutine(routineId: String, shown: AppDialog.DeleteRoutine? = null) {
        val request = dialog as? AppDialog.DeleteRoutine ?: return
        if (shown != null && shown !== request || request.routineId != routineId ||
            request.unconfirmed || request.unavailable || progressBusy) return
        if (!canDeleteRoutine(routineId)) {
            dialog = null
            return
        }
        val target = routine(routineId)
        perform {
            val saved = try {
                if (historyStore == null) routineRepository.deleteRoutine(routineId)
                else historyStore.deleteRoutine(target, request.history, routineRepository) {
                    dialog === request && screen == AppScreen.ManageRoutines && homeSettings.allowRoutineEditing &&
                        !progress.isProtected(routineId)
                }
            } catch (error: RoutineStoreException) {
                userRoutineLoadError = error
                dialog = request.failed(unconfirmed = error.mayHaveCommitted)
                if (request.history != null) {
                    progress.refreshHistory()
                    if (!error.mayHaveCommitted) showInterruptedRemoval()
                }
                return@perform
            }
            if (saved == null) {
                dialog = null
                previewDeletion(routineId, changed = true)
            } else {
                progress.refreshHistory()
                showDeletionResult(request, saved)
            }
        }
    }

    /** A separate Home action can finish cleanup without repeating the routine deletion. */
    private fun showInterruptedRemoval() {
        if (!progress.historyUnavailable) return
        dialog = null
        screen = AppScreen.Home
    }

    /** Verification must never submit a second deletion, even if the first write did not stick. */
    fun checkDeletion(request: AppDialog.DeleteRoutine) {
        if (!progressBusy && dialog === request && request.unconfirmed) {
            showDeletionResult(request, routineRepository.loadCatalog())
        }
    }

    private fun showDeletionResult(
        request: AppDialog.DeleteRoutine,
        catalog: RoutineCatalog,
        dismiss: Boolean = false,
    ) {
        if (catalog.userRoutineLoadError != null || catalog.userRoutineDocumentMissing) {
            userRoutineLoadError = catalog.userRoutineLoadError
            dialog = request.failed(unconfirmed = true)
            return
        }
        updateCatalog(catalog)
        dialog = if (!dismiss && request.routineId in userRoutineIds) request.failed(unconfirmed = false) else null
        showInterruptedRemoval()
    }

    fun moveUserRoutine(routineId: String, offset: Int): RoutineMoveResult {
        if (!homeSettings.allowRoutineEditing || offset == 0) return RoutineMoveResult.Ignored
        if (redirectMatchingName(routineId)) return RoutineMoveResult.Ignored
        val orderedIds = personalChoices.map(Routine::id)
        val fromIndex = orderedIds.indexOf(routineId)
        val toIndex = fromIndex + offset
        if (fromIndex == -1 || toIndex !in orderedIds.indices) return RoutineMoveResult.Ignored

        val moved = orderedIds.toMutableList().also {
            val routine = it.removeAt(fromIndex)
            it.add(toIndex, routine)
        }
        // Preserve the slots of hidden matches while reordering the available routines.
        val next = moved.iterator()
        val reorderedIds = routines.filter { it.id in userRoutineIds }.map {
            if (needsName(it.id)) it.id else next.next()
        }
        val saved = try {
            routineRepository.reorderUserRoutines(reorderedIds)
        } catch (error: RoutineStoreException) {
            userRoutineLoadError = error
            return if (error.mayHaveCommitted) RoutineMoveResult.Unconfirmed else RoutineMoveResult.NotSaved
        }
        val savedIds = saved.routines.filter { it.id in saved.userRoutineIds }.map(Routine::id)
        if (saved.userRoutineLoadError != null || savedIds != reorderedIds) {
            userRoutineLoadError = saved.userRoutineLoadError
            return RoutineMoveResult.Unconfirmed
        }
        updateCatalog(saved)
        return RoutineMoveResult.Moved
    }

    fun startRoutine(routineId: String) {
        if (dialog != null || progressBusy || screen == AppScreen.Runner || progress.unreadable) return
        if (routines.none { it.id == routineId }) return
        beginFresh(routineId, UUID.randomUUID())
    }

    private fun beginFresh(id: String, token: UUID) {
        if (redirectMatchingName(id)) return
        perform {
            val previous = dialog as? AppDialog.StartFailed
            val retry = previous?.let { if (it.uncertain) StartResult.Uncertain else StartResult.Failed }
            val result = progress.start(routineCatalog, id, token, retry)
            when (result) {
                StartResult.Started -> enterRunner(id)
                StartResult.Existing, StartResult.Protected -> {
                    dialog = null
                    homeReveal = HomeReveal(id)
                    screen = AppScreen.Home
                }
                StartResult.Failed, StartResult.Uncertain -> {
                    dialog = AppDialog.StartFailed(id, token, result == StartResult.Uncertain,
                        (previous?.attempt ?: 0) + 1)
                }
            }
        }
    }

    fun retryStart(request: AppDialog.StartFailed) {
        if (dialog == request) beginFresh(request.routineId, request.token)
    }

    fun startWithoutSaving(request: AppDialog.StartFailed) {
        if (progressBusy || dialog != request || request.uncertain) return
        val id = request.routineId
        if (redirectMatchingName(id)) return
        progress.startWithoutSaving(request.token, initialSession(id))
        enterRunner(id)
    }

    private fun initialSession(id: String): ActiveSession {
        val content = if (id in userRoutineIds) null else bundledContentSource.current()
        val routine = (content?.routines ?: routines).first { it.id == id }
        return ActiveSession(id, routine.steps.first().id, bundledContentLanguage = content?.languageTag)
    }

    private fun enterRunner(id: String) {
        completed = null
        recordingFinish = null
        runnerId = id
        dialog = currentRun?.takeIf { it.session.awaitingRecordingChoice && progress.records(id) }
            ?.let { AppDialog.Record(it.id) }
        homeReveal = null
        recoveredAt = null
        screen = AppScreen.Runner
    }

    fun continueRoutine(run: OpenRun) {
        if (redirectMatchingName(run.routineId)) return
        if (progressBusy || dialog != null || progress.unavailable(run.routineId) ||
            progress.runs[run.routineId] != run) return
        if (run.discard?.uncertain == true) {
            // The previous removal may have succeeded. Never continue a stale card as a saved run.
            perform {
                progress.reload(routineCatalog)
                val checked = progress.runs[run.routineId]
                if (progress.unreadable || progress.unavailable(run.routineId) || checked?.id != run.id) {
                    return@perform
                }
                progress.resume(checked)
                enterRunner(checked.routineId)
            }
        } else {
            progress.resume(run)
            enterRunner(run.routineId)
        }
    }

    fun requestReset(run: OpenRun) {
        if (redirectMatchingName(run.routineId)) return
        if (!progressBusy && screen == AppScreen.Home && dialog == null && !progress.unavailable(run.routineId) &&
            progress.runs[run.routineId] == run) {
            dialog = AppDialog.Reset(run)
        }
    }

    fun confirmReset(request: AppDialog.Reset) {
        if (dialog !== request || screen != AppScreen.Home || redirectMatchingName(request.run.routineId)) return
        perform {
            progress.discard(routineCatalog, request.run)
            if (request.run.withoutSaving && request.run.routineId in progress.runs) {
                homeReveal = HomeReveal(request.run.routineId)
            }
            dialog = null
        }
    }

    fun retryDiscard(run: OpenRun) {
        if (redirectMatchingName(run.routineId)) return
        if (run.discard == null || dialog != null || screen != AppScreen.Home) return
        perform { progress.discard(routineCatalog, run) }
    }

    fun requestPause() {
        if (screen != AppScreen.Runner || dialog != null) return
        if (progressBusy) {
            whenProgressReady { requestPause() }
            return
        }
        val run = currentRun ?: return
        if (run.saveFailed) {
            perform {
                save(run, run.session)
                dialog = AppDialog.Pause
            }
        } else dialog = AppDialog.Pause
    }

    fun confirmPause() {
        if (progressBusy || screen != AppScreen.Runner) return
        homeReveal = currentRun?.let { HomeReveal(it.routineId, it.id) }
        backHome()
    }

    fun dismissDialog() {
        if (progressBusy) return
        if (dialog is AppDialog.Record) {
            val run = currentRun ?: return
            perform {
                save(run, run.session.copy(awaitingRecordingChoice = false))
                dialog = null
            }
            return
        }
        val start = dialog as? AppDialog.StartFailed
        if (start != null) {
            dialog = null
            completed = null
            screen = if (start.uncertain) AppScreen.Home else AppScreen.RoutineStart(start.routineId)
            if (start.uncertain) reloadProgress()
            return
        }
        val request = dialog as? AppDialog.DeleteRoutine
        if (request?.unconfirmed == true) {
            checkDeletion(request)
            // Never start, edit or reorder a possibly deleted routine from the cached catalog.
            if ((dialog as? AppDialog.DeleteRoutine)?.unconfirmed == true) {
                unresolvedDeletion = request
                backHome()
                return
            }
        }
        dialog = null
    }

    fun previous() {
        val run = currentRun ?: return
        if (screen != AppScreen.Runner || dialog != null) return
        val engine = RoutineEngine(routine(run.routineId), run.session)
        perform { save(run, engine.previous()) }
    }

    fun done() = advance(RoutineEngine::done)

    fun skip() = advance(RoutineEngine::skip)

    fun completeToHome() {
        if (progressBusy || screen !is AppScreen.Complete) return
        val finish = recordingFinish
        if (finish is RecordingFinish.Unavailable) {
            if (dialog != AppDialog.LeaveFinish) return
            val routine = completedRoutine ?: return
            perform {
                endRun(routine, finish.run, RecordingFinish.Declined)
                // Keep the existing warning visible if the previous resume point may survive.
                if (!showFinishWarning) whenProgressReady { completeToHome() }
            }
            return
        }
        if ((finish as? RecordingFinish.Attempt)?.result == RecordingResult.Pending) {
            pendingNotice = completedRoutine?.name?.let { PendingNotice.Finish(it) }
        }
        homeReveal = completedRoutine?.id?.takeIf { it in progress.runs }?.let { HomeReveal(it) }
        completed = null
        recordingFinish = null
        backHome()
    }

    fun clearPendingNotice(notice: PendingNotice) {
        if (pendingNotice === notice) pendingNotice = null
    }

    fun backFromFinish() {
        if (progressBusy || dialog != null) return
        val finish = recordingFinish
        if (finish is RecordingFinish.Unavailable || finish is RecordingFinish.Attempt && finish.atRisk) {
            dialog = AppDialog.LeaveFinish
        } else completeToHome()
    }

    fun runAgain(routineId: String) {
        if (screen != AppScreen.Complete(routineId) || routineId in progress.runs ||
            progress.unavailable(routineId) || progressBusy || recordingFinish.needsAttention()) return
        if (progress.unreadable) screen = AppScreen.RoutineStart(routineId, temporary = true)
        else startRoutine(routineId)
    }

    private suspend fun save(run: OpenRun, next: ActiveSession) {
        progress.save(routineCatalog, run, next)
        if (currentRun?.saveFailed == true) recoveredAt = null
        else if (run.saveFailed) recoveredAt = UUID.randomUUID()
    }

    private fun advance(action: (RoutineEngine) -> AdvanceResult) {
        val run = currentRun ?: return
        if (screen != AppScreen.Runner || dialog != null) return
        val current = routine(run.routineId)
        val engine = RoutineEngine(current, run.session)
        perform {
            when (val result = action(engine)) {
                is AdvanceResult.Active -> save(run, result.session)
                AdvanceResult.Complete -> finish(current, run, engine.session)
            }
        }
    }

    private suspend fun finish(
        routine: Routine,
        run: OpenRun,
        final: ActiveSession,
        // A slow read crossing midnight must not move an automatic finish to the following day.
        day: HistoryDay? = historyStore?.clock?.today(),
    ) {
        val settings = historyStore?.settings()
        val policy = settings?.policy(routine.id)
        when {
            historyStore != null && settings == null && run.withoutSaving ->
                endRun(routine, run, RecordingFinish.Unsaved)
            // Until the policy is known, keep the cursor for Back from the skipped-step question.
            historyStore != null && settings == null ->
                showComplete(routine, run, finish = RecordingFinish.Unavailable(run, final, requireNotNull(day)))
            policy?.enabled != true -> endRun(routine, run,
                RecordingFinish.Off.takeIf { historyStore != null && homeSettings.allowRoutineEditing })
            run.withoutSaving -> endRun(routine, run, RecordingFinish.Unsaved)
            routine.steps.all { final.statuses[it.id] == StepStatus.DONE } -> record(routine, run, requireNotNull(day))
            else -> {
                save(run, final.copy(awaitingRecordingChoice = true))
                if (screen is AppScreen.Complete) enterRunner(routine.id)
                dialog = AppDialog.Record(run.id)
            }
        }
    }

    fun answerRecording(request: AppDialog.Record, record: Boolean) {
        val run = currentRun ?: return
        if (dialog !== request || request.runId != run.id || screen != AppScreen.Runner) return
        val routine = routine(run.routineId)
        perform {
            if (record) record(routine, run, requireNotNull(historyStore).clock.today())
            else endRun(routine, run, RecordingFinish.Declined)
        }
    }

    private suspend fun record(routine: Routine, run: OpenRun, date: HistoryDay) {
        val store = requireNotNull(historyStore)
        val entry = Completion(run.id.toString(), routine.id, date)
        showComplete(routine, run, finish = RecordingFinish.Saving)
        val result = store.record(entry)
        progress.finish(routineCatalog, run)
        showFinishWarning = progress.finishUnconfirmed(routine.id)
        if (!showFinishWarning && result == RecordingResult.Recorded) store.acknowledge(listOf(entry))
        recordingFinish = store.finishResult(entry, result, 1)
        progress.refreshHistory()
    }

    private suspend fun HistoryStore.finishResult(entry: Completion, result: RecordingResult, attempt: Int) =
        RecordingFinish.Attempt(entry, result, preserved = result == RecordingResult.Pending ||
            result == RecordingResult.Uncertain && settings()?.staged?.contains(entry) == true, attempt)

    /** Recheck the policy before the first attempt. Only check an uncertain write by reading. */
    fun resolveRecording(request: RecordingFinish) {
        val store = historyStore ?: return
        if (recordingFinish !== request || dialog != null || !request.needsAttention()) return
        if (request is RecordingFinish.Unavailable) {
            val routine = completedRoutine ?: return
            if (screen != AppScreen.Complete(routine.id) || progress.runs[routine.id] != request.run) return
            perform { finish(routine, request.run, request.finalSession, request.day) }
            return
        }
        if (request !is RecordingFinish.Attempt || screen != AppScreen.Complete(request.entry.routineId)) return
        perform {
            val result = when (request.result) {
                RecordingResult.Uncertain -> store.check(request.entry)
                RecordingResult.Pending -> store.retry(request.entry)
                RecordingResult.NotSaved -> store.record(request.entry)
                else -> return@perform
            }
            if (!showFinishWarning && result == RecordingResult.Recorded && request.result != RecordingResult.Uncertain) {
                store.acknowledge(listOf(request.entry))
            }
            recordingFinish = store.finishResult(request.entry, result, request.attempt + 1)
            progress.refreshHistory()
        }
    }

    private suspend fun endRun(routine: Routine, run: OpenRun, finish: RecordingFinish?) {
        progress.finish(routineCatalog, run)
        showComplete(routine, run, finish, withoutSaving = run.withoutSaving)
    }

    private fun showComplete(
        routine: Routine,
        run: OpenRun?,
        finish: RecordingFinish? = null,
        withoutSaving: Boolean = false,
    ) {
        showFinishWarning = !withoutSaving && progress.finishUnconfirmed(routine.id)
        recordingFinish = finish
        runnerId = null
        completed = FinishedRoutine(routine, run?.let { exampleLanguage(it.session) })
        dialog = null
        screen = AppScreen.Complete(routine.id)
    }

    private fun updateCatalog(catalog: RoutineCatalog) {
        unresolvedDeletion = null
        routineCatalog = catalog
        routines = catalog.routines
        userRoutineIds = catalog.userRoutineIds
        personalNames = PersonalRoutineNames.from(catalog, personalNames)
        userRoutineLoadError = catalog.userRoutineLoadError
        if (routineReadFailures > 0 && catalog.userRoutineLoadError == null && !catalog.userRoutineDocumentMissing) {
            // A paused personal routine could not be matched against the examples alone.
            routineReadFailures = 0
            reloadProgress()
        }
    }

    private fun updateHomeSettings(settings: HomeSettings) {
        homeSettings = settings
        settingsStore.save(settings)
    }

    /** Debug and test fixture. A requested cursor may change only the selected run. */
    private fun setValidationSession(id: String, stepNumber: Int, destination: AppScreen): Boolean {
        if (redirectMatchingName(id) || progress.unavailable(id)) return false
        val routine = routines.find { it.id == id } ?: return false
        val step = routine.steps.getOrNull(stepNumber - 1) ?: return false
        perform {
            if (id !in progress.runs && progress.start(routineCatalog, id, UUID.randomUUID()) != StartResult.Started) {
                return@perform
            }
            val run = progress.runs.getValue(id)
            val snapshot = run.session.copy(
                currentStepId = step.id,
                statuses = routine.steps.take(stepNumber - 1).associate { it.id to StepStatus.DONE },
            )
            progress.save(routineCatalog, run, snapshot)
            completed = null
            dialog = null
            runnerId = id.takeIf { destination == AppScreen.Runner }
            screen = destination
        }
        return true
    }
}

internal sealed interface AppScreen {
    data object Home : AppScreen
    data class CorrectNames(val view: NameCorrectionState) : AppScreen
    data object ErrorLogIntroduction : AppScreen
    data object Settings : AppScreen
    data object EditingSettings : AppScreen
    data object HomeSettings : AppScreen
    data object AppearanceSettings : AppScreen
    data object UserGuide : AppScreen
    data object Feedback : AppScreen
    data object PrivacyPolicy : AppScreen
    data object ErrorLogSettings : AppScreen
    data object ManageRoutines : AppScreen
    data object ChooseRoutine : AppScreen
    data object ReorderRoutines : AppScreen
    data class CreateRoutine(
        val draft: CreateRoutineDraft = CreateRoutineDraft(),
        val returnDestination: CreateRoutineReturnDestination = CreateRoutineReturnDestination.Home,
        val routineId: String,
    ) : AppScreen {
        // An exit result for this visit only. Never infer success from a matching name
        // or a catalog re-read after leaving an unconfirmed save.
        var savedName: String? = null
    }
    data class EditRoutine(
        val routineId: String,
        val draft: CreateRoutineDraft,
    ) : AppScreen
    data object ChooseTemporary : AppScreen
    data class RoutineStart(val routineId: String, val temporary: Boolean = false) : AppScreen
    data class History(val view: RoutineHistoryState) : AppScreen
    data class SharedHistory(val view: SharedHistoryState) : AppScreen
    data class Pending(val view: PendingState) : AppScreen
    data object Runner : AppScreen
    data class Complete(val routineId: String) : AppScreen
}

internal enum class CreateRoutineReturnDestination {
    Home,
    ManageRoutines,
    CopyChooser,
}

internal data class CreateRoutineDraft(
    val title: String = "",
    val steps: List<RoutineStepContent> = listOf(RoutineStepContent("")),
    val readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.English,
) {
    init {
        require(steps.isNotEmpty()) {
            "Create routine draft must have at least one step field."
        }
    }
}

private fun RoutineStepContent.normalized(): RoutineStepContent {
    return copy(
        instruction = instruction.trim(),
        note = note?.trim(),
        image = image?.copy(
            assetId = image.assetId.trim(),
            descriptionOverride = image.descriptionOverride?.trim(),
        ),
    )
}

internal sealed interface AppDialog {
    data object Pause : AppDialog
    data class Record(val runId: UUID) : AppDialog
    data object LeaveFinish : AppDialog
    data class Reset(val run: OpenRun) : AppDialog
    data class StartFailed(val routineId: String, val token: UUID, val uncertain: Boolean, val attempt: Int) : AppDialog
    data class DeleteRoutine(
        val routineId: String,
        val failures: Int = 0,
        val unconfirmed: Boolean = false,
        val history: RoutineDeletionHistory? = null,
        val unavailable: Boolean = false,
        val changed: Boolean = false,
    ) : AppDialog {
        fun failed(unconfirmed: Boolean) = copy(failures = failures + 1, unconfirmed = unconfirmed, changed = false)
    }
}
