package com.example.sdui.cinema.animations

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput

// ─────────────────────────────────────────────
// ANIMATION SPECS
// All animation constants derived from the HTML transitions:
//   transition-transform duration-200   → 200ms spring
//   transition-transform duration-500   → 500ms spring (card hover scale)
//   transition-opacity                  → 300ms fade
//   active:scale-95 / active:scale-90   → press scale
//   group-hover:scale-110               → hover scale
//   group-hover:opacity-100             → reveal overlay
// ─────────────────────────────────────────────

object CinemaAnimationSpecs {

    // ── Easing curves ────────────────────────────────────────────────────
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    // ── Duration tokens ──────────────────────────────────────────────────
    const val SHORT1 = 50
    const val SHORT2 = 100
    const val SHORT3 = 150
    const val SHORT4 = 200  // transition-transform duration-200
    const val MEDIUM1 = 250
    const val MEDIUM2 = 300 // transition-opacity
    const val MEDIUM3 = 350
    const val MEDIUM4 = 400
    const val LONG1 = 450
    const val LONG2 = 500   // group-hover:scale-110 duration-500
    const val EXTRA_LONG = 700

    // ── Card press (active:scale-95 / active:scale-90) ───────────────────
    val pressScale = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessHigh,
    )
    const val PRESS_SCALE_NORMAL = 0.95f  // active:scale-95
    const val PRESS_SCALE_HEAVY = 0.90f  // active:scale-90
    const val PRESS_SCALE_BENTO = 0.98f  // active:scale-[0.98]

    // ── Card hover scale (group-hover:scale-110 duration-500) ────────────
    val hoverScale = tween<Float>(durationMillis = LONG2, easing = EmphasizedEasing)
    const val HOVER_SCALE_CARD = 1.10f

    // ── Enter animations ─────────────────────────────────────────────────
    val fadeInSpec = tween<Float>(durationMillis = MEDIUM2, easing = StandardEasing)
    val slideUpSpec = tween<Float>(durationMillis = MEDIUM4, easing = EmphasizedDecelerate)

    // ── Stagger ──────────────────────────────────────────────────────────
    const val STAGGER_DELAY_CAROUSEL = 80   // ms between each card entering
    const val STAGGER_DELAY_GRID = 100

    // ── Screen transitions ───────────────────────────────────────────────
    val screenEnterTransition: EnterTransition =
        fadeIn(tween(MEDIUM3)) + slideInVertically(
            initialOffsetY = { it / 12 },
            animationSpec = tween(MEDIUM4, easing = EmphasizedDecelerate),
        )
    val screenExitTransition: ExitTransition =
        fadeOut(tween(MEDIUM1))
}

// ─────────────────────────────────────────────
// PRESSABLE MODIFIER
// Matches HTML: active:scale-95 transition-transform duration-200
// ─────────────────────────────────────────────

@Composable
fun Modifier.cinemaPressable(
    pressScale: Float = CinemaAnimationSpecs.PRESS_SCALE_NORMAL,
    onClick: () -> Unit,
): Modifier {
    val scale = remember { Animatable(1f) }
    return this
        .scale(scale.value)
        .pointerInput(onClick) {
            detectTapGestures(
                onPress = {
                    scale.animateTo(pressScale, CinemaAnimationSpecs.pressScale)
                    tryAwaitRelease()
                    scale.animateTo(1f, CinemaAnimationSpecs.pressScale)
                },
                onTap = { onClick() },
            )
        }
}

// ─────────────────────────────────────────────
// CARD HOVER SCALE
// Matches HTML: group-hover:scale-110 transition-transform duration-500
// In Compose, "hover" = pressed/focused state for touch
// We animate on interactionSource press/focus
// ─────────────────────────────────────────────

@Composable
fun rememberCardHoverScale(
    interactionSource: androidx.compose.foundation.interaction.InteractionSource,
    targetScale: Float = CinemaAnimationSpecs.HOVER_SCALE_CARD,
): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) targetScale else 1f,
        animationSpec = CinemaAnimationSpecs.hoverScale,
        label = "card_hover_scale",
    )
    return scale
}

// ─────────────────────────────────────────────
// STAGGER ENTER ANIMATION
// Each child fades + slides in with a delay offset
// ─────────────────────────────────────────────

