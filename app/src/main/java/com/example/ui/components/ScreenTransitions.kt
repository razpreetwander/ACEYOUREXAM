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
    val progress = remember(triggerKey) { Animatable(0.75f) }

    LaunchedEffect(triggerKey) {
        if (progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            val inv = (1f - p).coerceAtLeast(0f)
            alpha = (0.75f + (0.25f * p)).coerceIn(0f, 1f)
            when (style) {
                EntranceStyle.RISE_UP, EntranceStyle.GLIDE_GENTLE, EntranceStyle.PODIUM_RISE -> {
                    translationY = 10f * density * inv
                }
                EntranceStyle.SLIDE_START -> {
                    translationX = -10f * density * inv
                }
                EntranceStyle.SLIDE_END -> {
                    translationX = 10f * density * inv
                }
                EntranceStyle.ZOOM_POP -> {
                    val s = 0.97f + (0.03f * p)
                    scaleX = s
                    scaleY = s
                }
                EntranceStyle.DECK_DROP -> {
                    translationY = -8f * density * inv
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
            0 ->
                slideInHorizontally(tween(130, easing = FastOutSlowInEasing)) { dir * (it / 5) } +
                    fadeIn(tween(110))
            1 ->
                slideInVertically(tween(130, easing = FastOutSlowInEasing)) { it / 12 } +
                    fadeIn(tween(110))
            2 ->
                slideInHorizontally(tween(130, easing = FastOutSlowInEasing)) { dir * (it / 5) } +
                    fadeIn(tween(110))
            3 ->
                slideInHorizontally(tween(120, easing = FastOutSlowInEasing)) { dir * (it / 4) } +
                    fadeIn(tween(100))
            else ->
                scaleIn(tween(130, easing = FastOutSlowInEasing), initialScale = 0.96f) +
                    fadeIn(tween(110))
        }
        val exit: ExitTransition = slideOutHorizontally(tween(100, easing = FastOutSlowInEasing)) {
            -dir * (it / 6)
        } + fadeOut(tween(90))

        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun folderDepthTransition(goingDeeper: Boolean): ContentTransform {
        val enter = if (goingDeeper) {
            slideInHorizontally(tween(130, easing = FastOutSlowInEasing)) { (it / 5) } +
                fadeIn(tween(110))
        } else {
            slideInHorizontally(tween(120, easing = FastOutSlowInEasing)) { -(it / 5) } +
                fadeIn(tween(100))
        }
        val exit = if (goingDeeper) {
            slideOutHorizontally(tween(100, easing = FastOutSlowInEasing)) { -(it / 6) } +
                fadeOut(tween(85))
        } else {
            slideOutHorizontally(tween(110, easing = FastOutSlowInEasing)) { (it / 5) } +
                fadeOut(tween(90))
        }
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun folderLayerEnter(): EnterTransition =
        slideInHorizontally(tween(140, easing = FastOutSlowInEasing)) { it / 4 } +
            fadeIn(tween(110))

    fun folderLayerExit(): ExitTransition =
        slideOutHorizontally(tween(110, easing = FastOutSlowInEasing)) { it / 4 } +
            fadeOut(tween(90))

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
                slideInVertically(tween(130, easing = FastOutSlowInEasing)) { -it / 12 } +
                    fadeIn(tween(110))
            "USER_PROFILE" ->
                scaleIn(tween(130, easing = FastOutSlowInEasing), initialScale = 0.96f) +
                    fadeIn(tween(110))
            "SUPPORT", "FOLLOW_US", "FAQS" ->
                slideInVertically(tween(120, easing = FastOutSlowInEasing)) { it / 14 } +
                    fadeIn(tween(110))
            else ->
                slideInHorizontally(tween(120, easing = FastOutSlowInEasing)) { it / 5 } +
                    fadeIn(tween(100))
        }
        val exit: ExitTransition = fadeOut(tween(90))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun onboardingStepTransition(goingForward: Boolean): ContentTransform {
        val dir = if (goingForward) 1 else -1
        val enter = slideInHorizontally(tween(150, easing = FastOutSlowInEasing)) { dir * (it / 3) } +
            fadeIn(tween(120))
        val exit = slideOutHorizontally(tween(120, easing = FastOutSlowInEasing)) { -dir * (it / 5) } +
            fadeOut(tween(90))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun mockTestPhaseTransition(): ContentTransform {
        val enter = scaleIn(tween(130, easing = FastOutSlowInEasing), initialScale = 0.97f) +
            fadeIn(tween(110))
        val exit = fadeOut(tween(90))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }
}
