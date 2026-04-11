package com.example.sdui.accessibility

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import com.example.sdui.models.ButtonProps
import com.example.sdui.models.ImageProps
import com.example.sdui.models.ProgressBarProps
import com.example.sdui.models.TextProps
import com.example.sdui.models.UIComponent
import com.example.sdui.parser.SDUIParser

// ─────────────────────────────────────────────
// ACCESSIBILITY SEMANTICS EXTENSION
// ─────────────────────────────────────────────

/**
 * Attaches appropriate accessibility semantics to a UIComponent modifier.
 *
 * Design principle: The schema drives both visual rendering AND accessibility.
 * The server encodes intent (this is a heading, this is an image with alt text,
 * this progress bar represents video completion) — the client maps intent to
 * the appropriate semantic annotation.
 *
 * TalkBack / AccessibilityService reads:
 * - Headings: announced with "Heading" prefix, enables heading navigation
 * - Images: content_desc read aloud; decorative images get invisibleToUser()
 * - Buttons: role=Button, label from props.label
 * - Progress bars: "73 percent complete" state description
 * - Live regions: refreshed content announced automatically
 */
fun Modifier.sduiSemantics(component: UIComponent): Modifier {
    return semantics(mergeDescendants = shouldMergeDescendants(component.type)) {
        // Always set a test tag for Espresso/Compose test selectors
        testTag = component.id

        when (component.type) {
            "text" -> applyTextSemantics(component)
            "image" -> applyImageSemantics(component)
            "button" -> applyButtonSemantics(component)
            "progress_bar" -> applyProgressSemantics(component)
            "banner" -> applyBannerSemantics(component)
            "section" -> applySectionSemantics(component)
            "card" -> {
                role = Role.Button // cards are tappable
                contentDescription = buildCardDescription(component)
            }
        }
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.applyTextSemantics(
    component: UIComponent,
) {
    val props = SDUIParser.decodeProps<TextProps>(component.props) ?: return
    contentDescription = props.content
    when (props.textStyle) {
        "heading1", "heading2", "heading3" -> heading()
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.applyImageSemantics(
    component: UIComponent,
) {
    val props = SDUIParser.decodeProps<ImageProps>(component.props) ?: return
    if (props.contentDesc.isBlank()) {
        // Decorative image — hide from accessibility tree
        // In Compose: use Modifier.semantics { invisibleToUser() }
        // (simplified here as empty description)
        contentDescription = ""
    } else {
        contentDescription = props.contentDesc
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.applyButtonSemantics(
    component: UIComponent,
) {
    val props = SDUIParser.decodeProps<ButtonProps>(component.props) ?: return
    role = Role.Button
    contentDescription = if (props.loading) "${props.label}, loading" else props.label
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.applyProgressSemantics(
    component: UIComponent,
) {
    val props = SDUIParser.decodeProps<ProgressBarProps>(component.props) ?: return
    val percent = if (props.max > 0) (props.progress * 100) / props.max else 0
    contentDescription = "Progress"
    stateDescription = "$percent percent complete"
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.applyBannerSemantics(
    component: UIComponent,
) {
    // Hero banner — announce as a landmark region
    contentDescription = "Featured content"
    // Live region: if the banner auto-rotates, announce changes
    liveRegion = LiveRegionMode.Polite
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.applySectionSemantics(
    component: UIComponent,
) {
    val title = component.props?.get("title")?.toString()?.trim('"')
    if (!title.isNullOrBlank()) {
        contentDescription = title
        heading()
    }
}

private fun buildCardDescription(component: UIComponent): String {
    // Aggregate text content from children for a cohesive card description
    val parts = mutableListOf<String>()
    fun walk(comp: UIComponent) {
        if (comp.type == "text") {
            val props = SDUIParser.decodeProps<TextProps>(comp.props)
            if (!props?.content.isNullOrBlank()) {
                parts.add(props!!.content)
            }
        }
        comp.children.forEach(::walk)
    }
    walk(component)
    return parts.joinToString(", ")
}

// Cards and buttons merge descendants (TalkBack reads them as one unit)
// Lists do NOT merge (TalkBack navigates item by item)
private fun shouldMergeDescendants(type: String): Boolean = when (type) {
    "card", "button", "banner" -> true
    "horizontal_carousel", "vertical_list", "grid" -> false
    else -> false
}

// ─────────────────────────────────────────────
// REDUCED MOTION SUPPORT
// ─────────────────────────────────────────────

/**
 * Checks Android's "Reduce Motion" accessibility setting.
 * Used by the shimmer animation and banner auto-scroll to opt out when set.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember {
        val animatorScale = android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f,
        )
        animatorScale == 0.0f
    }
}

// ─────────────────────────────────────────────
// LARGE TEXT SUPPORT
// ─────────────────────────────────────────────

/**
 * Scales text sizes in TextProps to respect system font size.
 * Compose's SP unit already does this automatically — this is for
 * SDUI-specified text sizes that might be in DP.
 *
 * The server sends logical text styles ("heading1", "body") not raw sizes.
 * The client maps styles to SP — which inherits system font scale.
 * This is the correct approach: server never sends "18dp text".
 */
@Composable
fun accessibleTextStyle(textStyle: String): androidx.compose.ui.text.TextStyle {
    val typography = androidx.compose.material3.MaterialTheme.typography
    // SP-based typography automatically scales with system font size
    return when (textStyle) {
        "heading1" -> typography.headlineLarge
        "heading2" -> typography.headlineMedium
        "heading3" -> typography.headlineSmall
        "body" -> typography.bodyMedium
        "caption" -> typography.bodySmall
        "label" -> typography.labelMedium
        "overline" -> typography.labelSmall
        else -> typography.bodyMedium
    }
}

// ─────────────────────────────────────────────
// FOCUS MANAGEMENT
// ─────────────────────────────────────────────

/**
 * When the screen refreshes (SWR delivers fresh content), move accessibility
 * focus back to the top of the screen so TalkBack users know content changed.
 *
 * Usage: call requestFocus(coroutineScope) from the ViewModel after a successful refresh.
 */
@Composable
fun rememberScreenFocusRequester(): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { requester.requestFocus() }
    }
    return requester
}
