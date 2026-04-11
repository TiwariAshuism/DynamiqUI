package com.example.sdui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sdui.designsystem.LocalResolvedTokens
import com.example.sdui.models.ButtonProps
import com.example.sdui.models.UIComponent
import com.example.sdui.parser.SDUIParser

// ─────────────────────────────────────────────
// TOKEN-DRIVEN BUTTON
// ─────────────────────────────────────────────

/**
 * ThemedButton reads all visual properties from the server-sent design tokens:
 *   - Background, foreground, border color per variant
 *   - Height, horizontal padding
 *   - Corner radius (can be pill-shaped if server sends radius=999)
 *   - Typography style (font size, weight from "label" token)
 *   - Disabled alpha
 *
 * The variant (primary/secondary/ghost/text) still comes from component props,
 * but the visual meaning of each variant is entirely server-controlled.
 */
@Composable
fun ThemedButton(
    component: UIComponent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalResolvedTokens.current
    val props = SDUIParser.decodeProps<ButtonProps>(component.props) ?: return
    val shape = RoundedCornerShape(tokens.buttonRadius)
    val textStyle = tokens.textStyles[tokens.textStyles.keys.find { it == "label" }]
        ?: MaterialTheme.typography.labelMedium

    when (props.variant) {
        "primary" -> {
            Box(
                modifier = modifier
                    .height(tokens.buttonHeight)
                    .clip(shape)
                    .background(if (props.loading) tokens.buttonPrimaryBg.copy(alpha = 0.7f) else tokens.buttonPrimaryBg)
                    .clickable(
                        enabled = !props.loading,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                    .padding(horizontal = tokens.buttonPaddingH)
                    .semantics { role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                if (props.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = tokens.buttonPrimaryFg,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = if (tokens.textStyles["overline"]?.let { true } == true &&
                            props.label == props.label.uppercase()) props.label.uppercase()
                        else props.label,
                        style = textStyle,
                        color = tokens.buttonPrimaryFg,
                    )
                }
            }
        }

        "secondary" -> {
            Box(
                modifier = modifier
                    .height(tokens.buttonHeight)
                    .clip(shape)
                    .background(tokens.buttonSecondaryBg)
                    .border(BorderStroke(1.dp, tokens.buttonSecondaryBorder), shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                    .padding(horizontal = tokens.buttonPaddingH)
                    .semantics { role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = props.label, style = textStyle, color = tokens.buttonSecondaryFg)
            }
        }

        "ghost" -> {
            Box(
                modifier = modifier
                    .height(tokens.buttonHeight)
                    .clip(shape)
                    .background(tokens.chipBackground) // subtle surface
                    .clickable(onClick = onClick)
                    .padding(horizontal = tokens.buttonPaddingH)
                    .semantics { role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = props.label, style = textStyle, color = tokens.buttonGhostFg)
            }
        }

        "text" -> {
            TextButton(
                onClick = onClick,
                modifier = modifier.height(tokens.buttonHeight),
                contentPadding = PaddingValues(horizontal = tokens.buttonPaddingH),
            ) {
                Text(text = props.label, style = textStyle, color = tokens.buttonTextFg)
            }
        }
    }
}

// ─────────────────────────────────────────────
// TOKEN-DRIVEN CARD
// ─────────────────────────────────────────────

/**
 * ThemedCard reads elevation, background, radius, and padding from tokens.
 * Portrait vs landscape layout is controlled by the card's content_type prop —
 * but the pixel dimensions come from tokens.cardPortraitWidth / cardLandscapeWidth.
 */
@Composable
fun ThemedCard(
    component: UIComponent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalResolvedTokens.current
    val props = SDUIParser.decodeProps<com.example.sdui.models.CardProps>(component.props)
    val contentType = props?.contentType ?: "portrait"
    val shape = RoundedCornerShape(tokens.cardRadius)

    val cardWidth = when (contentType) {
        "portrait" -> tokens.cardPortraitWidth
        "landscape" -> tokens.cardLandscapeWidth
        "square" -> tokens.cardPortraitWidth
        else -> tokens.cardPortraitWidth
    }

    Card(
        modifier = modifier
            .width(cardWidth)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = tokens.cardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = tokens.cardElevation),
        content = {
            Column(
                modifier = Modifier.padding(
                    horizontal = tokens.cardPaddingH,
                    vertical = tokens.cardPaddingV,
                ),
                content = content,
            )
        },
    )
}

// ─────────────────────────────────────────────
// TOKEN-DRIVEN TEXT
// ─────────────────────────────────────────────

/**
 * ThemedText resolves the style key ("heading1", "body", "caption"…)
 * from the server's typography token map, not from hardcoded Compose styles.
 */
@Composable
fun ThemedText(
    text: String,
    styleKey: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    val tokens = LocalResolvedTokens.current
    val resolvedStyle = tokens.textStyles[styleKey] ?: MaterialTheme.typography.bodyMedium
    val resolvedColor = if (color != Color.Unspecified) color else when (styleKey) {
        "heading1", "heading2", "heading3", "body", "bodySmall" -> tokens.onSurface
        "caption", "overline" -> tokens.onSurfaceMuted
        "label" -> tokens.primary
        else -> tokens.onSurface
    }

    Text(
        text = text,
        style = resolvedStyle,
        color = resolvedColor,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier,
    )
}

// ─────────────────────────────────────────────
// TOKEN-DRIVEN BADGE
// ─────────────────────────────────────────────

@Composable
fun ThemedBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalResolvedTokens.current
    val badgeStyle = tokens.textStyles["badge"] ?: MaterialTheme.typography.labelSmall
    val shape = RoundedCornerShape(tokens.radiusBadge)

    Box(
        modifier = modifier
            .background(tokens.badgeBackground, shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text.uppercase(), style = badgeStyle, color = tokens.badgeForeground)
    }
}

// ─────────────────────────────────────────────
// TOKEN-DRIVEN CHIP
// ─────────────────────────────────────────────

@Composable
fun ThemedChip(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalResolvedTokens.current
    val shape = RoundedCornerShape(tokens.chipRadius)
    val bg = if (selected) tokens.chipSelectedBackground else tokens.chipBackground
    val fg = if (selected) tokens.chipSelectedForeground else tokens.chipForeground
    val chipStyle = tokens.textStyles["caption"] ?: MaterialTheme.typography.bodySmall

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                BorderStroke(1.dp, if (selected) Color.Transparent else tokens.chipBorder),
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = tokens.chipPaddingH, vertical = 6.dp)
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = chipStyle, color = fg)
    }
}

// ─────────────────────────────────────────────
// TOKEN-DRIVEN DIVIDER
// ─────────────────────────────────────────────

@Composable
fun ThemedDivider(modifier: Modifier = Modifier) {
    val tokens = LocalResolvedTokens.current
    HorizontalDivider(
        modifier = modifier,
        thickness = tokens.dividerThickness,
        color = tokens.dividerColor,
    )
}

// ─────────────────────────────────────────────
// TOKEN-DRIVEN SHIMMER (loading placeholder)
// ─────────────────────────────────────────────

@Composable
fun ThemedShimmer(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(LocalResolvedTokens.current.radiusMd),
) {
    val tokens = LocalResolvedTokens.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(tokens.shimmer),
    )
}
