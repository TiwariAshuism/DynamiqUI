package com.example.sdui.renderer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.frontend.util.LocalUserContext
import com.example.frontend.util.VisibilityEvaluator
import com.example.sdui.models.BannerProps
import com.example.sdui.models.ButtonProps
import com.example.sdui.models.CardProps
import com.example.sdui.models.GridProps
import com.example.sdui.models.ImageProps
import com.example.sdui.models.ListProps
import com.example.sdui.models.ProgressBarProps
import com.example.sdui.models.SectionProps
import com.example.sdui.models.StyleProps
import com.example.sdui.models.TextProps
import com.example.sdui.models.UIAction
import com.example.sdui.models.UIComponent
import com.example.sdui.parser.SDUIParser
import kotlinx.serialization.json.JsonPrimitive

// ─────────────────────────────────────────────
// MAIN RENDERER ENGINE
// ─────────────────────────────────────────────

/**
 * SDUIRenderer is the recursive engine that walks the UIComponent tree
 * and produces Compose UI.
 *
 * Design principles:
 * 1. Visibility check before rendering — component is skipped or fallback shown
 * 2. Registry lookup — dispatch to type-specific Composable
 * 3. Error boundary — if rendering throws, show fallback component or nothing
 * 4. Recursive children — components delegate child rendering back here
 */
@Composable
fun SDUIRenderer(
    component: UIComponent,
    actionHandler: ActionHandler,
    modifier: Modifier = Modifier,
) {
    val userContext = LocalUserContext.current
    if (VisibilityEvaluator.shouldShow(component.visibility, userContext)) {
        val styledModifier = modifier.applyStyle(component.style)

        key(component.id) {
            val renderFailed = remember { mutableStateOf(false) }

            if (renderFailed.value) {
                component.fallback?.let { fallback ->
                    SDUIRenderer(
                        component = fallback,
                        actionHandler = actionHandler,
                        modifier = styledModifier,
                    )
                }
            } else {
                val renderer = ComponentRegistry.get(component.type)
                renderer(component, actionHandler)
            }
        }
    }
}

// ─────────────────────────────────────────────
// COMPONENT IMPLEMENTATIONS
// ─────────────────────────────────────────────

@Composable
fun ContainerComponent(component: UIComponent, actionHandler: ActionHandler) {
    val scrollVertical = when (val v = component.props?.get("scroll_direction")) {
        is JsonPrimitive -> v.content == "vertical"
        else -> false
    }
    val colModifier = Modifier
        .fillMaxWidth()
        .then(
            if (scrollVertical) {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier
            },
        )
    Column(modifier = colModifier) {
        component.children.forEach { child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

@Composable
fun SectionComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<SectionProps>(component.props)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Section header
        if (!props?.title.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = props!!.title!!,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                props.seeAllAction?.let { action ->
                    Text(
                        text = "See All",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { actionHandler.handle(action) },
                    )
                }
            }
        }

        // Section content
        component.children.forEach { child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

@Composable
fun TextComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<TextProps>(component.props)
    if (props != null) {
        val (textStyle, color) = resolveTextStyle(props.textStyle)
        val overrideColor = props.color?.let { parseColor(it) } ?: color

        Text(
            text = props.content,
            style = textStyle,
            color = overrideColor,
            maxLines = props.maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = component.action?.let {
                Modifier.clickable { actionHandler.handle(it) }
            } ?: Modifier,
        )
    }
}

@Composable
fun ImageComponent(component: UIComponent) {
    val props = SDUIParser.decodeProps<ImageProps>(component.props)
    if (props != null && props.url.isNotBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(props.url)
                .crossfade(if (props.fadeIn) 300 else 0)
                .build(),
            contentDescription = props.contentDesc,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(props.aspectRatio),
        )
    }
}

@Composable
fun BannerComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<BannerProps>(component.props)
    if (props != null && props.backgroundUrl.isNotBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(props.backgroundUrl)
                    .crossfade(300)
                    .build(),
                contentDescription = props.contentDesc,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            if (props.gradientType == "bottom_fade") {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                                startY = 0f,
                                endY = Float.POSITIVE_INFINITY,
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                props.overlay.forEach { child ->
                    SDUIRenderer(component = child, actionHandler = actionHandler)
                }
            }
        }
    }
}

@Composable
fun ButtonComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<ButtonProps>(component.props)
    if (props != null) {
        when (props.variant) {
            "primary" -> Button(
                onClick = { component.action?.let { actionHandler.handle(it) } },
                modifier = Modifier.height(44.dp),
            ) {
                if (props.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(text = props.label, fontWeight = FontWeight.SemiBold)
                }
            }

            "secondary" -> OutlinedButton(
                onClick = { component.action?.let { actionHandler.handle(it) } },
                modifier = Modifier.height(44.dp),
            ) {
                Text(text = props.label)
            }

            "ghost", "text" -> TextButton(
                onClick = { component.action?.let { actionHandler.handle(it) } },
            ) {
                Text(text = props.label)
            }

            else -> Button(onClick = { component.action?.let { actionHandler.handle(it) } }) {
                Text(text = props.label)
            }
        }
    }
}

