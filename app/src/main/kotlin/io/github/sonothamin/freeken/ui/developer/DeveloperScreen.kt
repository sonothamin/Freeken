package io.github.sonothamin.freeken.ui.developer

import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.sonothamin.freeken.camera.ProtocolLog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.isPortOpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperScreen(
    initial: CameraConfig,
    onDismiss: () -> Unit,
    onSave: (CameraConfig) -> Unit,
) {
    var host by remember { mutableStateOf(initial.host) }
    var controlPort by remember { mutableStateOf(initial.controlPort.toString()) }
    var rtspPort by remember { mutableStateOf(initial.rtspPort.toString()) }
    var dataPort by remember { mutableStateOf(initial.dataPort.toString()) }
    var path by remember { mutableStateOf(initial.rtspPath) }
    var timeout by remember { mutableStateOf(initial.timeoutMs.toString()) }
    var caching by remember { mutableStateOf(initial.networkCachingMs.toString()) }
    var toggles by remember { mutableStateOf(initial) }
    var report by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    // Unparseable numbers become -1, which fails validation and disables Save.
    val config = toggles.copy(
        host = host.trim(),
        controlPort = controlPort.toIntOrNull() ?: -1,
        rtspPort = rtspPort.toIntOrNull() ?: -1,
        dataPort = dataPort.toIntOrNull() ?: -1,
        rtspPath = path.trim(),
        timeoutMs = timeout.toIntOrNull() ?: -1,
        networkCachingMs = caching.toIntOrNull() ?: -1,
    )
    val open = stringResource(R.string.dev_open)
    val closed = stringResource(R.string.dev_closed)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.dev_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dev_close))
                        }
                    },
                    actions = {
                        TextButton(enabled = config.isValid, onClick = { onSave(config) }) {
                            Text(stringResource(R.string.save))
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.dev_warning), style = MaterialTheme.typography.bodyMedium)
                Field(R.string.dev_host, host, KeyboardType.Uri) { host = it }
                Field(R.string.dev_control_port, controlPort, KeyboardType.Number) { controlPort = it }
                Field(R.string.dev_rtsp_port, rtspPort, KeyboardType.Number) { rtspPort = it }
                Field(R.string.dev_rtsp_path, path, KeyboardType.Uri) { path = it }
                Field(R.string.dev_data_port, dataPort, KeyboardType.Number) { dataPort = it }
                Field(R.string.dev_timeout, timeout, KeyboardType.Number) { timeout = it }
                Field(R.string.dev_caching, caching, KeyboardType.Number) { caching = it }
                Toggle(R.string.dev_tcp, toggles.rtspOverTcp) { toggles = toggles.copy(rtspOverTcp = it) }
                Toggle(R.string.dev_hw, toggles.hardwareDecoding) { toggles = toggles.copy(hardwareDecoding = it) }
                Toggle(R.string.dev_verify, toggles.verifyCameraNetwork) {
                    toggles = toggles.copy(verifyCameraNetwork = it)
                }
                Toggle(R.string.dev_verbose, toggles.verboseVlc) { toggles = toggles.copy(verboseVlc = it) }
                FilledTonalButton(
                    enabled = config.isValid,
                    onClick = {
                        scope.launch {
                            report = withContext(Dispatchers.IO) {
                                listOf("Control" to config.controlPort, "RTSP" to config.rtspPort, "Data" to config.dataPort, "HTTP" to 80, "Telnet" to 23)
                                    .joinToString("\n") { (name, port) ->
                                        "$name $port: ${if (isPortOpen(config.host, port)) open else closed}"
                                    }
                            }
                        }
                    },
                ) { Text(stringResource(R.string.dev_test)) }
                Text(report)
                FilledTonalButton(onClick = { clipboard.setText(AnnotatedString(ProtocolLog.dump())) }) {
                    Text(stringResource(R.string.dev_copy_log))
                }
                TextButton(onClick = {
                    val d = CameraConfig()
                    host = d.host
                    controlPort = d.controlPort.toString()
                    rtspPort = d.rtspPort.toString()
                    dataPort = d.dataPort.toString()
                    path = d.rtspPath
                    timeout = d.timeoutMs.toString()
                    caching = d.networkCachingMs.toString()
                    toggles = d
                }) { Text(stringResource(R.string.dev_reset)) }
            }
        }
    }
}

@Composable
private fun Field(label: Int, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = type),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Toggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
