package io.github.ewoc2026.visualroutines

import io.github.ewoc2026.visualroutines.RoutineNameUnicodeData as Unicode
import java.text.Normalizer

internal const val ROUTINE_NAME_LIMIT = 60

private fun Char.isNameSpace() = isWhitespace() || this == '\u0085'

/** Only the comparison key loses internal spacing, case and zero-width spaces. */
internal fun routineNameKey(text: String): String {
    val cleaned = StringBuilder()
    var space = false
    var index = 0
    while (index < text.length) {
        val char = text[index]
        val cp = text.codePointAt(index)
        index += Character.charCount(cp)
        if (char == '\u200b') continue
        if (char.isNameSpace()) {
            space = cleaned.isNotEmpty()
            continue
        }
        if (space) cleaned.append(' ')
        space = false
        Unicode.appendCanonical(cleaned, cp)
    }

    // Order combining marks before folding. For example, Greek U+0345 becomes a base letter
    // when folded, so sorting afterwards could distinguish two spellings of the same name.
    val decomposed = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
    val folded = StringBuilder()
    val marks = mutableListOf<Int>()
    fun flushMarks() {
        // The platform may not yet know the combining class of a newly assigned mark.
        if (marks.size > 1) marks.sortBy(Unicode::combiningClass)
        for (mark in marks) Unicode.appendFolded(folded, mark)
        marks.clear()
    }
    index = 0
    while (index < decomposed.length) {
        val cp = decomposed.codePointAt(index)
        index += Character.charCount(cp)
        if (Unicode.combiningClass(cp) != 0) {
            marks.add(cp)
        } else {
            if (marks.isNotEmpty()) flushMarks()
            Unicode.appendFolded(folded, cp)
        }
    }
    flushMarks()
    return Normalizer.normalize(folded, Normalizer.Form.NFC)
}

/** A format character, isolated accent, blank or malformed surrogate cannot supply a name. */
internal fun hasVisibleName(text: String): Boolean {
    var visible = false
    var index = 0
    while (index < text.length) {
        val cp = text.codePointAt(index)
        if (cp in 0xd800..0xdfff) return false
        if (!text[index].isNameSpace() && Unicode.properties(cp) and Unicode.BASE != 0) visible = true
        index += Character.charCount(cp)
    }
    return visible
}

private const val LV = 16
private const val LVT = 17

/** Count the same user-perceived characters that may be kept in a copy suggestion. */
internal fun routineNameLength(text: String): Int {
    var count = 0
    forEachNameGrapheme(text) { count++ }
    return count
}

/** Only generated suggestions may shorten the source portion. Never cut inside a grapheme. */
internal fun routineNamePrefix(text: String, limit: Int): String {
    require(limit >= 0)
    var count = 0
    forEachNameGrapheme(text) { start ->
        if (count++ == limit) return text.substring(0, start)
    }
    return text
}

/** Visit extended grapheme starts (Unicode 17, UAX #29 §3.1.1) even on older Android releases. */
private inline fun forEachNameGrapheme(text: String, visit: (Int) -> Unit) {
    var previous = -1
    var regionalIndicators = 0
    var afterPictograph = false
    var emojiJoin = false
    var consonant = false
    var linked = false
    var index = 0
    while (index < text.length) {
        val start = index
        val cp = text.codePointAt(index)
        index += Character.charCount(cp)
        val current = when {
            cp !in 0xac00..0xd7a3 -> Unicode.properties(cp) and 15
            (cp - 0xac00) % 28 == 0 -> LV
            else -> LVT
        }
        val extend = current == Unicode.EXTEND || current == Unicode.LINKER || current == Unicode.ZWNJ
        val joins = when {
            previous == -1 -> false
            previous == Unicode.CR && current == Unicode.LF -> true
            previous in Unicode.CR..Unicode.CONTROL || current in Unicode.CR..Unicode.CONTROL -> false
            previous == Unicode.L && (current == Unicode.L || current == Unicode.V || current == LV || current == LVT) -> true
            (previous == LV || previous == Unicode.V) && (current == Unicode.V || current == Unicode.T) -> true
            (previous == LVT || previous == Unicode.T) && current == Unicode.T -> true
            extend || current == Unicode.ZWJ || current == Unicode.SPACINGMARK || previous == Unicode.PREPEND -> true
            linked && current == Unicode.CONSONANT -> true
            emojiJoin && current == Unicode.PICTOGRAPH -> true
            else -> current == Unicode.REGIONAL_INDICATOR && regionalIndicators % 2 == 1
        }
        if (!joins) visit(start)

        // GB9c, GB11 and GB12/13 need more context than the adjacent code points.
        when (current) {
            Unicode.LINKER -> linked = consonant
            Unicode.EXTEND, Unicode.ZWJ -> Unit
            else -> {
                consonant = current == Unicode.CONSONANT
                linked = false
            }
        }
        emojiJoin = afterPictograph && current == Unicode.ZWJ
        if (!extend) afterPictograph = current == Unicode.PICTOGRAPH
        regionalIndicators = if (current == Unicode.REGIONAL_INDICATOR) regionalIndicators + 1 else 0
        previous = current
    }
}
