package com.example.sdui.cinema.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.sdui.cinema.animations.CinemaAnimationSpecs
import com.example.sdui.cinema.animations.cinemaPressable
import com.example.sdui.designsystem.components.resolveMaterialIcon
import com.example.sdui.designsystem.models.NavbarConfig
import com.example.sdui.renderer.ActionHandler

// ─────────────────────────────────────────────
// CINEMA TOP APP BAR
// Exact match: <nav class="bg-neutral-950/60 backdrop-blur-xl fixed top-0 h-16">
//   [movie icon + CINEMA text in red] [search button]
// ─────────────────────────────────────────────

@Composable
fun CinemaTopBar(
    navController: NavController,
    actionHandler: ActionHandler,
    navbarConfig: NavbarConfig? = null,
) {
    // bg-neutral-950/60 backdrop-blur-xl
    // In Compose: we layer a semi-transparent dark background
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp) // h-16
            .background(Color(0xFF0A0A0A).copy(alpha = 0.60f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Logo: scale-105 active:scale-95 cursor-pointer
            CinemaLogoComponent(onClick = { navController.navigate("/home") })

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // Search button: text-neutral-400 hover:opacity-80
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .cinemaPressable(
                            pressScale = CinemaAnimationSpecs.PRESS_SCALE_NORMAL,
                            onClick = {
                                navbarConfig?.topBar?.actions
                                    ?.find { it.id == "topbar_search" }
                                    ?.action?.let { actionHandler.handle(it) }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF737373), // neutral-400
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// CINEMA BOTTOM NAV BAR
// Exact match: <nav class="fixed bottom-0 h-20 bg-neutral-950/80 backdrop-blur-2xl">
//   4 items: icon + label (10px Inter uppercase tracking-widest)
//   Active: text-red-600 scale-110
//   Inactive: text-neutral-500
// ─────────────────────────────────────────────

@Composable
fun CinemaBottomNavBar(
    navController: NavController,
    actionHandler: ActionHandler,
    navbarConfig: NavbarConfig? = null,
) {
    val bottomNav = navbarConfig?.bottomNav ?: return
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)          // h-20
            .background(Color(0xFF0A0A0A).copy(alpha = 0.80f)), // neutral-950/80
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bottomNav.items.forEach { item ->
                val isActive = currentRoute == item.route ||
                        currentRoute?.startsWith(item.route.trimEnd('/')) == true

                // Animated color: active=red, inactive=neutral-500
                val color by animateColorAsState(
                    targetValue = if (isActive) Color(0xFFE50914) else Color(0xFF737373),
                    animationSpec = tween(200),
                    label = "nav_item_color_${item.id}",
                )

                // Animated scale: active=scale-110
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (isActive) 1.10f else 1f,
                    animationSpec = tween(200),
                    label = "nav_item_scale_${item.id}",
                )

                CinemaNavItem(
                    item = item,
                    isActive = isActive,
                    color = color,
                    scale = scale,
                    onClick = { actionHandler.handle(item.action) },
                )
            }
        }
    }
}

@Composable
private fun CinemaNavItem(
    item: com.example.sdui.designsystem.models.NavItem,
    isActive: Boolean,
    color: Color,
    scale: Float,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .scale(scale)
            .cinemaPressable(
                pressScale = CinemaAnimationSpecs.PRESS_SCALE_HEAVY, // active:scale-90
                onClick = onClick,
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val iconVector = resolveMaterialIcon(
            if (isActive) item.activeIcon.value else item.icon.value,
            filled = isActive,
        )
        if (iconVector != null) {
            Icon(
                iconVector, contentDescription = item.label,
                tint = color, modifier = Modifier.size(22.dp)
            )
        }

        Spacer(Modifier.height(4.dp))

        // font-['Inter'] text-[10px] uppercase tracking-widest font-medium mt-1
        Text(
            text = item.label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            letterSpacing = 1.5.sp,
        )
    }
}

// ─────────────────────────────────────────────
// CINEMA SCAFFOLD
// Puts it all together: TopBar + content + BottomNav
// Handles the pt-16 pb-24 spacing so content doesn't clip
// ─────────────────────────────────────────────

@Composable
fun CinemaScaffold(
    navController: NavController,
    actionHandler: ActionHandler,
    navbarConfig: NavbarConfig? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF131313)), // bg-background
    ) {
        // Main scrollable content
        // padding-top = 0 for home (hero bleeds under top bar)
        // padding-bottom = 80dp (bottom nav height) + 16dp extra
        content(PaddingValues(bottom = 96.dp))

        // Top bar (fixed, overlays content)
        CinemaTopBar(
            navController = navController,
            actionHandler = actionHandler,
            navbarConfig = navbarConfig,
        )

        // Bottom nav (fixed at bottom)
        CinemaBottomNavBar(
            navController = navController,
            actionHandler = actionHandler,
            navbarConfig = navbarConfig,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

// Modifier extension for alignment
@Composable
private fun CinemaBottomNavBar(
    navController: NavController,
    actionHandler: ActionHandler,
    navbarConfig: NavbarConfig?,
    modifier: Modifier,
) {
    val bottomNav = navbarConfig?.bottomNav ?: return
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(80.dp)
            .background(Color(0xFF0A0A0A).copy(alpha = 0.80f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bottomNav.items.forEach { item ->
                val isActive = currentRoute == item.route
                val color by animateColorAsState(
                    targetValue = if (isActive) Color(0xFFE50914) else Color(0xFF737373),
                    animationSpec = tween(200), label = "nc_${item.id}",
                )
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (isActive) 1.10f else 1f,
                    animationSpec = tween(200), label = "ns_${item.id}",
                )
                CinemaNavItem(
                    item = item, isActive = isActive, color = color, scale = scale,
                    onClick = { actionHandler.handle(item.action) })
            }
        }
    }
}
