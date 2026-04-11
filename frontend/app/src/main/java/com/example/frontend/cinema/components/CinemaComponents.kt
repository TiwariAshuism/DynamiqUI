package com.example.sdui.cinema.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.sdui.cinema.animations.CinemaAnimationSpecs
import com.example.sdui.cinema.animations.HeroContentAnimated
import com.example.sdui.cinema.animations.StaggeredItem
import com.example.sdui.cinema.animations.cinemaPressable
import com.example.sdui.cinema.animations.logoInteraction
import com.example.sdui.cinema.animations.rememberAnimatedProgress
import com.example.sdui.cinema.animations.rememberCardHoverScale
import com.example.sdui.cinema.animations.rememberRevealAlpha
import com.example.sdui.models.UIComponent
import com.example.sdui.renderer.ActionHandler
import com.example.sdui.renderer.SDUIRenderer

// ─────────────────────────────────────────────
// CINEMA COLORS (local constants matching HTML)
// ─────────────────────────────────────────────
private val CinemaRed = Color(0xFFE50914)
private val CinemaBg = Color(0xFF131313)
private val CinemaCardBg = Color(0xFF1F1F1F)
private val CinemaSurfaceLow = Color(0xFF1B1B1B)
private val CinemaSurfaceHigh = Color(0xFF2A2A2A)
private val CinemaSurfaceHighest = Color(0xFF353535)
private val CinemaOnSurface = Color(0xFFE2E2E2)
private val CinemaOnSurfaceVariant = Color(0xFFE9BCB6)
private val CinemaTint = Color(0xFFFFB4AA)

// ─────────────────────────────────────────────
// 1. CINEMA HERO
// Fullscreen backdrop + bottom scrim + content stack
// Exact match: <section class="relative w-full h-[795px]">
// ─────────────────────────────────────────────

