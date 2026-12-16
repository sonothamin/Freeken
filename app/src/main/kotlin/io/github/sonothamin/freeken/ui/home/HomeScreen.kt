package io.github.sonothamin.freeken.ui.home

import io.github.sonothamin.freeken.ui.developer.DeveloperScreen
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import io.github.sonothamin.freeken.ui.wifi.WifiPicker
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.ui.live.LiveView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: CameraViewModel = viewModel(),
) {
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val media by viewModel.media.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    var showDeveloper by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(connection, tab) {
        if (connection is ConnectionState.Connected && tab == TAB_MEDIA && media is MediaState.Idle) {
            viewModel.refreshMedia()
        }
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConnectionCard(connection, config.host, onConnect = viewModel::connect, onDisconnect = viewModel::disconnect)

            if (connection is ConnectionState.Disconnected || connection is ConnectionState.Failed) {
                WifiPicker(onConnect = viewModel::connect, modifier = Modifier.weight(1f))
            }

            if (connection is ConnectionState.Connected) {
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == TAB_LIVE,
                        onClick = { tab = TAB_LIVE },
                        text = { Text(stringResource(R.string.tab_live)) },
                    )
                    Tab(
                        selected = tab == TAB_MEDIA,
                        onClick = { tab = TAB_MEDIA },
                        text = { Text(stringResource(R.string.tab_media)) },
                    )
                }
                if (tab == TAB_LIVE) {
                    LiveView(
                        config = config,
                        modifier = Modifier.fillMaxWidth().aspectRatio(STREAM_ASPECT),
                    )
                } else {
                    MediaTab(
                        state = media,
                        busy = busy,
                        onRefresh = viewModel::refreshMedia,
                        onDownload = viewModel::download,
                        onDelete = viewModel::delete,
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            initialUser = viewModel.ftpUser,
            initialPassword = viewModel.ftpPassword,
            onDismiss = { showSettings = false },
            onSave = { user, password ->
                viewModel.saveCredentials(user, password)
                showSettings = false
            },
            onDeveloper = {
                showSettings = false
                showDeveloper = true
            },
        )
    }

    if (showDeveloper) {
        DeveloperScreen(
            initial = config,
            initialUser = viewModel.ftpUser,
            initialPassword = viewModel.ftpPassword,
            onDismiss = { showDeveloper = false },
            onSave = { newConfig, user, password ->
                viewModel.saveCredentials(user, password)
                viewModel.saveConfig(newConfig)
                showDeveloper = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectionCard(state: ConnectionState, host: String, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val headline = when (state) {
                ConnectionState.Disconnected -> stringResource(R.string.status_disconnected)
                ConnectionState.Connecting -> stringResource(R.string.status_connecting)
                ConnectionState.Connected -> stringResource(R.string.status_connected)
                is ConnectionState.Failed -> stringResource(R.string.status_failed)
            }
            val body = when (state) {
                ConnectionState.Connected -> stringResource(R.string.status_connected_hint)
                is ConnectionState.Failed ->
                    if (state.arg != null) stringResource(state.message, state.arg) else stringResource(state.message)
                else -> stringResource(R.string.status_hint, host)
            }
            Text(headline, style = MaterialTheme.typography.headlineSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            when (state) {
                ConnectionState.Connected ->
                    OutlinedButton(onClick = onDisconnect) { Text(stringResource(R.string.action_disconnect)) }
                ConnectionState.Connecting -> LoadingIndicator()
                else -> Button(onClick = onConnect) { Text(stringResource(R.string.action_connect)) }
            }
        }
    }
}

@Composable
private fun MediaTab(
    state: MediaState,
    busy: Set<String>,
    onRefresh: () -> Unit,
    onDownload: (RemoteMedia) -> Unit,
    onDelete: (RemoteMedia) -> Unit,
) {
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<RemoteMedia?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onRefresh) { Text(stringResource(R.string.media_refresh)) }
        }
        when (state) {
            MediaState.Idle, MediaState.Loading -> Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            is MediaState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)

            is MediaState.Loaded -> if (state.items.isEmpty()) {
                Text(stringResource(R.string.media_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn {
                    items(state.items, key = { it.path }) { item ->
                        ListItem(
                            headlineContent = { Text(item.name) },
                            supportingContent = {
                                Text(Formatter.formatShortFileSize(context, item.sizeBytes))
                            },
                            trailingContent = {
                                if (item.path in busy) {
                                    CircularProgressIndicator()
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { onDownload(item) }) {
                                            Text(stringResource(R.string.media_save))
                                        }
                                        IconButton(onClick = { pendingDelete = item }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = stringResource(R.string.media_delete),
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.media_delete_title)) },
            text = { Text(stringResource(R.string.media_delete_body, item.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(item)
                    pendingDelete = null
                }) { Text(stringResource(R.string.media_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun SettingsDialog(
    initialUser: String,
    initialPassword: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDeveloper: () -> Unit,
) {
    var user by remember { mutableStateOf(initialUser) }
    var password by remember { mutableStateOf(initialPassword) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_ftp_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_ftp_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(stringResource(R.string.settings_ftp_user)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.settings_ftp_password)) },
                    singleLine = true,
                )
                TextButton(onClick = onDeveloper) { Text(stringResource(R.string.dev_title)) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(user, password) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val TAB_LIVE = 0
private const val TAB_MEDIA = 1
private const val STREAM_ASPECT = 720f / 400f
