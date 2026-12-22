package io.github.ewoc2026.visualroutines

import java.util.Collections

/** A preview never writes. Only a confirmed change can be submitted to the repository. */
internal sealed interface NamePreview

internal sealed interface RoutineNameProblem : NamePreview {
    data object NotVisible : RoutineNameProblem
    data object Taken : RoutineNameProblem
    data class TooLong(val excess: Int) : RoutineNameProblem
    data object Stale : RoutineNameProblem
}

/** Domain rejections carry no user text and are separate from storage failures. */
internal class NameRejected(val problem: RoutineNameProblem) : IllegalArgumentException()

internal data class MatchingRoutine(val id: String, val name: String, val number: Int)

/** Snapshot of personal identities. Neither example names nor duplicate references occupy a slot. */
internal class PersonalRoutineNames private constructor(
    private val names: Map<String, String>,
    previous: PersonalRoutineNames?,
) {
    companion object {
        fun from(catalog: RoutineCatalog, previous: PersonalRoutineNames? = null): PersonalRoutineNames? {
            if (catalog.userRoutineLoadError != null) return null
            val names = catalog.routines.filter { it.id in catalog.userRoutineIds }.associate { it.id to it.name }
            if (names.keys != catalog.userRoutineIds) return null
            return PersonalRoutineNames(names, previous)
        }

        fun from(document: StoredRoutineDocument) =
            PersonalRoutineNames(document.routines.associate { it.id to it.title }, null)
    }

    private val owners = names.keys.groupBy { routineNameKey(names.getValue(it)) }

    // Keep display numbers across partial corrections without adding ordinals to permanent storage.
    private val byKey: Map<String, List<MatchingRoutine>> = owners.filterValues { it.size > 1 }.mapValues { (key, ids) ->
        val old = previous?.byKey?.get(key).orEmpty().associate { it.id to it.number }
        var last = old.values.maxOrNull() ?: 0
        ids.map { id -> MatchingRoutine(id, names.getValue(id), old[id] ?: ++last) }
    }

    val groups = byKey.values.toList()

    private val matches = groups.flatten().associateBy { it.id }

    fun match(id: String): MatchingRoutine? = matches[id]

    fun group(id: String) = matches[id]?.let { byKey[routineNameKey(it.name)] }

    /** Exact legacy spelling may remain on a step edit. Changed names must meet today's rules. */
    fun problem(id: String?, title: String): RoutineNameProblem? {
        val trimmed = title.trim()
        if (owners[routineNameKey(trimmed)]?.any { it != id } == true) return RoutineNameProblem.Taken
        if (id != null && names[id] == title) return null
        return nameContentProblem(trimmed)
    }

    /** Reserve space for each localized suffix before checking the actual proposed name. */
    fun suggestCopyName(source: String, copyLabel: String): String {
        val base = source.trim()
        var number = 1
        while (true) {
            val suffix = if (number == 1) " ($copyLabel)" else " ($copyLabel $number)"
            val prefix = routineNamePrefix(base, ROUTINE_NAME_LIMIT - routineNameLength(suffix))
            val candidate = prefix.trimEnd() + suffix
            if (routineNameKey(candidate) !in owners) return candidate
            number++
        }
    }

    /** A single correction must actually release this routine from its group. */
    fun rename(id: String, title: String): NamePreview {
        val group = group(id) ?: return RoutineNameProblem.Stale
        problem(id, title)?.let { return it }
        return RoutineNameChange(group, mapOf(id to title.trim()))
    }

    /** Reserve each displayed number first. Collisions use free numbers beyond this group's range. */
    fun number(keepId: String, commonBase: String? = null): NamePreview {
        val group = group(keepId) ?: return RoutineNameProblem.Stale
        val used = owners.keys.toMutableSet()
        val replacements = linkedMapOf<String, String>()
        var next = group.maxOf { it.number } + 1
        var excess = 0
        for (row in group) {
            if (row.id == keepId) continue
            val base = (commonBase ?: row.name).trim()
            if (!hasVisibleName(base)) return RoutineNameProblem.NotVisible
            var candidate = "$base (${row.number})"
            while (!used.add(routineNameKey(candidate))) {
                candidate = "$base (${next++})"
            }
            excess = maxOf(excess, routineNameLength(candidate) - ROUTINE_NAME_LIMIT)
            replacements[row.id] = candidate
        }
        if (excess > 0) return RoutineNameProblem.TooLong(excess)
        return RoutineNameChange(group, replacements)
    }
}

private fun nameContentProblem(title: String): RoutineNameProblem? {
    if (!hasVisibleName(title)) return RoutineNameProblem.NotVisible
    val excess = routineNameLength(title) - ROUTINE_NAME_LIMIT
    return if (excess > 0) RoutineNameProblem.TooLong(excess) else null
}

/** Keep the exact preview, including the keeper. Never reassign a number during a save or retry. */
internal class RoutineNameChange(
    group: List<MatchingRoutine>,
    replacements: Map<String, String>,
) : NamePreview {
    val group: List<MatchingRoutine> = Collections.unmodifiableList(group.toList())
    val replacements: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(replacements))
    private val original = this.group.associate { it.id to it.name }
    private val expected = original + this.replacements
    private val reserved: Set<String>

    init {
        require(group.size >= 2)
        val key = routineNameKey(group.first().name)
        require(original.size == group.size && original.values.all { routineNameKey(it) == key })
        require(replacements.size in 1 until group.size && original.keys.containsAll(replacements.keys))
        require(replacements.values.all { nameContentProblem(it) == null && it == it.trim() })
        reserved = replacements.values.mapTo(mutableSetOf(key), ::routineNameKey)
        require(reserved.size == replacements.size + 1)
    }

    /** A later edit to an unrelated routine must survive. A different group or a taken target is stale. */
    private fun matches(document: StoredRoutineDocument, titles: Map<String, String>): Boolean {
        var found = 0
        for (routine in document.routines) {
            val name = titles[routine.id]
            if (name != null) {
                if (name != routine.title) return false
                found++
            } else if (routineNameKey(routine.title) in reserved) return false
        }
        return found == titles.size
    }

    fun isSaved(document: StoredRoutineDocument) = matches(document, expected)

    /** Runs under the routine store's read-modify-write lock. Never rebuild steps from a preview. */
    fun applyTo(document: StoredRoutineDocument): StoredRoutineDocument {
        if (isSaved(document)) return document
        if (!matches(document, original)) throw NameRejected(RoutineNameProblem.Stale)
        return document.copy(routines = document.routines.map { routine ->
            replacements[routine.id]?.let { routine.copy(title = it) } ?: routine
        })
    }
}
