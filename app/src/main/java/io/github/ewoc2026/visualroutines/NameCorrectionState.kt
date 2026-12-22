package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

internal enum class NamePage { Compare, Choose, Shorten, Preview, Unconfirmed, Changed, Complete }

/** One visit to one group. Only the user's Save action crosses the storage boundary. */
internal class NameCorrectionState(
    private val app: VisualRoutinesState,
    val original: List<MatchingRoutine>,
) {
    private val editingWasOff = !app.homeSettings.allowRoutineEditing
    val editingReminder get() = editingWasOff && app.homeSettings.allowRoutineEditing
    val editable get() = app.homeSettings.allowRoutineEditing
    val busy get() = app.progressBusy
    private val current get() = (app.screen as? AppScreen.CorrectNames)?.view === this && !busy

    var page by mutableStateOf(NamePage.Compare)
        private set
    var rows by mutableStateOf(original)
        private set
    var lastSaved by mutableStateOf<MatchingRoutine?>(null)
        private set
    var editing by mutableStateOf<MatchingRoutine?>(null)
        private set
    var input by mutableStateOf(TextFieldValue())
        private set
    var problem by mutableStateOf<RoutineNameProblem?>(null)
        private set
    var saveError by mutableStateOf<NameSaveResult?>(null)
        private set
    var keeper: MatchingRoutine? = null
        private set
    var preview: RoutineNameChange? = null
        private set
    private var uncertain: RoutineNameChange? = null
    private val saved = mutableMapOf<String, String>()
    private val expanded = mutableStateMapOf<String, Boolean>()

    fun expanded(id: String) = expanded[id] == true

    fun toggleSteps(id: String) {
        expanded[id] = !expanded(id)
    }

    fun savedName(id: String) = saved[id]

    // Keep the reviewed steps available while a stale preview is replaced after a catalog reload.
    private val routines = app.routines.associateBy { it.id }
    fun steps(id: String) = routines.getValue(id).steps

    private fun fill(name: String) {
        input = TextFieldValue(name, TextRange(name.length))
        problem = null
        saveError = null
    }

    fun edit(row: MatchingRoutine) {
        if (!current || !editable || page != NamePage.Compare || editing != null || row !in rows) return
        editing = row
        fill(row.name)
    }

    fun type(value: TextFieldValue) {
        if (!current || !editable || (editing == null && page != NamePage.Shorten)) return
        if (input.text != value.text) {
            problem = null
            saveError = null
        }
        input = value
    }

    fun choose() {
        if (current && editable && page == NamePage.Compare && editing == null) page = NamePage.Choose
    }

    fun select(row: MatchingRoutine) {
        if (!current || !editable || page != NamePage.Choose || row !in rows) return
        keeper = row
        fill(row.name)
        number(null)
    }

    fun shorten() {
        if (current && editable && page == NamePage.Shorten) number(input.text)
    }

    private fun number(base: String?) {
        val keep = keeper ?: return
        when (val result = app.personalNames?.number(keep.id, base) ?: RoutineNameProblem.Stale) {
            is RoutineNameChange -> {
                preview = result
                page = NamePage.Preview
            }
            RoutineNameProblem.Stale -> page = NamePage.Changed
            is RoutineNameProblem -> {
                problem = result
                page = NamePage.Shorten
            }
        }
    }

    fun saveManual() {
        val row = editing ?: return
        if (!current || !editable || page != NamePage.Compare) return
        when (val result = app.personalNames?.rename(row.id, input.text) ?: RoutineNameProblem.Stale) {
            is RoutineNameChange -> commit(result)
            RoutineNameProblem.Stale -> page = NamePage.Changed
            is RoutineNameProblem -> problem = result
        }
    }

    fun confirm() {
        if (current && editable && page == NamePage.Preview) preview?.let(::commit)
    }

    fun retry() {
        if (current && editable && page == NamePage.Unconfirmed) uncertain?.let(::commit)
    }

    private fun commit(change: RoutineNameChange) {
        // A retry uses the original immutable proposal, even if it is already on disk.
        when (val outcome = app.saveNameCorrection(change)) {
            NameSaveResult.Saved -> {
                saved.putAll(change.replacements)
                lastSaved = editing
                uncertain = null
                rows = rows.filterNot { it.id in change.replacements }
                reset()
                // A routine released by an earlier save is outside the current transaction.
                // Do not announce a final result if its name or availability has since changed.
                val currentNames = app.routines.associate { it.id to it.name }
                if (saved.any { (id, name) -> name != currentNames[id] || app.needsName(id) }) {
                    page = NamePage.Changed
                } else if (rows.size == 1) page = NamePage.Complete
            }
            NameSaveResult.Stale -> page = NamePage.Changed
            NameSaveResult.Unconfirmed -> {
                uncertain = change
                saveError = null
                page = NamePage.Unconfirmed
            }
            else -> saveError = outcome
        }
    }

    private fun reset() {
        editing = null
        keeper = null
        preview = null
        fill("")
        page = NamePage.Compare
    }

    fun editingDisabled() {
        if (page != NamePage.Complete && page != NamePage.Changed && page != NamePage.Unconfirmed) reset()
    }

    fun back() {
        if (!current) return
        when (page) {
            NamePage.Choose, NamePage.Preview, NamePage.Shorten -> reset()
            NamePage.Compare -> if (editing != null) reset() else home()
            else -> home()
        }
    }

    fun home() {
        if (!current) return
        if (uncertain != null) app.recheckNameSave()
        app.backHome()
    }
}
