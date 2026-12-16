package io.github.sonothamin.freeken.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.ui.developer.DeveloperScreen
import io.github.sonothamin.freeken.ui.settings.SettingsScreen
import io.github.sonothamin.freeken.ui.wifi.WifiPicker

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(vm: CameraViewModel = viewModel()) {
    val connection by vm.connection.collectAsStateWithLifecycle()
    val camera by vm.camera.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val choice by vm.choice.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showDeveloper by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val tabs = listOf(
        R.string.tab_live to Icons.Filled.PlayArrow,
        R.string.tab_media to Icons.AutoMirrored.Filled.List,
        R.string.tab_options to Icons.Filled.Build,
    )

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val battery = camera.battery?.let { " · $it%" }.orEmpty()
                    Text(if (camera.ready) camera.model + battery else stringResource(R.string.app_name))
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        bottomBar = {
            if (camera.ready) {
                NavigationBar {
                    tabs.forEachIndexed { index, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (camera.busy || connection == ConnectionState.Connecting) {
                LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
            when {
                camera.ready -> when (tab) {
                    0 -> LiveScreen(camera, config, vm)
                    1 -> MediaScreen(camera, vm)
                    else -> OptionsScreen(camera, choice, vm)
                }
                connection == ConnectionState.Connected -> {
                    Text(stringResource(R.string.status_session, config.host, config.controlPort))
                    Button(onClick = vm::openSession, enabled = !camera.busy) {
                        Text(stringResource(R.string.action_retry))
                    }
                    OutlinedButton(onClick = vm::disconnect) { Text(stringResource(R.string.action_disconnect)) }
                }
                connection != ConnectionState.Connecting -> {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val failure = connection as? ConnectionState.Failed
                            Text(
                                stringResource(
                                    if (failure != null) R.string.status_failed else R.string.status_disconnected,
                                ),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Text(
                                if (failure != null) {
                                    stringResource(failure.message, *failure.args.toTypedArray())
                                } else {
                                    stringResource(R.string.status_hint)
                                },
                            )
                            OutlinedButton(onClick = vm::connect) { Text(stringResource(R.string.action_connect)) }
                        }
                    }
                    WifiPicker(onConnect = vm::connect, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (showSettings) {
        SettingsScreen(
            onDismiss = { showSettings = false },
            onDisconnect = vm::disconnect,
            onDeveloper = {
                showSettings = false
                showDeveloper = true
            },
        )
    }
    if (showDeveloper) {
        DeveloperScreen(
            initial = config,
            onDismiss = { showDeveloper = false },
            onSave = {
                vm.saveConfig(it)
                showDeveloper = false
            },
        )
    }
}
