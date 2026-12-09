package io.github.ghostedlol.ultilauncher.ui.theme

import android.content.ContentResolver
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Central motion tokens. Calm and flat: no bounce, ease-out curves.
 *
 * Compose animations (animate*AsState, AnimatedVisibility, animate, pager scrolls) already read the
 * system "Animator duration scale" through the window recomposer, so with "Remove animations" they
 * snap. [reduceMotion] is for code that decides on its own (custom frame loops).
 */
object Motion {
    /** Emphasised decelerate from the mockups (`cubic-bezier(.2,.9,.15,1)`). */
    val Emphasized = CubicBezierEasing(0.2f, 0.9f, 0.15f, 1f)

    const val EXPAND_MS = 550
    const val SHADE_MS = 320
    const val PAGE_MS = 450
    const val FADE_IN_MS = 150
    const val FADE_OUT_MS = 120

    /** Tile expand / collapse and the home content scaling away behind it. */
    fun <T> expand(): FiniteAnimationSpec<T> = tween(EXPAND_MS, easing = Emphasized)

    /** Swiping between pages and the Claude tab pager. */
    fun <T> page(): FiniteAnimationSpec<T> = tween(PAGE_MS)

    /** Quick panel settle after a drag or fling. */
    fun <T> shade(): FiniteAnimationSpec<T> = tween(SHADE_MS, easing = Emphasized)

    /** Tab bar changes (reorder, selection). */
    fun <T> tabBar(): FiniteAnimationSpec<T> = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)

    /** Tiles settling into a grid cell while dragging; a spring so it can retarget mid-flight. */
    fun <T> dragSnap(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, visibilityThreshold)

    /** True when the system animator duration scale is 0 ("Remove animations"). */
    fun reduceMotion(animatorDurationScale: Float): Boolean = animatorDurationScale <= 0f

    /** Reads the system animator duration scale; 1 when unset. */
    fun animatorScale(resolver: ContentResolver): Float =
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
}