@Composable
fun CinemaHeroComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val backdropUrl = p.str("backdrop_url")
    val badgeText = p.str("badge_text") ?: "TRENDING NOW"
    val titleLine1 = p.str("title_line1") ?: ""
    val titleLine2 = p.str("title_line2") ?: ""
    val description = p.str("description") ?: ""

    // 795px in HTML → we use fillMaxWidth with a fixed height in dp
    // Mobile screen ~390pt wide; 795px / 390 * pt = ~790dp on @1x
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(680.dp), // 795px → ~680dp on typical device
    ) {
        // Background image
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(backdropUrl)
                .crossfade(300)
                .build(),
            contentDescription = p.str("content_desc"),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Bottom scrim: bg-gradient-to-t from-background via-background/20 to-transparent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.55f to CinemaBg.copy(alpha = 0.20f),
                        1.0f to CinemaBg,
                    )
                )
        )

        // Content stack at bottom (p-6 space-y-4)
        HeroContentAnimated {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(24.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Badge pill: bg-primary-container/20 border border-primary-container/30 rounded-full
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(CinemaRed.copy(alpha = 0.20f))
                        .border(1.dp, CinemaRed.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = CinemaRed,
                        letterSpacing = 1.5.sp,
                    )
                }

                // Split title
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    // Line 1: text-6xl font-black tracking-tighter text-on-background
                    Text(
                        text = titleLine1,
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Black,
                        color = CinemaOnSurface,
                        letterSpacing = (-2).sp,
                        lineHeight = 48.sp,
                    )
                    // Line 2: text-7xl font-black tracking-tighter text-primary-container (red)
                    Text(
                        text = titleLine2,
                        fontSize = 60.sp,
                        fontWeight = FontWeight.Black,
                        color = CinemaRed,
                        letterSpacing = (-2).sp,
                        lineHeight = 54.sp,
                    )
                }

                // Description: text-on-surface-variant max-w-xs text-sm
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = CinemaOnSurfaceVariant,
                    lineHeight = 19.sp,
                    modifier = Modifier.widthIn(max = 300.dp),
                )

                // Buttons row (gap-4)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    // Primary: flex-1 h-14 bg-primary-container rounded-full shadow glow
                    val primaryInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CinemaRed)
                            .cinemaPressable(
                                pressScale = CinemaAnimationSpecs.PRESS_SCALE_NORMAL,
                                onClick = {
                                    component.children.find { it.id.contains("play") }
                                        ?.action?.let { actionHandler.handle(it) }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow, contentDescription = null,
                                tint = Color(0xFFFFF7F6), modifier = Modifier.size(22.dp)
                            )
                            Text(
                                "WATCH NOW", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFF7F6), letterSpacing = 0.5.sp
                            )
                        }
                    }

                    // Secondary: w-14 h-14 bg-surface-container-highest/60 backdrop rounded-full
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(CinemaSurfaceHighest.copy(alpha = 0.60f))
                            .border(1.dp, Color(0xFF5E3F3B).copy(alpha = 0.20f), CircleShape)
                            .cinemaPressable(
                                pressScale = CinemaAnimationSpecs.PRESS_SCALE_HEAVY,
                                onClick = {
                                    component.children.find { it.id.contains("add") }
                                        ?.action?.let { actionHandler.handle(it) }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Add, contentDescription = "Add to list",
                            tint = CinemaOnSurface, modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 2. CINEMA SECTION HEADER
// "Trending Now" + "See All" aligned justify-between
// ─────────────────────────────────────────────

@Composable
fun CinemaSectionComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val title = p.str("title") ?: ""
    val seeAllLabel = p.str("see_all_label")

    Column(modifier = Modifier.fillMaxWidth()) {
        // Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = CinemaOnSurface,
                letterSpacing = (-0.3).sp,
            )
            if (seeAllLabel != null) {
                Text(
                    text = seeAllLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CinemaTint,    // text-primary-container (#ffb4aa for links)
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.clickable {
                        // fire see_all_action from props
                    },
                )
            }
        }

        // Children
        component.children.forEach { child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ─────────────────────────────────────────────
// 3. PORTRAIT CARD
// w-40, aspect-2/3, rounded-xl, hover scale-110
// ─────────────────────────────────────────────

@Composable
fun PortraitCardComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
    itemIndex: Int = 0,
) {
    val p = component.props ?: return
    val imageUrl = p.str("image_url") ?: return
    val title = p.str("title") ?: ""
    val subtitle = p.str("subtitle")
    val widthDp = p.float("width_dp") ?: 160f
    val radiusDp = p.float("radius_dp") ?: 8f
    val showPlay = p.bool("show_play_overlay") ?: false

    val interaction = remember { MutableInteractionSource() }
    val hoverScale = rememberCardHoverScale(interaction)
    val revealAlpha = rememberRevealAlpha(interaction)

    StaggeredItem(index = itemIndex) {
        Column(
            modifier = Modifier
                .width(widthDp.dp)
                .cinemaPressable(onClick = { component.action?.let { actionHandler.handle(it) } }),
        ) {
            Box(
                modifier = Modifier
                    .width(widthDp.dp)
                    .aspectRatio(0.666f)
                    .clip(RoundedCornerShape(radiusDp.dp)),
            ) {
                // Image with hover scale
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(imageUrl).crossfade(300).build(),
                    contentDescription = p.str("content_desc"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(hoverScale), // group-hover:scale-110
                )

                // Hover overlay: bg-gradient-to-t from-black/60 to-transparent
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = revealAlpha }
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.60f),
                            )
                        )
                )

                // Play circle icon (library cards only)
                if (showPlay) {
                    Icon(
                        Icons.Filled.PlayCircle,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                            .size(24.dp)
                            .graphicsLayer { alpha = revealAlpha },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Title: text-sm font-medium truncate
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = CinemaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (subtitle != null) {
                Text(
                    text = subtitle.uppercase(),
                    fontSize = 10.sp,
                    color = CinemaOnSurfaceVariant,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────
// 4. BENTO GRID
// grid grid-cols-2 gap-3
// ─────────────────────────────────────────────

@Composable
fun BentoGridComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val title = p.str("title") ?: ""
    val gap = (p.float("gap_dp") ?: 12f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Text(
            title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CinemaOnSurface,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            // Wide tile (col-span-2) — always first child
            component.children.getOrNull(0)?.let { wide ->
                SDUIRenderer(component = wide, actionHandler = actionHandler)
            }
            // Two equal cards side by side
            val card1 = component.children.getOrNull(1)
            val card2 = component.children.getOrNull(2)
            if (card1 != null || card2 != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    card1?.let { Box(Modifier.weight(1f)) { SDUIRenderer(it, actionHandler) } }
                    card2?.let { Box(Modifier.weight(1f)) { SDUIRenderer(it, actionHandler) } }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ─────────────────────────────────────────────
// 5. BENTO WIDE TILE
// col-span-2 h-44 — image + left gradient + text overlay
// ─────────────────────────────────────────────

@Composable
fun BentoWideTileComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val imageUrl = p.str("image_url") ?: return
    val badge = p.str("badge_text")
    val title = p.str("title") ?: ""

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp) // h-44
            .clip(RoundedCornerShape(8.dp))
            .cinemaPressable(onClick = { component.action?.let { actionHandler.handle(it) } }),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(imageUrl).crossfade(300)
                .build(),
            contentDescription = p.str("content_desc"),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Left gradient: from-background/90 via-background/40 to-transparent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to CinemaBg.copy(alpha = 0.90f),
                        0.45f to CinemaBg.copy(alpha = 0.40f),
                        1f to Color.Transparent,
                    )
                )
        )

        // Text content
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (badge != null) {
                Text(
                    badge.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = CinemaRed, letterSpacing = 1.5.sp
                )
            }
            // Multi-line title with \n
            Text(
                text = title.replace("\\n", "\n"),
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = CinemaOnSurface,
                letterSpacing = (-0.8).sp,
                lineHeight = 24.sp,
            )
        }
    }
}