@Composable
fun StaggeredItem(
    index: Int,
    delayMs: Int = CinemaAnimationSpecs.STAGGER_DELAY_CAROUSEL,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index.toLong() * delayMs)
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(CinemaAnimationSpecs.MEDIUM2)) +
                slideInHorizontally(
                    initialOffsetX = { 40 },
                    animationSpec = tween(
                        CinemaAnimationSpecs.MEDIUM4,
                        easing = CinemaAnimationSpecs.EmphasizedDecelerate
                    ),
                ),
    ) {
        content()
    }
}

// ─────────────────────────────────────────────
// HERO ENTER ANIMATION
// The hero content (badge + title + description + buttons) slides up on load
// Background image fades in
// ─────────────────────────────────────────────

@Composable
fun HeroContentAnimated(
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100) // slight delay after screen appears
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(CinemaAnimationSpecs.MEDIUM3)) +
                slideInVertically(
                    initialOffsetY = { 60 },
                    animationSpec = tween(
                        CinemaAnimationSpecs.LONG2,
                        easing = CinemaAnimationSpecs.EmphasizedDecelerate,
                    ),
                ),
    ) {
        content()
    }
}

// ─────────────────────────────────────────────
// REVEAL PLAY OVERLAY
// Matches HTML: opacity-0 group-hover:opacity-100 transition-opacity
// In Compose: show on pressed/focused
// ─────────────────────────────────────────────

@Composable
fun rememberRevealAlpha(
    interactionSource: androidx.compose.foundation.interaction.InteractionSource,
): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(CinemaAnimationSpecs.MEDIUM2),
        label = "reveal_alpha",
    )
    return alpha
}

// ─────────────────────────────────────────────
// PROGRESS BAR ANIMATED FILL
// Animates the progress bar width on first composition
// ─────────────────────────────────────────────

@Composable
fun rememberAnimatedProgress(targetProgress: Float): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(targetProgress) {
        progress.animateTo(
            targetValue = targetProgress,
            animationSpec = tween(
                durationMillis = CinemaAnimationSpecs.LONG2,
                easing = CinemaAnimationSpecs.EmphasizedDecelerate,
                delayMillis = CinemaAnimationSpecs.MEDIUM2,
            ),
        )
    }
    return progress.value
}

// ─────────────────────────────────────────────
// NAVBAR ACTIVE COLOR ANIMATION
// Matches HTML: transition-colors / transition-all
// ─────────────────────────────────────────────

@Composable
fun animatedNavColor(
    isActive: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    inactiveColor: androidx.compose.ui.graphics.Color,
): androidx.compose.ui.graphics.Color {
    return animateColorAsState(
        targetValue = if (isActive) activeColor else inactiveColor,
        animationSpec = tween(CinemaAnimationSpecs.SHORT4),
        label = "nav_color",
    ).value
}

// ─────────────────────────────────────────────
// SCALE ACTIVE ANIMATION
// Matches HTML: scale-110 on active nav item
// ─────────────────────────────────────────────

@Composable
fun animatedNavScale(isActive: Boolean): Float {
    return animateFloatAsState(
        targetValue = if (isActive) 1.1f else 1f,
        animationSpec = tween(CinemaAnimationSpecs.SHORT4),
        label = "nav_scale",
    ).value
}

// ─────────────────────────────────────────────
// BENTO CARD PRESS
// Matches HTML: active:scale-[0.98] transition-transform
// ─────────────────────────────────────────────

@Composable
fun Modifier.bentoPressable(onClick: () -> Unit): Modifier =
    cinemaPressable(pressScale = CinemaAnimationSpecs.PRESS_SCALE_BENTO, onClick = onClick)

// ─────────────────────────────────────────────
// PAGE TRANSITION
// Applied to each screen when navigating
// ─────────────────────────────────────────────

fun navEnterTransition(): EnterTransition = CinemaAnimationSpecs.screenEnterTransition
fun navExitTransition(): ExitTransition = CinemaAnimationSpecs.screenExitTransition

// ─────────────────────────────────────────────
// LOGO SCALE ANIMATION
// Matches HTML: scale-105 active:scale-95 transition-transform duration-200
// ─────────────────────────────────────────────

@Composable
fun Modifier.logoInteraction(onClick: () -> Unit): Modifier {
    val scale = remember { Animatable(1.05f) } // starts at scale-105
    return this
        .scale(scale.value)
        .pointerInput(onClick) {
            detectTapGestures(
                onPress = {
                    scale.animateTo(0.95f, spring(stiffness = Spring.StiffnessHigh))
                    tryAwaitRelease()
                    scale.animateTo(1.05f, spring(stiffness = Spring.StiffnessMedium))
                },
                onTap = { onClick() },
            )
        }
}
