package com.example.sdui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.sdui.designsystem.LocalNavbarConfig
import com.example.sdui.designsystem.LocalResolvedTokens
import com.example.sdui.designsystem.ResolvedTokens
import com.example.sdui.designsystem.models.NavIcon
import com.example.sdui.renderer.ActionHandler

// ─────────────────────────────────────────────
// SERVER-DRIVEN BOTTOM NAVIGATION BAR
// ─────────────────────────────────────────────

/**
 * SDUIBottomNavBar renders the bottom navigation bar entirely from server config.
 *
 * Everything is token-driven:
 *   - Items (ids, labels, icons, routes) from navbar.bottom_nav.items
 *   - Active/inactive colors from design tokens
 *   - Background color from tokens.navbarBackground
 *   - Indicator shape from bottom_nav.indicator_style ("pill"|"dot"|"underline"|"none")
 *   - Badge text/visibility per item from NavBadge
 *   - Label visibility from show_labels flag
 *   - Typography from tokens.textStyles[label_style]
 */
@Composable
fun SDUIBottomNavBar(
    navController: NavController,
    actionHandler: ActionHandler,
    modifier: Modifier = Modifier,
) {
    val navbarConfig = LocalNavbarConfig.current ?: return
    val bottomNav = navbarConfig.bottomNav ?: return
    val tokens = LocalResolvedTokens.current

    // Observe current route to determine active item
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val background = bottomNav.background?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: tokens.navbarBackground

    val activeColor = bottomNav.activeColor?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: tokens.navbarActive

    val inactiveColor = bottomNav.inactiveColor?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: tokens.navbarInactive

    NavigationBar(
        modifier = modifier,
        containerColor = background,
        tonalElevation = tokens.elevationNavbar,
    ) {
        bottomNav.items.forEach { item ->
            val isActive =
                currentRoute == item.route || currentRoute?.startsWith(item.route) == true
            val animatedColor by animateColorAsState(
                targetValue = if (isActive) activeColor else inactiveColor,
                animationSpec = tween(durationMillis = 200),
                label = "nav_color_${item.id}",
            )

            NavigationBarItem(
                selected = isActive,
                onClick = { actionHandler.handle(item.action) },
                icon = {
                    Box {
                        NavItemIcon(
                            icon = if (isActive) item.activeIcon else item.icon,
                            contentDesc = item.label,
                            tint = animatedColor,
                        )
                        // Badge
                        item.badge?.let { badge ->
                            if (badge.visible) {
                                NavItemBadge(text = badge.text, tokens = tokens)
                            }
                        }
                    }
                },
                label = if (bottomNav.showLabels) {
                    {
                        val labelStyle = tokens.textStyles[bottomNav.labelStyle]
                            ?: MaterialTheme.typography.labelSmall
                        Text(
                            text = item.label,
                            style = labelStyle,
                            color = animatedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else null,
                alwaysShowLabel = bottomNav.showLabels,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = activeColor,
                    unselectedIconColor = inactiveColor,
                    selectedTextColor = activeColor,
                    unselectedTextColor = inactiveColor,
                    indicatorColor = when (bottomNav.indicatorStyle) {
                        "pill" -> activeColor.copy(alpha = 0.12f)
                        "none" -> Color.Transparent
                        else -> activeColor.copy(alpha = 0.12f)
                    },
                ),
            )
        }
    }
}

// ─────────────────────────────────────────────
// SERVER-DRIVEN TOP APP BAR
// ─────────────────────────────────────────────

/**
 * SDUITopBar renders the top app bar from server config.
 *
 * Features:
 *   - Title is a UIComponent (can be text or an image/logo)
 *   - Action buttons (icons + badges) from server
 *   - Transparent mode overlays the hero banner
 *   - Back button visibility controlled by server
 */
@Composable
fun SDUITopBar(
    navController: NavController,
    actionHandler: ActionHandler,
    modifier: Modifier = Modifier,
) {
    val navbarConfig = LocalNavbarConfig.current ?: return
    val topBar = navbarConfig.topBar ?: return
    val tokens = LocalResolvedTokens.current

    val background = if (topBar.transparent) Color.Transparent
    else topBar.background?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: MaterialTheme.colorScheme.background

    TopAppBar(
        modifier = modifier,
        title = {
            topBar.titleComponent?.let { titleComp ->
                when (titleComp.type) {
                    "image" -> {
                        val url =
                            (titleComp.props?.get("url") as? kotlinx.serialization.json.JsonPrimitive)?.content
                        val desc =
                            (titleComp.props?.get("content_desc") as? kotlinx.serialization.json.JsonPrimitive)?.content
                                ?: ""
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(url)
                                .crossfade(true)
                                .build(),
                            contentDescription = desc,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(28.dp),
                        )
                    }

                    "text" -> {
                        val content =
                            (titleComp.props?.get("content") as? kotlinx.serialization.json.JsonPrimitive)?.content
                                ?: ""
                        Text(
                            text = content,
                            style = MaterialTheme.typography.headlineSmall,
                            color = tokens.onBackground,
                        )
                    }

                    else -> Spacer(Modifier)
                }
            }
        },
        navigationIcon = {
            if (topBar.showBack) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = tokens.onBackground,
                    )
                }
            }
        },
        actions = {
            topBar.actions.forEach { action ->
                Box {
                    IconButton(
                        onClick = { actionHandler.handle(action.action) },
                        modifier = Modifier.semantics { contentDescription = action.label },
                    ) {
                        NavItemIcon(
                            icon = action.icon,
                            contentDesc = action.label,
                            tint = tokens.onBackground,
                        )
                    }
                    action.badge?.let { badge ->
                        if (badge.visible) {
                            NavItemBadge(
                                text = badge.text,
                                tokens = tokens,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-4).dp),
                            )
                        }
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = background,
            titleContentColor = tokens.onBackground,
            actionIconContentColor = tokens.onBackground,
            navigationIconContentColor = tokens.onBackground,
        ),
        windowInsets = WindowInsets(0.dp),
    )
}

