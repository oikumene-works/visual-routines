package io.github.ewoc2026.visualroutines

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.core.view.descendants
import java.io.Closeable
import kotlinx.coroutines.flow.first

/** The current Home request identifies one node even when several runs resolve together. */
private val HomeFocusTarget = SemanticsPropertyKey<HomeReveal>("HomeFocusTarget")

internal fun Modifier.homeFocusTarget(request: HomeReveal?, description: AnnotatedString, isHeading: Boolean = false) =
    clearAndSetSemantics {
        if (request != null) this[HomeFocusTarget] = request
        // Android content descriptions in Compose cannot carry a language span.
        if (description.spanStyles.isEmpty()) contentDescription = description.text else text = description
        if (isHeading) heading()
    }

internal enum class SettingsFocusTarget { Title, Home, Appearance, UserGuide, Privacy, ErrorLog, Feedback, Language }

private val SettingsRow = SemanticsPropertyKey<SettingsFocusTarget>("SettingsRow")

/** Mark the button itself. Its translated labels remain available to the screen reader. */
internal fun Modifier.settingsFocusTarget(target: SettingsFocusTarget) =
    semantics { this[SettingsRow] = target }

internal fun View.touchExplorationEnabled() =
    context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

/** Speak the result of a step or month change without moving the reader off the control. */
@Suppress("DEPRECATION")
internal fun View.announceAccessibilityMessage(message: CharSequence) {
    announceForAccessibility(message)
}

/**
 * Compare the reader's position before and after a delayed return. The starting control
 * can disappear during layout. A different focused control takes precedence over our
 * request, even if the keyboard still belongs to the original field.
 */
internal class ReaderReturn(private val host: View) : Closeable {
    private val initial = host.readerNode()
    private val native = host.focusedChildView()

    val hasTarget get() = initial != null || native != null

    @Suppress("DEPRECATION")
    fun stillCurrent(): Boolean {
        val child = host.focusedChildView()
        if (child != null && child !== native) return false
        val now = host.readerNode() ?: return true
        return try {
            now == initial
        } finally {
            now.recycle()
        }
    }

    @Suppress("DEPRECATION")
    override fun close() {
        initial?.recycle()
    }
}

private fun View.readerNode() = if (touchExplorationEnabled()) {
    accessibilityNodeProvider?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
} else null

// Embedded Android buttons own their accessibility focus outside the virtual Compose tree.
private fun View.focusedChildView() = if (this is ViewGroup && touchExplorationEnabled()) {
    descendants.firstOrNull { it.isAccessibilityFocused }
} else null

internal fun View.focusHomeTarget(request: HomeReveal, description: String) = focusVisibleNode(
    matches = { it.getOrNull(HomeFocusTarget) === request },
    accepts = { (it.contentDescription ?: it.text)?.toString() == description },
)

internal fun View.focusSettingsRow(target: SettingsFocusTarget) = focusVisibleNode(
    // A Compose button with several labels can be exposed as an Android View.
    matches = {
        it.getOrNull(SettingsRow) == target && if (target == SettingsFocusTarget.Title) {
            SemanticsProperties.Heading in it
        } else it.getOrNull(SemanticsProperties.Role) == Role.Button
    },
    accepts = { it.isEnabled && it.isClickable },
)

/** A rejected Save needs the actual input field, not the label or the visible error below it. */
internal fun View.focusRejectedName(message: String) = focusVisibleNode(
    matches = { it.getOrNull(SemanticsProperties.Error) == message && SemanticsActions.SetText in it },
    accepts = { it.isEditable && it.isFocused && it.isContentInvalid && it.error?.toString() == message },
)

/** Target the full image notice, including the recovery paragraph, after the chooser returns. */
internal fun View.focusImageFailure(message: String) = focusVisibleNode(
    matches = { it.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == message },
    accepts = { it.text?.toString() == message },
)

/** Request only the editable node that has already accepted input focus. */
internal fun View.focusWritingField() = focusVisibleNode(
    matches = { it.getOrNull(SemanticsProperties.Focused) == true && SemanticsActions.SetText in it },
    accepts = { it.isEditable && it.isFocused },
)

private class LastPage<T>(var page: T? = null)

/** Keep the immediate origin for this visit only. Recomposition and rotation are not Back actions. */
@Composable
internal fun <T> previousPage(page: T): T? {
    val last = remember { LastPage<T>() }
    val origin = remember(page) { last.page }
    SideEffect { last.page = page }
    return origin
}

