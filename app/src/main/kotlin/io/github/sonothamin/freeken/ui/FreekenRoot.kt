package io.github.sonothamin.freeken.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.sonothamin.freeken.ui.developer.DeveloperScreen
import io.github.sonothamin.freeken.ui.log.LogScreen
import io.github.sonothamin.freeken.ui.settings.SettingsScreen

private object Route {
    const val MAIN = "main"
    const val SETTINGS = "settings"
    const val DEVELOPER = "developer"
    const val LOG = "log"
}

@Composable
fun FreekenRoot(vm: CameraViewModel = viewModel()) {
    val nav = rememberNavController()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val developer by vm.developerMode.collectAsStateWithLifecycle()

    LifecycleResumeEffect(vm) {
        vm.autoConnect()
        onPauseOrDispose {}
    }

    // popBackStack on the start destination would leave a blank screen.
    val back: () -> Unit = { nav.popBackStack(Route.MAIN, inclusive = false) }

    NavHost(nav, startDestination = Route.MAIN) {
        composable(Route.MAIN) {
            MainScreen(vm, onSettings = { nav.navigate(Route.SETTINGS) { launchSingleTop = true } })
        }
        composable(Route.SETTINGS) {
            SettingsScreen(
                connection = connection,
                developerMode = developer,
                onDeveloperMode = vm::setDeveloperMode,
                onDisconnect = vm::disconnect,
                onConnectionSettings = { nav.navigate(Route.DEVELOPER) { launchSingleTop = true } },
                onLog = { nav.navigate(Route.LOG) { launchSingleTop = true } },
                onBack = back,
            )
        }
        composable(Route.DEVELOPER) {
            DeveloperScreen(
                initial = config,
                onDismiss = { nav.popBackStack() },
                onSave = {
                    vm.saveConfig(it)
                    nav.popBackStack()
                },
            )
        }
        composable(Route.LOG) { LogScreen(onDismiss = { nav.popBackStack() }) }
    }
}
