package ovh.battistella.sillon.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.navigation.NavBackStackEntry

private typealias Scope = AnimatedContentTransitionScope<NavBackStackEntry>

internal object Motion {
    private const val PLAYER_MS = 320
    private const val PAGE_MS = 240
    private const val FADE_MS = 160

    private val stay = fadeOut(tween(1, delayMillis = PLAYER_MS))
    private val tabs = setOf(Routes.LISTEN, Routes.PLAYLISTS, Routes.SEARCH)

    private val Scope.from get() = initialState.destination.route
    private val Scope.to get() = targetState.destination.route
    private val Scope.betweenTabs get() = from in tabs && to in tabs

    fun enter(scope: Scope): EnterTransition = when {
        scope.to == Routes.PLAYER -> slideInVertically(tween(PLAYER_MS, easing = FastOutSlowInEasing)) { it }
        scope.betweenTabs || scope.from == Routes.PLAYER -> fadeIn(tween(FADE_MS))
        else -> slideInHorizontally(tween(PAGE_MS, easing = FastOutSlowInEasing)) { it / 8 } + fadeIn(tween(PAGE_MS))
    }

    fun exit(scope: Scope): ExitTransition = when {
        scope.to == Routes.PLAYER || scope.from == Routes.PLAYER -> stay
        else -> fadeOut(tween(FADE_MS))
    }

    fun popEnter(scope: Scope): EnterTransition = when (scope.from) {
        Routes.PLAYER -> EnterTransition.None
        else -> fadeIn(tween(FADE_MS))
    }

    fun popExit(scope: Scope): ExitTransition = when {
        scope.from == Routes.PLAYER -> slideOutVertically(tween(PLAYER_MS, easing = FastOutSlowInEasing)) { it }
        scope.betweenTabs -> fadeOut(tween(FADE_MS))
        else -> slideOutHorizontally(tween(PAGE_MS, easing = FastOutSlowInEasing)) { it / 8 } + fadeOut(tween(PAGE_MS))
    }
}
