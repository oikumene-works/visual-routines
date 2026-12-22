package io.github.ewoc2026.visualroutines

/** Use the same offline wording on API 23 and newer versions, independent of the TTS engine. */
internal fun englishMovedPosition(current: Int, total: Int): Pair<String, String> {
    return englishNumber(current, ordinal = true) to englishNumber(total)
}

private val cardinals = listOf(
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
    "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
)
private val ordinals = listOf(
    "zeroth", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
    "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth",
)
private val tens = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
private val scales = listOf(1_000_000_000 to "billion", 1_000_000 to "million", 1_000 to "thousand", 100 to "hundred")

// Only the last component takes the ordinal form, including an exact multiple of a scale.
private fun englishNumber(number: Int, ordinal: Boolean = false): String {
    if (number < 20) return (if (ordinal) ordinals else cardinals)[number]
    if (number < 100) {
        val decade = tens[number / 10]
        return when {
            number % 10 != 0 -> "$decade-${englishNumber(number % 10, ordinal)}"
            ordinal -> decade.dropLast(1) + "ieth"
            else -> decade
        }
    }
    val (scale, word) = scales.first { number >= it.first }
    val prefix = "${englishNumber(number / scale)} $word"
    return when {
        number % scale != 0 -> "$prefix ${englishNumber(number % scale, ordinal)}"
        ordinal -> prefix + "th"
        else -> prefix
    }
}
