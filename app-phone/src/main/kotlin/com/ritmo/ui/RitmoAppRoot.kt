package com.ritmo.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ritmo.BuildConfig
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.ThemeRegistry
import com.ritmo.ui.daynight.rememberIsNight
import com.ritmo.ui.home.HomeRoute
import com.ritmo.ui.menu.MenuRoute
import com.ritmo.ui.navigation.LiveNavigationRoute
import com.ritmo.ui.navigation.NavigationRoute
import com.ritmo.ui.onboarding.OnboardingRoute
import com.ritmo.ui.route.RoutePreviewRoute
import com.ritmo.ui.search.SearchRoute
import kotlinx.serialization.Serializable

@Serializable data object OnboardingDest

@Serializable data object HomeDest

@Serializable data class NavigationDest(val destination: String)

@Serializable data class MenuDest(val navigating: Boolean)

@Serializable data object SearchDest

@Serializable data object RoutePreviewDest

@Serializable data class LiveNavigationDest(val simulate: Boolean)

/** Applies the chosen theme (with automatic day/night) and hosts the phone screens. */
@Composable
fun RitmoAppRoot(themes: ThemeRegistry, appViewModel: AppViewModel = hiltViewModel()) {
    val settings = appViewModel.settings.collectAsStateWithLifecycle().value ?: return
    val spec = themes[settings.themeId]
    val isNight = rememberIsNight(settings.dayNightMode)

    SystemBarsFollowTheme(spec.variant(isNight).colors.isDark)
    RitmoTheme(spec, isNight) {
        val nav = rememberNavController()
        // Fixed at first composition: changing the start destination later would reset the back stack.
        val start: Any = remember { if (settings.onboardingDone) HomeDest else OnboardingDest }
        NavHost(navController = nav, startDestination = start) {
            composable<OnboardingDest> {
                OnboardingRoute(onDone = {
                    appViewModel.completeOnboarding()
                    nav.navigate(HomeDest) { popUpTo(OnboardingDest) { inclusive = true } }
                })
            }
            composable<HomeDest> {
                val recent by appViewModel.recent.collectAsStateWithLifecycle()
                val position by appViewModel.position.collectAsStateWithLifecycle()
                HomeRoute(
                    settings = settings,
                    recent = recent,
                    position = position,
                    onToggleTraffic = { appViewModel.setShowTraffic(!settings.showTraffic) },
                    onOpenMenu = { nav.navigate(MenuDest(navigating = false)) },
                    onSearch = { nav.navigate(SearchDest) },
                    onPlace = { place ->
                        appViewModel.planTo(place)
                        nav.navigate(RoutePreviewDest)
                    },
                    onStartNavigation = { destination -> nav.navigate(NavigationDest(destination)) },
                )
            }
            composable<SearchDest> {
                SearchRoute(
                    onBack = { nav.popBackStack() },
                    onChosen = { nav.navigate(RoutePreviewDest) { popUpTo(HomeDest) } },
                )
            }
            composable<RoutePreviewDest> {
                RoutePreviewRoute(
                    showSimulate = true,
                    onBack = { nav.popBackStack() },
                    onStart = { simulate -> nav.navigate(LiveNavigationDest(simulate)) { popUpTo(HomeDest) } },
                )
            }
            composable<LiveNavigationDest> {
                LiveNavigationRoute(
                    spokenInstructions = settings.spokenInstructions,
                    showTraffic = settings.showTraffic,
                    onToggleSound = { appViewModel.setSpokenInstructions(!settings.spokenInstructions) },
                    onOpenMenu = { nav.navigate(MenuDest(navigating = true)) },
                    onStop = { nav.popBackStack(HomeDest, inclusive = false) },
                )
            }
            composable<NavigationDest> { entry ->
                NavigationRoute(
                    destination = entry.toRoute<NavigationDest>().destination,
                    spokenInstructions = settings.spokenInstructions,
                    showTraffic = settings.showTraffic,
                    showDemoControls = BuildConfig.DEBUG,
                    onToggleSound = { appViewModel.setSpokenInstructions(!settings.spokenInstructions) },
                    onOpenMenu = { nav.navigate(MenuDest(navigating = true)) },
                    onStop = { nav.popBackStack(HomeDest, inclusive = false) },
                )
            }
            composable<MenuDest> { entry ->
                MenuRoute(
                    themes = themes.themes,
                    settings = settings,
                    navigating = entry.toRoute<MenuDest>().navigating,
                    appViewModel = appViewModel,
                    onClose = { nav.popBackStack() },
                    onStopNavigation = { nav.popBackStack(HomeDest, inclusive = false) },
                )
            }
        }
    }
}

/** Light or dark status and navigation bar icons, matching the active theme variant. */
@Composable
private fun SystemBarsFollowTheme(isDark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(isDark) {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (isDark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
