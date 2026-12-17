package io.github.sonothamin.freeken.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.BuildConfig
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.ui.components.Entry
import io.github.sonothamin.freeken.ui.components.Section

private const val SOURCE_URL = "https://github.com/sonothamin/Freeken"
private const val UNLOCK_TAPS = 7

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    connection: ConnectionState,
    developerMode: Boolean,
    onDeveloperMode: (Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onConnectionSettings: () -> Unit,
    onLog: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var taps by remember { mutableIntStateOf(0) }
    val unlocked = stringResource(R.string.developer_unlocked)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (connection == ConnectionState.Connected) {
                Section(stringResource(R.string.section_connection)) {
                    Entry(stringResource(R.string.action_disconnect)) {
                        onDisconnect()
                        onBack()
                    }
                }
            }
            Section(stringResource(R.string.about_title)) {
                Entry(
                    stringResource(R.string.about_version_title),
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.GIT_SHA),
                ) {
                    if (!developerMode && ++taps >= UNLOCK_TAPS) {
                        taps = 0
                        onDeveloperMode(true)
                        Toast.makeText(context, unlocked, Toast.LENGTH_SHORT).show()
                    }
                }
                Entry(stringResource(R.string.about_source), stringResource(R.string.about_license)) {
                    uriHandler.openUri(SOURCE_URL)
                }
            }
            if (developerMode) {
                Section(stringResource(R.string.dev_title)) {
                    Entry(stringResource(R.string.dev_connection), onClick = onConnectionSettings)
                    Entry(stringResource(R.string.log_title), onClick = onLog)
                    Entry(stringResource(R.string.dev_disable)) { onDeveloperMode(false) }
                }
            }
        }
    }
}
