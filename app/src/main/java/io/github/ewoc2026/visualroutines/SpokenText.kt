package io.github.ewoc2026.visualroutines

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString

/** Supply the reading of a visible Text without replacing its layout, actions or heading role. */
internal fun Modifier.spokenText(reading: String) = semantics { text = AnnotatedString(reading) }

/** Only for app-owned strings. A name entered by the user may itself contain a middle dot. */
internal fun Modifier.pauseAtSeparators(label: String): Modifier =
    if (" · " in label) spokenText(label.replace(" · ", ", ")) else this

/** Map the whole style range of a guide example so a pause cannot split a bold or italic span. */
internal fun AnnotatedString.guideReading(): AnnotatedString {
    if (" · " !in text) return this
    fun offset(index: Int) = text.take(index).replace(" · ", ", ").length
    return AnnotatedString(
        text = text.replace(" · ", ", "),
        spanStyles = spanStyles.map { it.copy(start = offset(it.start), end = offset(it.end)) },
    )
}
