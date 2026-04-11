package com.example.sdui.cinema.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sdui.cinema.animations.cinemaPressable
import com.example.sdui.models.UIComponent
import com.example.sdui.renderer.ActionHandler

// ─────────────────────────────────────────────
// SEARCH BAR
// Active search input — matches HTML:
//   surface-container background, rounded-xl, search icon,
//   text-neutral on typing, clear icon when non-empty
// ─────────────────────────────────────────────

@Composable
fun SearchBarComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val placeholder = p.str("placeholder") ?: "Search..."
    val initialQuery = p.str("query") ?: ""

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }

    fun submitSearch() {
        if (query.isNotBlank()) {
            val payload = kotlinx.serialization.json.buildJsonObject {
                put("route", kotlinx.serialization.json.JsonPrimitive("cinema/search?q=$query"))
            }
            actionHandler.handle(
                com.example.sdui.models.UIAction(
                    type = "navigate",
                    payload = payload
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1F1F1F)), // surface-container
    ) {
        TextField(
            value = query,
            onValueChange = { newVal ->
                query = newVal
                // Debounced navigate is handled by the user pressing done/enter
                // or tapping a suggestion — no live-query BFF calls here
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(placeholder, color = Color(0xFF737373), fontSize = 14.sp)
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search, contentDescription = null,
                    tint = Color(0xFF737373), modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = {
                        query = ""
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("route", kotlinx.serialization.json.JsonPrimitive("cinema/search"))
                        }
                        actionHandler.handle(
                            com.example.sdui.models.UIAction(
                                type = "navigate",
                                payload = payload
                            )
                        )
                    }) {
                        Icon(
                            Icons.Default.Close, contentDescription = "Clear",
                            tint = Color(0xFF9A9A9A), modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = Color(0xFFE2E2E2),
                unfocusedTextColor = Color(0xFFE2E2E2),
                cursorColor = Color(0xFFE50914),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
    }
}

// ─────────────────────────────────────────────
// SEARCH SUGGESTION ROW
// Each trending search item:
//   trending_up icon | rank number | title text → navigate on tap
// ─────────────────────────────────────────────

@Composable
fun SearchSuggestionRowComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val label = p.str("label") ?: return
    val rank = p.float("rank")?.toInt()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cinemaPressable(onClick = { component.action?.let { actionHandler.handle(it) } })
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Rank or trending icon
        if (rank != null) {
            Text(
                text = rank.toString(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF737373),
                modifier = Modifier.width(24.dp),
            )
        } else {
            Icon(
                Icons.Default.TrendingUp, contentDescription = null,
                tint = Color(0xFF737373), modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFE2E2E2),
            modifier = Modifier.weight(1f),
        )

        // Chevron right
        Text("›", fontSize = 18.sp, color = Color(0xFF737373))
    }

    // Separator line (no visible divider — just spacing via padding above)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .padding(horizontal = 24.dp)
            .background(Color(0xFF1F1F1F)),
    )
}

// ─────────────────────────────────────────────
// DETAIL HERO
// Full-width backdrop with bottom scrim (same as cinema_hero but no overlay content)
// ─────────────────────────────────────────────

@Composable
fun DetailHeroComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val imageUrl = p.str("backdrop_url") ?: return
    val heightDp = (p.float("height_dp") ?: 280f).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp)
    ) {
        coil.compose.AsyncImage(
            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                .data(imageUrl).crossfade(300).build(),
            contentDescription = p.str("content_desc"),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.6f to Color(0xFF131313).copy(alpha = 0.15f),
                        1.0f to Color(0xFF131313),
                    )
                )
        )
    }
}

// ─────────────────────────────────────────────
// DETAIL METADATA
// Title (Be Vietnam Pro Black) + meta line + children (genre chips)
// ─────────────────────────────────────────────

@Composable
fun DetailMetadataComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val title = p.str("title") ?: ""
    val metaLine = p.str("meta_line") ?: ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFFE2E2E2),
            letterSpacing = (-1).sp,
            lineHeight = 30.sp,
        )
        Text(
            text = metaLine,
            fontSize = 12.sp,
            color = Color(0xFF9A9A9A),
            letterSpacing = 0.3.sp,
        )
        // Genre chips from children
        component.children.forEach { child ->
            com.example.sdui.renderer.SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

// ─────────────────────────────────────────────
// DETAIL ACTION ROW
// Play button (full width) + row of ghost icon buttons
// ─────────────────────────────────────────────

@Composable
fun DetailActionRowComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val gapDp = (p.float("gap_dp") ?: 12f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(gapDp),
    ) {
        component.children.forEach { child ->
            com.example.sdui.renderer.SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

// Extension reused from CinemaComponents.kt — keep private there, repeat here for module isolation
private fun Map<String, kotlinx.serialization.json.JsonElement>.str(key: String): String? =
    (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim('"')

private fun Map<String, kotlinx.serialization.json.JsonElement>.float(key: String): Float? =
    (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toFloatOrNull()

private val UIComponent.props
    get() = this.props?.let {
        buildMap<String, kotlinx.serialization.json.JsonElement> {
            it.entries.forEach { (k, v) -> put(k, v) }
        }
    }