// ─────────────────────────────────────────────
// 6. BENTO ICON CARD
// h-44 — background color + icon in small box + bold text
// ─────────────────────────────────────────────

@Composable
fun BentoIconCardComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val bgHex = p.str("background") ?: "#2a2a2a"
    val iconName = p.str("icon") ?: "star"
    val iconColorHex = p.str("icon_color") ?: "#ffb4aa"
    val iconBgHex = p.str("icon_bg") ?: "#131313"
    val text = p.str("text") ?: ""
    val textHex = p.str("text_color") ?: "#e2e2e2"
    val pressScale = (p.float("press_scale") ?: 0.98f)

    val bg = parseColor(bgHex)
    val iconColor = parseColor(iconColorHex)
    val iconBg = parseColor(iconBgHex)
    val textColor = parseColor(textHex)

    val interaction = remember { MutableInteractionSource() }
    val scale = rememberCardHoverScale(interaction, targetScale = 1.0f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .cinemaPressable(pressScale = pressScale, onClick = {
                component.action?.let { actionHandler.handle(it) }
            })
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Icon box: w-10 h-10 bg-background rounded-lg
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            val vector = resolveMaterialIcon(iconName, filled = true)
            if (vector != null) {
                Icon(
                    vector,
                    contentDescription = text,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Label: text-sm font-bold
        Text(
            text = text.uppercase(),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            letterSpacing = 0.3.sp,
            lineHeight = 17.sp,
        )
    }
}

// ─────────────────────────────────────────────
// 7. LANDSCAPE CARD
// w-64, h-36, rounded-xl, bottom gradient + title overlay
// ─────────────────────────────────────────────

@Composable
fun LandscapeCardComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
    itemIndex: Int = 0,
) {
    val p = component.props ?: return
    val imageUrl = p.str("image_url") ?: return
    val title = p.str("title") ?: ""
    val widthDp = p.float("width_dp") ?: 256f
    val heightDp = p.float("height_dp") ?: 144f
    val radiusDp = p.float("radius_dp") ?: 8f

    StaggeredItem(index = itemIndex) {
        Box(
            modifier = Modifier
                .width(widthDp.dp)
                .height(heightDp.dp)
                .clip(RoundedCornerShape(radiusDp.dp))
                .cinemaPressable(onClick = { component.action?.let { actionHandler.handle(it) } }),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(imageUrl).crossfade(300)
                    .build(),
                contentDescription = p.str("content_desc"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // from-black/80 via-transparent to-transparent
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.80f),
                        )
                    )
            )

            // Title at bottom-left (absolute bottom-3 left-4)
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = 0.3.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 12.dp),
            )
        }
    }
}

