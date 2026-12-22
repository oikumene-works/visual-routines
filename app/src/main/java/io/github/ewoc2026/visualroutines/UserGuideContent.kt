package io.github.ewoc2026.visualroutines

import android.content.res.Resources
import android.graphics.Typeface
import android.text.Annotation
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.use

private enum class GuideSection(
    @get:StringRes val title: Int,
    @get:ArrayRes val topics: Int,
    @get:ArrayRes val bodies: Int,
    @get:ArrayRes val introduction: Int? = null,
) {
    Steps(R.string.guide_steps, R.array.guide_steps_topics, R.array.guide_steps_bodies),
    Resume(R.string.guide_resume, R.array.guide_resume_topics, R.array.guide_resume_bodies, R.array.guide_resume_intro),
    Troubleshooting(R.string.guide_troubleshooting, R.array.guide_troubleshooting_topics, R.array.guide_troubleshooting_bodies),
    Personal(R.string.guide_personal, R.array.guide_personal_topics, R.array.guide_personal_bodies),
    History(R.string.guide_history, R.array.guide_history_topics, R.array.guide_history_bodies),
    Preferences(R.string.guide_preferences, R.array.guide_preferences_topics, R.array.guide_preferences_bodies),
    Privacy(R.string.guide_privacy, R.array.guide_privacy_topics, R.array.guide_privacy_bodies),
}

internal sealed interface GuideRow {
    val key: String

    data class Heading(
        override val key: String,
        val title: String,
        val section: Boolean,
        val expanded: Boolean,
    ) : GuideRow

    data class Paragraph(override val key: String, val text: CharSequence) : GuideRow
}

/** Use the same keys for expansion, link destinations and lazy list items in both languages. */
internal fun Resources.guideRows(expanded: List<String>): List<GuideRow> = buildList {
    fun paragraphs(parent: String, @ArrayRes resource: Int) {
        getTextArray(resource).forEachIndexed { index, text ->
            add(GuideRow.Paragraph("$parent-p$index", text))
        }
    }

    for (section in GuideSection.entries) {
        val key = section.name.lowercase()
        add(GuideRow.Heading(key, getString(section.title), section = true, key in expanded))
        if (key !in expanded) continue

        section.introduction?.let { paragraphs(key, it) }
        obtainTypedArray(section.bodies).use { bodies ->
            getStringArray(section.topics).forEachIndexed { index, title ->
                val topic = "$key-${index + 1}"
                add(GuideRow.Heading(topic, title, section = false, topic in expanded))
                if (topic in expanded) paragraphs(topic, bodies.getResourceId(index, 0))
            }
        }
    }
}

internal fun CharSequence.guideInset() = (this as? Spanned)
    ?.getSpans(0, length, Annotation::class.java)?.firstOrNull { it.key == "inset" }?.value

/** Separate the next spoken phrase without adding a full stop to a question. */
internal fun String.guideSentence(): String = if (last() in ".?!") this else "$this."

/** Resolve the heading even when its section has not been opened yet. */
internal fun Resources.guideLinkDescription(destination: String, label: String): String {
    val section = GuideSection.entries.first { it.name.lowercase() == destination.substringBefore('-') }
    val heading = getStringArray(section.topics)[destination.substringAfter('-').toInt() - 1]
    if (label.equals(heading, ignoreCase = true)) return getString(R.string.guide_link, heading)

    return getString(
        R.string.guide_link_to_topic,
        label.replaceFirstChar { it.titlecase() }.guideSentence(),
        heading.guideSentence(),
    )
}

/** Keep emphasis on the original words. Only the separate link node owns the action. */
internal fun Resources.guideParagraphWithLink(formatted: AnnotatedString): AnnotatedString {
    val body = formatted.guideReading()
    val spoken = getString(R.string.guide_paragraph_with_link, body.text)
    val start = spoken.indexOf(body.text)
    if (start < 0) return AnnotatedString(spoken)
    return AnnotatedString(
        text = spoken,
        spanStyles = body.spanStyles.map { it.copy(start = start + it.start, end = start + it.end) },
    )
}

/** Preserve the reader-facing label, even when it differs from the destination heading. */
internal fun CharSequence.guideText(links: TextLinkStyles, follow: (String) -> Unit) = buildAnnotatedString {
    val source = this@guideText
    append(source.toString())
    if (source !is Spanned) return@buildAnnotatedString
    for (span in source.getSpans(0, source.length, Any::class.java)) {
        val start = source.getSpanStart(span)
        val end = source.getSpanEnd(span)
        when (span) {
            is StyleSpan -> when (span.style) {
                Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
            }
            is Annotation -> if (span.key == "topic") {
                addLink(LinkAnnotation.Clickable(span.value, links) { follow(span.value) }, start, end)
            }
        }
    }
}