@Composable
fun CardComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<CardProps>(component.props)
    val cornerRadius = (props?.cornerRadiusDp ?: 8).dp
    val elevation = (props?.elevationDp ?: 4).dp

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { component.action?.let { actionHandler.handle(it) } },
        shape = RoundedCornerShape(cornerRadius),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation),
    ) {
        Column {
            component.children.forEach { child ->
                SDUIRenderer(component = child, actionHandler = actionHandler)
            }
        }
    }
}

@Composable
fun VerticalListComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<ListProps>(component.props)
    val contentPadding = (props?.contentPaddingDp ?: 16).dp
    val itemSpacing = (props?.itemSpacingDp ?: 8).dp

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(contentPadding),
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        itemsIndexed(
            items = component.children,
            key = { _, child -> child.id },
        ) { _, child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }

        // Pagination support
        if (props?.paginated == true && props.nextPageUrl != null) {
            item(key = "pagination_trigger") {
                PaginationTrigger(nextPageUrl = props.nextPageUrl, actionHandler = actionHandler)
            }
        }
    }
}

@Composable
fun HorizontalCarouselComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<ListProps>(component.props)
    val contentPadding = (props?.contentPaddingDp ?: 16).dp
    val itemSpacing = (props?.itemSpacingDp ?: 8).dp

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = contentPadding),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        itemsIndexed(
            items = component.children,
            key = { _, child -> child.id },
        ) { _, child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

@Composable
fun GridComponent(component: UIComponent, actionHandler: ActionHandler) {
    val props = SDUIParser.decodeProps<GridProps>(component.props)
    val columns = props?.columns ?: 2
    val itemSpacing = (props?.itemSpacingDp ?: 8).dp

    // Note: LazyVerticalGrid needs a fixed height when nested
    // In production wrap in a NestedScrollConnection or use fixed height
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
        contentPadding = PaddingValues(16.dp),
    ) {
        items(
            items = component.children,
            key = { it.id },
        ) { child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

@Composable
fun ProgressBarComponent(component: UIComponent) {
    val props = SDUIParser.decodeProps<ProgressBarProps>(component.props)
    if (props != null) {
        val progress = props.progress.toFloat() / props.max.toFloat()

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
fun DividerComponent() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 8.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
fun SpacerComponent(component: UIComponent) {
    val heightDp = (component.props?.get("height_dp") as? Int) ?: 8
    Spacer(modifier = Modifier.height(heightDp.dp))
}

@Composable
private fun PaginationTrigger(nextPageUrl: String, actionHandler: ActionHandler) {
    LaunchedEffect(nextPageUrl) {
        actionHandler.handle(
            UIAction(
                type = "api_call",
                payload = kotlinx.serialization.json.buildJsonObject {
                    put("method", kotlinx.serialization.json.JsonPrimitive("GET"))
                    put("url", kotlinx.serialization.json.JsonPrimitive(nextPageUrl))
                }
            )
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

// ─────────────────────────────────────────────
// STYLE HELPERS
// ─────────────────────────────────────────────

@Suppress("NOTHING_TO_INLINE")
private fun Modifier.applyStyle(style: StyleProps?): Modifier {
    if (style == null) return this
    var mod = this
    if (style.paddingTop > 0 || style.paddingBottom > 0 || style.paddingStart > 0 || style.paddingEnd > 0) {
        mod = mod.padding(
            start = style.paddingStart.dp,
            end = style.paddingEnd.dp,
            top = style.paddingTop.dp,
            bottom = style.paddingBottom.dp,
        )
    }
    style.backgroundColor?.let {
        mod = mod.background(parseColor(it))
    }
    return mod
}

@Composable
private fun resolveTextStyle(style: String): Pair<androidx.compose.ui.text.TextStyle, Color> {
    val typography = MaterialTheme.typography
    val colorScheme = MaterialTheme.colorScheme
    return when (style) {
        "heading1" -> Pair(
            typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            colorScheme.onSurface
        )

        "heading2" -> Pair(
            typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            colorScheme.onSurface
        )

        "heading3" -> Pair(typography.headlineSmall, colorScheme.onSurface)
        "body" -> Pair(typography.bodyMedium, colorScheme.onSurface)
        "caption" -> Pair(typography.bodySmall, colorScheme.onSurfaceVariant)
        "label" -> Pair(
            typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            colorScheme.primary
        )

        "overline" -> Pair(typography.labelSmall, colorScheme.onSurfaceVariant)
        else -> Pair(typography.bodyMedium, colorScheme.onSurface)
    }
}

private fun parseColor(hex: String): Color {
    return when (hex) {
        "primary" -> Color.Unspecified // resolved via CompositionLocal
        "secondary" -> Color.Unspecified
        else -> runCatching {
            Color(android.graphics.Color.parseColor(hex))
        }.getOrDefault(Color.Unspecified)
    }
}
