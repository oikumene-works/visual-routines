package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

internal data class StepPositionText(val visible: String, val spoken: String)

/** Home and the runner use the interface language even when the saved run uses another language. */
@Composable
internal fun stepPositionText(current: Int, total: Int): StepPositionText {
    val visible = stringResource(R.string.step_position, current, total)
    val spoken = if (stringResource(R.string.interface_language_tag) == RoutineReadingLanguage.Finnish.languageTag) {
        finnishStepPosition(current, total)
    } else visible
    return StepPositionText(visible, spoken)
}

/** Let each translation place the two numbers. Spell them only where the spoken form needs it. */
internal fun movedStepNumbers(languageTag: String, current: Int, total: Int): Pair<String, String> {
    require(current in 1..total)
    return when (languageTag) {
        RoutineReadingLanguage.Finnish.languageTag -> finnishMovedPosition(current, total)
        RoutineReadingLanguage.English.languageTag -> englishMovedPosition(current, total)
        else -> current.toString() to total.toString()
    }
}
