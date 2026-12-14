package com.example.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/**
 * Distinct per-screen & per-list entrance motion presets.
 * All motion runs purely on a single Animatable + GPU graphicsLayer so lazy lists stay 60fps.
 */
enum class EntranceStyle {
    RISE_UP,
    SLIDE_START,
    SLIDE_END,
    ZOOM_POP,
    DECK_DROP,
    GLIDE_GENTLE,
    PODIUM_RISE
}

/**
 * Lightweight GPU-only staggered item entrance.
 * Stagger delay is capped at index <= 6 (~156ms max) so fast scrolling never feels sticky.
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    style: EntranceStyle = EntranceStyle.RISE_UP,
    triggerKey: Any? = Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val progress = remember(triggerKey) { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        val clampedDelay = (index.coerceIn(0, 6) * 24).toLong()
        if (clampedDelay > 0L) delay(clampedDelay)
        val spec = when (style) {
            EntranceStyle.ZOOM_POP, EntranceStyle.PODIUM_RISE -> spring<Float>(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            )
            else -> tween<Float>(
                durationMillis = 260,
                easing = FastOutSlowInEasing
            )
        }
        progress.animateTo(1f, animationSpec = spec)
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            val inv = (1f - p).coerceAtLeast(0f)
            alpha = p.coerceIn(0f, 1f)
            when (style) {
                EntranceStyle.RISE_UP -> {
                    translationY = 24f * density * inv
                }
                EntranceStyle.SLIDE_START -> {
                    translationX = -26f * density * inv
                    val s = 0.97f + (0.03f * p)
                    scaleX = s
                    scaleY = s
                }
                EntranceStyle.SLIDE_END -> {
                    translationX = 30f * density * inv
                }
                EntranceStyle.ZOOM_POP -> {
                    val s = 0.92f + (0.08f * p)
                    scaleX = s
                    scaleY = s
                }
                EntranceStyle.DECK_DROP -> {
                    translationY = -18f * density * inv
                    val s = 0.97f + (0.03f * p)
                    scaleX = s
                    scaleY = s
                }
                EntranceStyle.GLIDE_GENTLE -> {
                    translationY = 14f * density * inv
                }
                EntranceStyle.PODIUM_RISE -> {
                    translationY = 32f * density * inv
                    val s = 0.95f + (0.05f * p)
                    scaleX = s
                    scaleY = s
                }
            }
        }
    ) {
        content()
    }
}

/**
 * Single-shot hero / screen entrance wrapper with zero stagger delay.
 */
@Composable
fun ScreenEnterMotion(
    style: EntranceStyle,
    triggerKey: Any? = Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    StaggeredEntrance(
        index = 0,
        style = style,
        triggerKey = triggerKey,
        modifier = modifier,
        content = content
    )
}

/**
 * Centralized screen, tab, folder, onboarding, and test-phase transitions
 * so every screen in AceYourExam has its own distinct, smooth choreography.
 */
object AppRouteTransitions {

    fun tabTransition(fromIndex: Int, toIndex: Int): ContentTransform {
        val dir = if (toIndex >= fromIndex) 1 else -1
        val enter: EnterTransition = when (toIndex) {
            0 -> // Home: crisp horizon return with gentle scale-up
                slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * (it / 4) } +
                    scaleIn(tween(240, easing = LinearOutSlowInEasing), initialScale = 0.97f) +
                    fadeIn(tween(200))
            1 -> // Focus: serene Zen vertical float + depth reveal
                slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 10 } +
                    scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.96f) +
                    fadeIn(tween(230))
            2 -> // World Leaderboard: energetic stage rise + directional slide
                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * (it / 5) } +
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 14 } +
                    fadeIn(tween(210))
            3 -> // Chat: snappy messenger slide
                slideInHorizontally(tween(210, easing = FastOutSlowInEasing)) { dir * (it / 3) } +
                    fadeIn(tween(170))
            else -> // You Profile: tactile card expand + gentle lift
                scaleIn(
                    spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.94f
                ) + fadeIn(tween(220))
        }
        val exit: ExitTransition = slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) {
            -dir * (it / 6)
        } + fadeOut(tween(150))

        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun folderDepthTransition(goingDeeper: Boolean): ContentTransform {
        val enter = if (goingDeeper) {
            slideInHorizontally(tween(250, easing = FastOutSlowInEasing)) { (it / 3) } +
                scaleIn(tween(250, easing = FastOutSlowInEasing), initialScale = 0.96f) +
                fadeIn(tween(210))
        } else {
            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -(it / 3) } +
                scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.98f) +
                fadeIn(tween(200))
        }
        val exit = if (goingDeeper) {
            slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -(it / 5) } +
                scaleOut(tween(200), targetScale = 0.95f) +
                fadeOut(tween(160))
        } else {
            slideOutHorizontally(tween(210, easing = FastOutSlowInEasing)) { (it / 3) } +
                fadeOut(tween(170))
        }
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun folderLayerEnter(): EnterTransition =
        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 2 } +
            scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.97f) +
            fadeIn(tween(210))

    fun folderLayerExit(): ExitTransition =
        slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 2 } +
            fadeOut(tween(170))

    fun secondaryRouteTransition(routeKey: String): ContentTransform {
        val enter: EnterTransition = when (routeKey) {
            "MOCK_TEST" ->
                scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.94f) +
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 12 } +
                    fadeIn(tween(210))
            "SET_TARGET", "WIDGETS_HUB" ->
                slideInVertically(
                    spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
                ) { it / 4 } + fadeIn(tween(220))
            "ATTEMPTED_TESTS", "SAVED_QUESTIONS" ->
                slideInHorizontally(tween(250, easing = FastOutSlowInEasing)) { it / 3 } +
                    scaleIn(tween(250), initialScale = 0.97f) +
                    fadeIn(tween(200))
            "NOTICE_BOARD", "VIDEO_SESSIONS" ->
                slideInVertically(tween(260, easing = FastOutSlowInEasing)) { -it / 10 } +
                    scaleIn(tween(260), initialScale = 0.96f) +
                    fadeIn(tween(210))
            "USER_PROFILE" ->
                scaleIn(
                    spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.92f
                ) + fadeIn(tween(210))
            "SUPPORT", "FOLLOW_US", "FAQS" ->
                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 12 } +
                    fadeIn(tween(220))
            else ->
                slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } +
                    fadeIn(tween(200))
        }
        val exit: ExitTransition = fadeOut(tween(170)) + scaleOut(tween(170), targetScale = 0.98f)
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun onboardingStepTransition(goingForward: Boolean): ContentTransform {
        val dir = if (goingForward) 1 else -1
        val enter = slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { dir * (it / 2) } +
            fadeIn(tween(220))
        val exit = slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -dir * (it / 4) } +
            fadeOut(tween(170))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun mockTestPhaseTransition(): ContentTransform {
        val enter = scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.96f) +
            slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 18 } +
            fadeIn(tween(220))
        val exit = fadeOut(tween(170)) + scaleOut(tween(170), targetScale = 0.98f)
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }
}
