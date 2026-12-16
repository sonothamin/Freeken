package io.github.sonothamin.freeken.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sonothamin.freeken.BuildConfig
import io.github.sonothamin.freeken.R

private const val SOURCE_URL = "https://github.com/sonothamin/Freeken"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    initialUser: String,
    initialPassword: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDeveloper: () -> Unit,
) {
    var user by remember { mutableStateOf(initialUser) }
    var password by remember { mutableStateOf(initialPassword) }
    val uriHandler = LocalUriHandler.current

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.settings)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dev_close))
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.settings_ftp_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.settings_ftp_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(stringResource(R.string.settings_ftp_user)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.settings_ftp_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { onSave(user, password) }) { Text(stringResource(R.string.save)) }
                HorizontalDivider()
                FilledTonalButton(onClick = onDeveloper, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.dev_title))
                }
                HorizontalDivider()
                Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleLarge)
                // Selectable so it can be pasted into bug reports.
                SelectionContainer {
                    Column {
                        Text(
                            stringResource(
                                R.string.about_version,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE,
                                BuildConfig.BUILD_TYPE,
                            ),
                        )
                        Text(stringResource(R.string.about_build, BuildConfig.GIT_SHA, BuildConfig.CI_RUN))
                        Text(stringResource(R.string.about_device, Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
                    }
                }
                TextButton(onClick = { uriHandler.openUri(SOURCE_URL) }) {
                    Text(stringResource(R.string.about_source))
                }
            }
        }
    }
}
