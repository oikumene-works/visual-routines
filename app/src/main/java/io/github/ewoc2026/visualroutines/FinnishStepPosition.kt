package io.github.ewoc2026.visualroutines

/** Spells a one-based position without relying on the speech engine's interpretation of a slash. */
internal fun finnishStepPosition(current: Int, total: Int): String {
    require(current in 1..total)
    val ordinal = stepOrdinal.spell(current).replaceFirstChar { it.uppercaseChar() }
    return "$ordinal askel ${totalElative.spell(total)}"
}

/** The editor has just named the step, so the second sentence only needs its position. */
internal fun finnishMovedPosition(current: Int, total: Int): Pair<String, String> {
    return stepOrdinal.spell(current) to totalElative.spell(total)
}

/** A Finnish voice can inflect digits before "rutiinia" as if the number were plural. */
internal fun finnishCardinal(number: Int): String {
    require(number >= 0)
    return if (number == 0) "nolla" else cardinal.spell(number)
}

// Keep the number forms available offline even on API 23, which lacks Android ICU.
private val cardinal = FinnishNumberForm(
    units = listOf("", "yksi", "kaksi", "kolme", "neljä", "viisi", "kuusi", "seitsemän", "kahdeksan", "yhdeksän"),
    ten = "kymmenen", hundred = "sata", thousand = "tuhat", million = "miljoona", billion = "miljardi",
    partitives = mapOf(
        10 to "kymmentä", 100 to "sataa", 1_000 to "tuhatta",
        1_000_000 to "miljoonaa", 1_000_000_000 to "miljardia",
    ),
)

private val stepOrdinal = FinnishNumberForm(
    units = listOf(
        "", "ensimmäinen", "toinen", "kolmas", "neljäs", "viides",
        "kuudes", "seitsemäs", "kahdeksas", "yhdeksäs",
    ),
    ten = "kymmenes", hundred = "sadas", thousand = "tuhannes", million = "miljoonas", billion = "miljardis",
    prefixOne = "yhdes", prefixTwo = "kahdes",
)

private val totalElative = FinnishNumberForm(
    units = listOf(
        "", "yhdestä", "kahdesta", "kolmesta", "neljästä", "viidestä",
        "kuudesta", "seitsemästä", "kahdeksasta", "yhdeksästä",
    ),
    ten = "kymmenestä", hundred = "sadasta", thousand = "tuhannesta", million = "miljoonasta", billion = "miljardista",
)

private class FinnishNumberForm(
    val units: List<String>,
    val ten: String,
    val hundred: String,
    val thousand: String,
    val million: String,
    val billion: String,
    val prefixOne: String = units[1],
    val prefixTwo: String = units[2],
    val partitives: Map<Int, String> = emptyMap(),
) {
    fun spell(number: Int): String = when {
        number < 10 -> units[number]
        number == 10 -> ten
        number < 20 -> prefix(number - 10) + "toista"
        number < 100 -> group(number, 10, ten)
        number < 1_000 -> group(number, 100, hundred)
        number < 1_000_000 -> group(number, 1_000, thousand)
        number < 1_000_000_000 -> group(number, 1_000_000, million)
        else -> group(number, 1_000_000_000, billion)
    }

    // The first two ordinals change before a scale word or "toista", but not at the end.
    private fun prefix(count: Int): String = when (count) {
        1 -> prefixOne
        2 -> prefixTwo
        else -> spell(count)
    }

    private fun group(number: Int, scale: Int, word: String): String {
        val count = number / scale
        val unit = if (count == 1) word else partitives[scale] ?: word
        val rest = spell(number % scale)
        // Plain cardinals use separate words from one million upwards.
        if (scale >= 1_000_000 && partitives.isNotEmpty()) {
            return "${prefix(count)} $unit $rest".trimEnd()
        }
        val multiplier = if (count == 1) "" else prefix(count)
        return multiplier + unit + rest
    }
}
