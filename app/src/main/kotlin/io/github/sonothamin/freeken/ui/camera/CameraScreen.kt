package io.github.sonothamin.freeken.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.AmbaClient
import io.github.sonothamin.freeken.ui.CameraState
import io.github.sonothamin.freeken.ui.CameraViewModel
import io.github.sonothamin.freeken.ui.Choice
import io.github.sonothamin.freeken.ui.components.ConfirmDialog
import io.github.sonothamin.freeken.ui.components.Entry
import io.github.sonothamin.freeken.ui.components.Section

private const val BYTES_PER_GB = 1024f * 1024f * 1024f

// default_setting resets the camera when written; camera_clock is set with "Set date and time".
private val HIDDEN_SETTINGS = setOf("default_setting", "camera_clock")

@Composable
private fun settingName(key: String): String = when (key) {
    "video_resolution" -> stringResource(R.string.setting_video_resolution)
    "video_quality" -> stringResource(R.string.setting_video_quality)
    "photo_size" -> stringResource(R.string.setting_photo_size)
    "photo_resolution" -> stringResource(R.string.setting_photo_resolution)
    "timelapse_video_resolution" -> stringResource(R.string.setting_timelapse_resolution)
    "timelapse_video_times" -> stringResource(R.string.setting_timelapse_length)
    else -> key.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CameraScreen(state: CameraState, choice: Choice?, vm: CameraViewModel) {
    LaunchedEffect(vm) { vm.loadSettings() }
    var confirmFormat by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    var editWifi by remember { mutableStateOf(false) }
    val idle = !state.busy && !state.recording

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        state.info?.let { info ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    listOf(info.brand, info.model).filter(String::isNotBlank).joinToString(" "),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    stringResource(R.string.camera_firmware, info.firmware),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val settings = state.settings.entries.filter { it.key !in HIDDEN_SETTINGS }
        if (settings.isNotEmpty()) {
            Section(stringResource(R.string.section_shooting)) {
                settings.forEach { (key, value) ->
                    Entry(settingName(key), value, enabled = idle) { vm.choose(key) }
                }
            }
        }

        Section(stringResource(R.string.section_storage)) {
            state.space?.let { space ->
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.card_free, space.freeBytes / BYTES_PER_GB))
                    val total = space.totalBytes
                    if (total != null && total > 0) {
                        LinearWavyProgressIndicator(
                            progress = { (1f - space.freeBytes.toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Entry(
                stringResource(R.string.format_confirm),
                stringResource(R.string.format_summary),
                enabled = idle,
                titleColor = MaterialTheme.colorScheme.error,
            ) { confirmFormat = true }
        }

        Section(stringResource(R.string.section_device)) {
            Entry(stringResource(R.string.clock_sync), stringResource(R.string.clock_summary), enabled = idle) {
                vm.syncClock()
            }
            Entry(stringResource(R.string.wifi_change), enabled = idle) { editWifi = true }
            Entry(stringResource(R.string.power_off), enabled = idle) { confirmOff = true }
        }
    }

    if (confirmFormat) {
        ConfirmDialog(
            title = stringResource(R.string.format_title),
            body = stringResource(R.string.format_body),
            confirm = stringResource(R.string.format_confirm),
            onConfirm = vm::formatCard,
            onDismiss = { confirmFormat = false },
        )
    }
    if (confirmOff) {
        ConfirmDialog(
            title = stringResource(R.string.power_title),
            body = stringResource(R.string.power_body),
            confirm = stringResource(R.string.power_off),
            onConfirm = vm::powerOff,
            onDismiss = { confirmOff = false },
        )
    }
    if (editWifi) {
        CameraWifiDialog(onDismiss = { editWifi = false }, onSave = vm::setWifi)
    }

    choice?.let { current ->
        ModalBottomSheet(onDismissRequest = { vm.choice.value = null }) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(PaddingValues(bottom = 16.dp))) {
                Text(
                    settingName(current.name),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (current.readOnly) Text(stringResource(R.string.options_readonly), Modifier.padding(16.dp))
                if (current.options.isEmpty()) Text(stringResource(R.string.options_none), Modifier.padding(16.dp))
                current.options.forEach { option ->
                    Entry(
                        option,
                        enabled = !current.readOnly,
                        trailing = if (state.settings[current.name] == option) {
                            { Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.selected)) }
                        } else {
                            null
                        },
                    ) { vm.apply(current.name, option) }
                }
            }
        }
    }
}

@Composable
private fun CameraWifiDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val length = AmbaClient.WIFI_PASSWORD_LENGTH
    val valid = name.isNotBlank() && password.length == length && password.all { it.code in 33..126 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_change)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.wifi_change_warning))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(26) },
                    label = { Text(stringResource(R.string.wifi_ssid)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(length) },
                    label = { Text(stringResource(R.string.wifi_new_password)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onDismiss()
                    onSave(name, password)
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
