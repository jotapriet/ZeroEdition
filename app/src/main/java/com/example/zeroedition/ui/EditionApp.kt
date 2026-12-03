package com.example.zeroedition.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import androidx.navigation.toRoute
import com.example.zeroedition.domain.model.UserSettings
import com.example.zeroedition.ui.components.EmptyState
import com.example.zeroedition.ui.components.NewsSkeletons
import com.example.zeroedition.ui.model.*
import com.example.zeroedition.ui.screens.*
import com.example.zeroedition.ui.theme.EditionTheme
import com.example.zeroedition.ui.update.AppUpdateDialog
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable data object Edition
@Serializable data object Saved
@Serializable data object Sources
@Serializable data object Settings
@Serializable data object HiddenNewsRoute
@Serializable data class Reader(val id: String)
@Serializable data class CoverageRoute(val articleId: String, val topicId: String? = null)

@Composable fun EditionApp(hub: HubViewModel, updates: AppUpdateViewModel) {
    val updateState by updates.state.collectAsStateWithLifecycle()
    val state by hub.state.collectAsStateWithLifecycle()
    val notice by hub.notice.collectAsStateWithLifecycle()
    val settings = (state as? HubState.Ready)?.preferences?.settings ?: UserSettings()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(notice?.id) {
        val current = notice ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(current.message,
            actionLabel = if (current.undo != null) "Deshacer" else null,
            withDismissAction = current.undo != null,
            duration = if (current.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) current.undo?.let(hub::restoreHidden)
        hub.dismissNotice(current.id)
    }
    EditionTheme(settings) {
        Surface(Modifier.fillMaxSize()) {
            Scaffold(snackbarHost = {
                if ((state as? HubState.Ready)?.preferences?.onboardingCompleted != true) SnackbarHost(snackbar)
            }, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (val current = state) {
                        HubState.Loading -> Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Text("Preparando tu edición", style = MaterialTheme.typography.headlineSmall)
                            NewsSkeletons()
                        }
                        is HubState.Error -> Box(Modifier.safeDrawingPadding()) { EmptyState("No se pudo preparar la edición", current.message, "Reintentar", hub::retry) }
                        is HubState.Ready -> {
                            val onboardingBusy by hub.onboardingBusy.collectAsStateWithLifecycle()
                            if (!current.preferences.onboardingCompleted) OnboardingScreen(current.topics,
                                current.sources.map { it.language }.distinct().sorted(), onboardingBusy, hub::finishOnboarding)
                            else {
                                MainNavigation(hub, current, snackbar, updates, updateState)
                                if (updateState.showDialog) AppUpdateDialog(updateState, updates)
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun MainNavigation(hub: HubViewModel, data: HubState.Ready, snackbar: SnackbarHostState,
    updates: AppUpdateViewModel, updateState: AppUpdateState) {
    val nav = rememberNavController()
    var pendingEditionScroll by rememberSaveable { mutableStateOf(false) }
    val openEdition: () -> Unit = {
        pendingEditionScroll = true
        // Return to the existing start destination instead of restoring a saved tab stack.
        if (nav.currentDestination?.hasRoute<Edition>() != true) {
            if (!nav.popBackStack<Edition>(inclusive = false, saveState = true)) {
                nav.navigate(Edition) { launchSingleTop = true }
            }
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val reader = destination?.hasRoute<Reader>() == true
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, contentWindowInsets = WindowInsets(0, 0, 0, 0), bottomBar = {
        if (!reader) NavigationBar {
            NavigationBarItem(selected = destination?.hasRoute<Edition>() != false || destination?.hasRoute<CoverageRoute>() == true, onClick = openEdition,
                icon = { Icon(Icons.AutoMirrored.Outlined.Article, null) }, label = { Text("Edición") })
            NavigationBarItem(selected = destination?.hasRoute<Saved>() == true, onClick = {
                nav.navigate(Saved) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
            }, icon = { Icon(Icons.Outlined.BookmarkBorder, null) }, label = { Text("Guardados") })
            NavigationBarItem(selected = destination?.hasRoute<Sources>() == true, onClick = {
                nav.navigate(Sources) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
            }, icon = { Icon(Icons.Outlined.RssFeed, null) }, label = { Text("Fuentes") })
            NavigationBarItem(selected = destination?.hasRoute<Settings>() == true || destination?.hasRoute<HiddenNewsRoute>() == true, onClick = {
                if (destination?.hasRoute<HiddenNewsRoute>() == true) nav.popBackStack<Settings>(inclusive = false)
                else nav.navigate(Settings) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
            }, icon = { Icon(Icons.Outlined.Tune, null) }, label = { Text("Ajustes") })
        }
    }) { padding ->
        NavHost(navController = nav, startDestination = Edition, modifier = Modifier.fillMaxSize().padding(padding)) {
            composable<Edition> {
                val vm: NewsListViewModel = koinViewModel(parameters = { parametersOf(false) })
                NewsListScreen(false, vm, hub, data, onOpen = { nav.navigate(Reader(it)) }, onSources = { nav.navigate(Sources) { launchSingleTop = true } }, onEdition = openEdition,
                    scrollToTop = pendingEditionScroll, onScrolledToTop = { pendingEditionScroll = false },
                    onCoverage = { id, topic -> nav.navigate(CoverageRoute(id, topic)) })
            }
            composable<Saved> {
                val vm: NewsListViewModel = koinViewModel(parameters = { parametersOf(true) })
                NewsListScreen(true, vm, hub, data, onOpen = { nav.navigate(Reader(it)) }, onSources = { nav.navigate(Sources) { launchSingleTop = true } }, onEdition = openEdition)
            }
            composable<Sources> { SourcesScreen(data, hub) }
            composable<Settings> { SettingsScreen(data, hub, updateState, { updates.check() }, updates::show) { nav.navigate(HiddenNewsRoute) { launchSingleTop = true } } }
            composable<HiddenNewsRoute> {
                val vm: HiddenNewsViewModel = koinViewModel()
                HiddenNewsScreen(vm, hub) { nav.popBackStack() }
            }
            composable<CoverageRoute> { backStack ->
                val route = backStack.toRoute<CoverageRoute>()
                val vm: CoverageViewModel = koinViewModel(parameters = { parametersOf(com.example.zeroedition.domain.model.CoverageQuery(route.articleId, route.topicId)) })
                CoverageScreen(vm, onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Reader(it)) })
            }
            composable<Reader> { backStack ->
                val route = backStack.toRoute<Reader>()
                val vm: ReaderViewModel = koinViewModel(parameters = { parametersOf(route.id) })
                ReaderScreen(vm, hub, data.preferences.settings) { nav.popBackStack() }
            }
        }
    }
}