// ─────────────────────────────────────────────
// 8. DOWNLOAD ITEM
// Thumbnail + title + meta + animated progress bar + action icon
// ─────────────────────────────────────────────

@Composable
fun DownloadItemComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val thumbnailUrl = p.str("thumbnail_url") ?: return
    val title = p.str("title") ?: ""
    val meta = p.str("meta") ?: ""
    val progressPct = p.float("progress") ?: 0f
    val actionIcon = p.str("action_icon") ?: "download"
    val actionColorHex = p.str("action_color") ?: "#ffb4aa"
    val progressColorHex = p.str("progress_color") ?: "#e50914"

    val animatedProgress = rememberAnimatedProgress(progressPct / 100f)
    val actionColor = parseColor(actionColorHex)
    val progressColor = parseColor(progressColorHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CinemaSurfaceLow) // surface-container-low
            .padding(12.dp)
            .cinemaPressable(onClick = { component.action?.let { actionHandler.handle(it) } }),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Thumbnail: w-20 aspect-video rounded-lg
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(thumbnailUrl).crossfade(300)
                .build(),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(80.dp)
                .aspectRatio(1.777f)
                .clip(RoundedCornerShape(8.dp)),
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CinemaOnSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                meta.uppercase(),
                fontSize = 10.sp,
                color = CinemaOnSurfaceVariant,
                letterSpacing = 0.5.sp
            )

            // Animated progress bar: h-1 bg-surface-container-highest rounded-full
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CinemaSurfaceHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .background(progressColor),
                )
            }
        }

        // Action icon
        val iconVector = resolveMaterialIcon(actionIcon, filled = actionIcon == "check_circle")
        if (iconVector != null) {
            Icon(
                iconVector,
                contentDescription = null,
                tint = actionColor,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

// ─────────────────────────────────────────────
// 9. HISTORY GRID
// 2-column grid of history cards
// ─────────────────────────────────────────────

@Composable
fun HistoryGridComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val p = component.props ?: return
    val gapDp = (p.float("gap_dp") ?: 16f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        val rows = component.children.chunked(2)
        rows.forEachIndexed { rowIdx, row ->
            if (rowIdx > 0) Spacer(Modifier.height(gapDp))
            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                row.forEachIndexed { colIdx, item ->
                    Box(Modifier.weight(1f)) {
                        HistoryCardComponent(
                            component = item,
                            actionHandler = actionHandler,
                            itemIndex = rowIdx * 2 + colIdx,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ─────────────────────────────────────────────
// 10. HISTORY CARD
// aspect-video, rounded-xl, image, thin progress at bottom,
// hover: black/40 overlay + play_arrow centered
// ─────────────────────────────────────────────

@Composable
fun HistoryCardComponent(
    component: UIComponent,
    actionHandler: ActionHandler,
    itemIndex: Int = 0,
) {
    val p = component.props ?: return
    val imageUrl = p.str("image_url") ?: return
    val title = p.str("title") ?: ""
    val subtitle = p.str("subtitle") ?: ""
    val progressPct = p.float("progress") ?: 0f
    val progressColorHex = p.str("progress_color") ?: "#e50914"
    val progressColor = parseColor(progressColorHex)

    val animatedProgress = rememberAnimatedProgress(progressPct / 100f)
    val interaction = remember { MutableInteractionSource() }
    val revealAlpha = rememberRevealAlpha(interaction)

    StaggeredItem(index = itemIndex, delayMs = CinemaAnimationSpecs.STAGGER_DELAY_GRID) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .cinemaPressable(onClick = { component.action?.let { actionHandler.handle(it) } }),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.777f)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(imageUrl).crossfade(300)
                        .build(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Thin progress bar at bottom: h-1.5 absolute bottom-0
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(Color.Black.copy(alpha = 0.5f))
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(animatedProgress)
                            .height(6.dp)
                            .background(progressColor),
                    )
                }

                // Hover overlay: bg-black/40 + play_arrow centered
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = revealAlpha }
                        .background(Color.Black.copy(alpha = 0.40f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow, contentDescription = "Play",
                        tint = Color.White, modifier = Modifier.size(36.dp)
                    )
                }
            }

            Text(
                title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CinemaOnSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle.uppercase(),
                fontSize = 10.sp,
                color = CinemaOnSurfaceVariant,
                letterSpacing = 0.5.sp
            )
        }
    }
}

// ─────────────────────────────────────────────
// 11. PAGE HEADER
// "My Library" + red accent bar
// ─────────────────────────────────────────────

@Composable
fun PageHeaderComponent(component: UIComponent) {
    val p = component.props ?: return
    val title = p.str("title") ?: ""
    val accentColor = parseColor(p.str("accent_color") ?: "#e50914")
    val accentWidth = (p.float("accent_width_dp") ?: 48f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 8.dp)
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 34.sp,
            fontWeight = FontWeight.Black,
            color = CinemaOnSurface,
            letterSpacing = (-1.5).sp,
            lineHeight = 36.sp,
        )
        Spacer(Modifier.height(8.dp))
        // h-1 w-12 bg-primary-container
        Box(
            Modifier
                .width(accentWidth)
                .height(4.dp)
                .background(accentColor)
        )
    }
}

