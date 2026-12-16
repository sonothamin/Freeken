package io.github.sonothamin.freeken.ui.home

import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.CameraMode
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.ui.live.LiveView

@Composable
fun LiveScreen(state: CameraState, config: CameraConfig, vm: CameraViewModel) {
    var interval by rememberSaveable { mutableIntStateOf(5) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        vm.startPreview()
        onDispose {
            view.keepScreenOn = false
            vm.stopPreview()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val frame = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        if (state.preview) {
            LiveView(config, frame)
        } else {
            TextButton(onClick = vm::startPreview, modifier = frame) { Text(stringResource(R.string.live_start)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CameraMode.entries.forEach { mode ->
                FilterChip(
                    selected = !state.timelapse && state.mode == mode,
                    enabled = !state.busy && !state.recording,
                    onClick = {
                        if (state.timelapse) vm.setTimelapse(false)
                        vm.setMode(mode)
                    },
                    label = {
                        Text(stringResource(if (mode == CameraMode.PHOTO) R.string.mode_photo else R.string.mode_video))
                    },
                )
            }
            FilterChip(
                selected = state.timelapse,
                enabled = !state.busy && !state.recording,
                onClick = { vm.setTimelapse(true) },
                label = { Text(stringResource(R.string.mode_timelapse)) },
            )
        }
        if (state.timelapse) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 5, 10, 30, 60).forEach { seconds ->
                    FilterChip(
                        selected = interval == seconds,
                        enabled = !state.recording,
                        onClick = { interval = seconds },
                        label = { Text(stringResource(R.string.seconds, seconds)) },
                    )
                }
            }
        }
        if (state.recording) {
            Text("● %02d:%02d".format(state.recordingSeconds / 60, state.recordingSeconds % 60))
        }
        val action = when {
            state.recording -> R.string.shutter_stop
            state.timelapse -> R.string.shutter_timelapse
            state.mode == CameraMode.PHOTO -> R.string.shutter_photo
            else -> R.string.shutter_record
        }
        Button(onClick = { vm.shutter(interval) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().height(72.dp)) {
            Text(stringResource(action))
        }
    }
}

@Composable
fun MediaScreen(state: CameraState, vm: CameraViewModel) {
    var pendingDelete by remember { mutableStateOf<RemoteMedia?>(null) }
    LaunchedEffect(Unit) { vm.loadMedia() }

    Column {
        TextButton(onClick = vm::loadMedia, enabled = !state.busy) { Text(stringResource(R.string.media_refresh)) }
        state.progress?.let { done ->
            LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
        }
        if (state.media.isEmpty() && !state.busy) Text(stringResource(R.string.media_empty))
        LazyColumn {
            items(state.media, key = { it.path }) { item ->
                LaunchedEffect(item.path) { vm.loadThumbnail(item) }
                ListItem(
                    leadingContent = {
                        state.thumbnails[item.path]?.let {
                            Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(64.dp))
                        }
                    },
                    headlineContent = { Text(item.name) },
                    supportingContent = { Text(stringResource(R.string.media_tap_save)) },
                    trailingContent = {
                        IconButton(onClick = { pendingDelete = item }, enabled = !state.busy) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.media_delete))
                        }
                    },
                    modifier = Modifier.clickable(enabled = !state.busy) { vm.download(item) },
                )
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
                    vm.delete(item)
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
fun OptionsScreen(state: CameraState, choice: Choice?, vm: CameraViewModel) {
    LaunchedEffect(Unit) { vm.loadSettings() }

    var confirmFormat by remember { mutableStateOf(false) }
    if (confirmFormat) {
        AlertDialog(
            onDismissRequest = { confirmFormat = false },
            title = { Text(stringResource(R.string.format_title)) },
            text = { Text(stringResource(R.string.format_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmFormat = false
                    vm.formatCard()
                }) { Text(stringResource(R.string.format_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFormat = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    LazyColumn {
        item {
            state.freeKb?.let { Text(stringResource(R.string.card_free, it / 1024f / 1024f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = vm::syncClock, enabled = !state.busy) {
                    Text(stringResource(R.string.clock_sync))
                }
                OutlinedButton(onClick = { confirmFormat = true }, enabled = !state.busy && !state.recording) {
                    Text(stringResource(R.string.format_confirm))
                }
            }
        }
        // default_setting resets the camera when written, so it is not offered as an ordinary setting.
        val editable = state.settings.entries.filter { it.key != "default_setting" }
        items(editable, key = { it.key }) { (name, value) ->
            ListItem(
                headlineContent = { Text(name.replace('_', ' ')) },
                supportingContent = { Text(value) },
                modifier = Modifier.clickable(enabled = !state.busy) { vm.choose(name) },
            )
        }
    }

    choice?.let { current ->
        AlertDialog(
            onDismissRequest = { vm.choice.value = null },
            title = { Text(current.name.replace('_', ' ')) },
            text = {
                LazyColumn {
                    if (current.options.isEmpty()) item { Text(stringResource(R.string.options_none)) }
                    items(current.options) { option ->
                        TextButton(onClick = { vm.apply(current.name, option) }) { Text(option) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.choice.value = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