// ─────────────────────────────────────────────
// ICON RENDERER
// ─────────────────────────────────────────────

@Composable
private fun NavItemIcon(
    icon: NavIcon,
    contentDesc: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    when (icon.type) {
        "material" -> {
            val vector = resolveMaterialIcon(icon.value)
            if (vector != null) {
                Icon(
                    imageVector = vector,
                    contentDescription = contentDesc,
                    tint = tint,
                    modifier = modifier.size(24.dp),
                )
            }
        }

        "url" -> {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(icon.value)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDesc,
                contentScale = ContentScale.Fit,
                modifier = modifier.size(24.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint),
            )
        }
    }
}

// ─────────────────────────────────────────────
// BADGE RENDERER
// ─────────────────────────────────────────────

@Composable
private fun NavItemBadge(
    text: String,
    tokens: ResolvedTokens,
    modifier: Modifier = Modifier,
) {
    val badgeStyle = tokens.textStyles["badge"] ?: MaterialTheme.typography.labelSmall
    val shape = CircleShape

    if (text.isBlank()) {
        // Dot badge (no text)
        Box(
            modifier = modifier
                .size(8.dp)
                .background(tokens.navbarBadge, shape),
        )
    } else {
        // Text badge
        Box(
            modifier = modifier
                .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                .background(tokens.navbarBadge, shape)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = badgeStyle,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

// ─────────────────────────────────────────────
// MATERIAL ICON RESOLVER
// Maps server icon name strings to Material Icons vectors
// ─────────────────────────────────────────────

internal fun resolveMaterialIcon(name: String, filled: Boolean = true): ImageVector? {
    if (!filled) {
        val outlinedKey = if (name.endsWith("_outlined")) name else "${name}_outlined"
        resolveMaterialIconImpl(outlinedKey)?.let { return it }
    }
    return resolveMaterialIconImpl(name)
}

private fun resolveMaterialIconImpl(name: String): ImageVector? = when (name) {
    "home" -> Icons.Filled.Home
    "home_outlined" -> Icons.Outlined.Home
    "search" -> Icons.Filled.Search
    "bookmark" -> Icons.Filled.Bookmark
    "bookmark_outlined" -> Icons.Outlined.BookmarkBorder
    "download" -> Icons.Filled.Download
    "download_outlined" -> Icons.Outlined.FileDownload
    "person" -> Icons.Filled.Person
    "person_outlined" -> Icons.Outlined.Person
    "notifications" -> Icons.Filled.Notifications
    "notifications_outlined" -> Icons.Outlined.NotificationsNone
    "cast" -> Icons.Filled.Cast
    "settings" -> Icons.Filled.Settings
    "settings_outlined" -> Icons.Outlined.Settings
    "star" -> Icons.Filled.Star
    "star_outlined" -> Icons.Outlined.StarBorder
    "play_arrow" -> Icons.Filled.PlayArrow
    "info" -> Icons.Filled.Info
    "info_outlined" -> Icons.Outlined.Info
    "share" -> Icons.Filled.Share
    "close" -> Icons.Filled.Close
    "arrow_back" -> Icons.Filled.ArrowBack
    "more_vert" -> Icons.Filled.MoreVert
    "check" -> Icons.Filled.Check
    "add" -> Icons.Filled.Add
    "remove" -> Icons.Filled.Remove
    "favorite" -> Icons.Filled.Favorite
    "favorite_outlined" -> Icons.Outlined.FavoriteBorder
    else -> null // unknown icon → render nothing
}