// ─────────────────────────────────────────────
// 12. CINEMA LOGO (top bar logo component)
// movie icon + "CINEMA" text in red, Be Vietnam Pro black
// ─────────────────────────────────────────────

@Composable
fun CinemaLogoComponent(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.logoInteraction(onClick),
    ) {
        Icon(
            Icons.Filled.Movie, contentDescription = null,
            tint = CinemaRed, modifier = Modifier.size(24.dp)
        )
        Text(
            text = "CINEMA",
            fontSize = 22.sp,
            fontWeight = FontWeight.Black,
            color = CinemaRed,
            letterSpacing = 3.sp,
        )
    }
}

// ─────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────

private fun Map<String, kotlinx.serialization.json.JsonElement>.str(key: String): String? =
    (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim('"')

private fun Map<String, kotlinx.serialization.json.JsonElement>.float(key: String): Float? =
    (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toFloatOrNull()

private fun Map<String, kotlinx.serialization.json.JsonElement>.bool(key: String): Boolean? =
    (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull()

private fun Map<String, kotlinx.serialization.json.JsonElement>.asMap(): Map<String, kotlinx.serialization.json.JsonElement>? =
    this

private val UIComponent.props
    get() = this.props?.let {
        buildMap<String, kotlinx.serialization.json.JsonElement> {
            it.entries.forEach { (k, v) -> put(k, v) }
        }
    }

private fun parseColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex.trim()))
}.getOrDefault(CinemaOnSurface)

private fun resolveMaterialIcon(name: String, filled: Boolean = false) = when (name) {
    "star" -> if (filled) Icons.Filled.Star else Icons.Outlined.StarBorder
    "auto_awesome" -> Icons.Filled.AutoAwesome
    "play_arrow" -> Icons.Filled.PlayArrow
    "play_circle" -> Icons.Filled.PlayCircle
    "pause_circle" -> Icons.Filled.PauseCircle
    "check_circle" -> Icons.Filled.CheckCircle
    "add" -> Icons.Filled.Add
    "home" -> if (filled) Icons.Filled.Home else Icons.Outlined.Home
    "search" -> Icons.Filled.Search
    "download" -> Icons.Filled.Download
    "explore" -> Icons.Filled.Explore
    "video_library" -> Icons.Filled.VideoLibrary
    "person" -> Icons.Filled.Person
    "movie" -> Icons.Filled.Movie
    else -> null
}
