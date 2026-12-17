package io.github.sonothamin.freeken.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.ui.developer.DeveloperScreen
import io.github.sonothamin.freeken.ui.log.LogScreen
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
    var showLog by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val viewLog = stringResource(R.string.action_view_log)
    val tabs = listOf(
        R.string.tab_live to R.drawable.ic_camera,
        R.string.tab_media to R.drawable.ic_media,
        R.string.tab_options to R.drawable.ic_tune,
    )

    LaunchedEffect(vm) {
        vm.messages.collect {
            val result = snackbar.showSnackbar(it, actionLabel = viewLog, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) showLog = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (camera.ready) camera.info?.model.orEmpty().ifBlank { stringResource(R.string.app_name) }
                        else stringResource(R.string.app_name),
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    camera.battery?.let { BatteryPill(it) }
                    IconButton(onClick = { showLog = true }) {
                        Icon(painterResource(R.drawable.ic_log), contentDescription = stringResource(R.string.log_title))
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        bottomBar = {
            if (camera.ready) {
                ShortNavigationBar {
                    tabs.forEachIndexed { index, (label, icon) ->
                        ShortNavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(painterResource(icon), contentDescription = null) },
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
            if (camera.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            when {
                camera.ready -> when (tab) {
                    0 -> LiveScreen(camera, config, vm)
                    1 -> MediaScreen(camera, vm, onViewLog = { showLog = true })
                    else -> OptionsScreen(camera, choice, vm)
                }
                connection == ConnectionState.Connecting || (connection == ConnectionState.Connected && camera.busy) ->
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        ContainedLoadingIndicator(Modifier.size(96.dp))
                        Text(stringResource(R.string.status_connecting), style = MaterialTheme.typography.titleMedium)
                    }
                connection == ConnectionState.Connected -> {
                    StatusCard(
                        title = stringResource(R.string.status_session_title),
                        body = stringResource(R.string.status_session, config.host, config.controlPort),
                        error = true,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = vm::openSession) { Text(stringResource(R.string.action_retry)) }
                            FilledTonalButton(onClick = { showLog = true }) { Text(viewLog) }
                        }
                        TextButton(onClick = vm::disconnect) { Text(stringResource(R.string.action_disconnect)) }
                    }
                }
                else -> {
                    val failure = connection as? ConnectionState.Failed
                    StatusCard(
                        title = stringResource(
                            if (failure != null) R.string.status_failed else R.string.status_disconnected,
                        ),
                        body = if (failure != null) {
                            stringResource(failure.message, *failure.args.toTypedArray())
                        } else {
                            stringResource(R.string.status_hint)
                        },
                        error = failure != null,
                    ) {
                        if (failure == null) {
                            Step(1, R.string.step_power)
                            Step(2, R.string.step_join)
                            Step(3, R.string.step_capture)
                        }
                        FilledTonalButton(onClick = vm::connect) { Text(stringResource(R.string.action_connect)) }
                    }
                    WifiPicker(onConnect = vm::connect, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (showLog) LogScreen(onDismiss = { showLog = false })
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

@Composable
private fun BatteryPill(percent: Int) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = if (percent <= 20) colors.errorContainer else colors.secondaryContainer) {
        Text(
            "$percent%",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun StatusCard(title: String, body: String, error: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (error) colors.errorContainer else colors.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(body)
            content()
        }
    }
}

@Composable
private fun Step(number: Int, text: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) {
            Box(contentAlignment = Alignment.Center) { Text("$number") }
        }
        Text(stringResource(text))
    }
}
