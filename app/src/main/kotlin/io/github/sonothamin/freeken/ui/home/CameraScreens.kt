package io.github.sonothamin.freeken.ui.home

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
    DisposableEffect(Unit) {
        vm.startPreview()
        onDispose { vm.stopPreview() }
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
                    selected = state.mode == mode,
                    enabled = !state.busy && !state.recording,
                    onClick = { vm.setMode(mode) },
                    label = {
                        Text(stringResource(if (mode == CameraMode.PHOTO) R.string.mode_photo else R.string.mode_video))
                    },
                )
            }
        }
        val action = when {
            state.mode == CameraMode.PHOTO -> R.string.shutter_photo
            state.recording -> R.string.shutter_stop
            else -> R.string.shutter_record
        }
        Button(onClick = vm::shutter, enabled = !state.busy, modifier = Modifier.fillMaxWidth().height(72.dp)) {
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
        if (state.media.isEmpty() && !state.busy) Text(stringResource(R.string.media_empty))
        LazyColumn {
            items(state.media, key = { it.path }) { item ->
                ListItem(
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

    LazyColumn {
        items(state.settings.entries.toList(), key = { it.key }) { (name, value) ->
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