/** Keep the return request outside a lazy list. Recycling a row must not refocus it. */
internal class ReturningRow<T>(private val id: T?) {
    private var used = false

    @Composable
    fun matches(rowId: T): Boolean {
        if (rowId != id) return false
        val firstAppearance = remember(this) { !used }
        SideEffect { used = true }
        return firstAppearance
    }
}

private val EntryTarget = SemanticsPropertyKey<Any>("EntryTarget")

/** One request when the intended control appears. Leave subsequent navigation to the reader. */
@Composable
internal fun Modifier.readerOnEntry(requested: Boolean): Modifier {
    if (!requested) return this
    val token = remember { Any() }
    val requester = remember { BringIntoViewRequester() }
    val view = LocalView.current
    val window = LocalWindowInfo.current
    LaunchedEffect(token) {
        if (!view.touchExplorationEnabled()) return@LaunchedEffect
        ReaderReturn(view).use { request ->
            snapshotFlow { window.isWindowFocused }.first { it }
            withFrameNanos { }
            if (!request.stillCurrent()) return@use
            requester.bringIntoView()
            withFrameNanos { }
            if (request.stillCurrent()) view.focusVisibleNode(
                matches = { it.getOrNull(EntryTarget) === token },
                accepts = { it.isClickable || it.isEditable || !it.text.isNullOrEmpty() || !it.contentDescription.isNullOrEmpty() },
            )
        }
    }
    return bringIntoViewRequester(requester).semantics { this[EntryTarget] = token }
}

private val GuideRowKey = SemanticsPropertyKey<String>("GuideRowKey")

internal fun Modifier.guideFocusTarget(key: String) = semantics { this[GuideRowKey] = key }

internal fun View.focusGuideRow(key: String) = focusVisibleNode(
    matches = { it.getOrNull(GuideRowKey) == key },
    accepts = { it.isEnabled && (it.isClickable || !it.text.isNullOrEmpty()) },
)

/** A reader can move through several paragraphs without scrolling the list. */
internal fun View.focusedGuideParagraph(): String? {
    if (!touchExplorationEnabled()) return null
    val owner = (this as? RootForTest)?.semanticsOwner ?: return null
    return owner.getAllSemanticsNodes(mergingEnabled = false).firstNotNullOfOrNull { node ->
        node.config.getOrNull(GuideRowKey)?.takeIf { "-p" in it && hasReaderFocus(node.id) }
    }
}

/** Only an activation on the reader's current heading needs a separate opening announcement. */
internal fun View.focusedGuideTopicId(topic: String): Int? {
    if (!touchExplorationEnabled()) return null
    return virtualNodeId { it.getOrNull(GuideRowKey) == topic }?.takeIf(::hasReaderFocus)
}

/** Match the heading itself so an instruction or control with the same words stays distinct. */
internal fun View.hasReaderFocusOnHeading(title: String): Boolean {
    val id = virtualNodeId {
        SemanticsProperties.Heading in it &&
            it.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == title
    } ?: return false
    return hasReaderFocus(id)
}

/** Recheck just the opening button, without holding an Android node across frames. */
internal fun View.hasReaderFocus(id: Int): Boolean {
    val info = accessibilityNodeProvider?.createAccessibilityNodeInfo(id) ?: return false
    try {
        return info.isVisibleToUser && info.isAccessibilityFocused
    } finally {
        @Suppress("DEPRECATION")
        info.recycle()
    }
}

private fun View.virtualNodeId(matches: (SemanticsConfiguration) -> Boolean): Int? {
    // Non-root Compose semantics IDs currently map to Android virtual views.
    // Callers verify the Android node before acting on that mapping.
    val owner = (this as? RootForTest)?.semanticsOwner ?: return null
    return owner.getAllSemanticsNodes(mergingEnabled = false)
        .singleOrNull { matches(it.config) }?.id
}

/** A single accessibility action on a unique visible target, independent of keyboard focus. */
private fun View.focusVisibleNode(
    matches: (SemanticsConfiguration) -> Boolean,
    accepts: (AccessibilityNodeInfo) -> Boolean,
) {
    if (!hasWindowFocus() || !touchExplorationEnabled()) return
    val id = virtualNodeId(matches) ?: return
    val provider = accessibilityNodeProvider ?: return
    val info = provider.createAccessibilityNodeInfo(id) ?: return
    try {
        if (info.isVisibleToUser && !info.isAccessibilityFocused && accepts(info)) {
            provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    } finally {
        @Suppress("DEPRECATION")
        info.recycle()
    }
}
