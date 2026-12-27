package dev.autumn852.kit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import dev.autumn852.kit.ui.screens.WelcomeOverlay
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.autumn852.kit.data.Settings
import dev.autumn852.kit.ui.screens.FoxScreen
import dev.autumn852.kit.ui.screens.MealScreen
import dev.autumn852.kit.ui.screens.OnboardingScreen
import dev.autumn852.kit.ui.screens.SettingsScreen
import dev.autumn852.kit.ui.screens.TodayScreen
import dev.autumn852.kit.ui.theme.KitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { KitTheme { KitRoot() } }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("fox", "Fox", Icons.Rounded.Pets),
    Tab("today", "Today", Icons.Rounded.Today),
    Tab("settings", "Settings", Icons.Rounded.Settings),
)

@Composable
private fun KitRoot(vm: KitViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings
    // Read the date fresh every time the app comes back, so a new day shows as a new day.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.onAppResumed()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // A Surface sets the text color for everything inside it, so text is readable in dark mode too.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        when {
            s == null -> Box(Modifier.fillMaxSize())
            !s.onboarded -> OnboardingScreen(vm)
            // Updated from an older version: ask only the new questions, keep the fox and the logs.
            s.onboardingVersion < Settings.CURRENT_ONBOARDING -> OnboardingScreen(vm, catchUp = true)
            else -> MainScaffold(vm)
        }
        // After the first welcome questions: a short hello from the fox, then home fades in underneath.
        val welcome by vm.welcome.collectAsStateWithLifecycle()
        var shown by remember { mutableStateOf<WelcomeInfo?>(null) }
        if (welcome != null) shown = welcome
        AnimatedVisibility(visible = welcome != null, enter = fadeIn(tween(250)), exit = fadeOut(tween(700))) {
            shown?.let { WelcomeOverlay(it, onDone = { vm.closeWelcome() }) }
        }
    }
}

@Composable
private fun MainScaffold(vm: KitViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (route != "meal") {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "fox", modifier = Modifier.padding(padding)) {
            composable("fox") { FoxScreen(vm, snackbar, onMeal = { nav.navigate("meal") { launchSingleTop = true } }) }
            composable("today") { TodayScreen(vm) }
            composable("settings") { SettingsScreen(vm) }
            composable("meal") { MealScreen(vm, onDone = { nav.popBackStack() }) }
        }
    }
}
