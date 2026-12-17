package io.github.sonothamin.freeken.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.AmbaClient
import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.CameraMode
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.ui.live.LiveView

private enum class Capture(val label: Int, val icon: Int) {
    PHOTO(R.string.mode_photo, R.drawable.ic_camera),
    VIDEO(R.string.mode_video, R.drawable.ic_video),
    TIMELAPSE(R.string.mode_timelapse, R.drawable.ic_timelapse),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val current = when {
        state.timelapse -> Capture.TIMELAPSE
        state.mode == CameraMode.PHOTO -> Capture.PHOTO
        else -> Capture.VIDEO
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (state.preview) {
                LiveView(config, Modifier.fillMaxSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.live_off), color = Color.White)
                    TextButton(onClick = vm::startPreview) { Text(stringResource(R.string.live_start)) }
                }
            }
            if (state.recording) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                ) {
                    Text(
                        stringResource(R.string.rec, state.recordingSeconds / 60, state.recordingSeconds % 60),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            Capture.entries.forEachIndexed { index, option ->
                ToggleButton(
                    checked = current == option,
                    enabled = !state.busy && !state.recording,
                    onCheckedChange = {
                        if (option == Capture.TIMELAPSE) {
                            vm.setTimelapse(true)
                        } else {
                            if (state.timelapse) vm.setTimelapse(false)
                            vm.setMode(if (option == Capture.PHOTO) CameraMode.PHOTO else CameraMode.VIDEO)
                        }
                    },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        Capture.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(painterResource(option.icon), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(option.label), maxLines = 1)
                }
            }
        }
        if (state.timelapse) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
        val action = stringResource(
            when {
                state.recording -> R.string.shutter_stop
                state.timelapse -> R.string.shutter_timelapse
                state.mode == CameraMode.PHOTO -> R.string.shutter_photo
                else -> R.string.shutter_record
            },
        )
        Shutter(state, current, action, onClick = { vm.shutter(interval) })
        Text(action, style = MaterialTheme.typography.titleMedium)
    }
}

/** A large round button that turns into a rounded square while recording. */
@Composable
private fun Shutter(state: CameraState, mode: Capture, label: String, onClick: () -> Unit) {
    val corner by animateDpAsState(if (state.recording) 24.dp else 48.dp, label = "shutter")
    val colors = MaterialTheme.colorScheme
    val container = when {
        state.busy -> colors.surfaceContainerHighest
        state.recording || mode == Capture.VIDEO -> colors.error
        else -> colors.primary
    }
    Surface(
        onClick = onClick,
        enabled = !state.busy,
        shape = RoundedCornerShape(corner),
        color = container,
        modifier = Modifier.size(96.dp).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (state.recording) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).background(colors.onError))
            } else {
                Icon(painterResource(mode.icon), contentDescription = null, modifier = Modifier.size(40.dp))
            }
        }
    }
}

private enum class MediaFilter(val label: Int) {
    ALL(R.string.media_all),
    PHOTOS(R.string.media_photos),
    VIDEOS(R.string.media_videos),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaScreen(state: CameraState, vm: CameraViewModel, onViewLog: () -> Unit) {
    var pendingDelete by remember { mutableStateOf<RemoteMedia?>(null) }
    var filter by rememberSaveable { mutableStateOf(MediaFilter.ALL) }
    LaunchedEffect(Unit) { vm.loadMedia() }
    val shown = state.media.filter {
        filter == MediaFilter.ALL || it.isVideo == (filter == MediaFilter.VIDEOS)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MediaFilter.entries.forEach {
                    FilterChip(
                        selected = filter == it,
                        onClick = { filter = it },
                        label = { Text(stringResource(it.label)) },
                    )
                }
            }
            IconButton(onClick = vm::loadMedia, enabled = !state.busy) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.media_refresh))
            }
        }
        state.progress?.let { done ->
            LinearWavyProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
        }
        state.mediaError?.let { error ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.media_failed), style = MaterialTheme.typography.titleMedium)
                    Text(error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::loadMedia, enabled = !state.busy) {
                            Text(stringResource(R.string.action_retry))
                        }
                        OutlinedButton(onClick = onViewLog) { Text(stringResource(R.string.action_view_log)) }
                    }
                }
            }
        }
        when {
            state.mediaLoading -> Text(stringResource(R.string.media_loading))
            shown.isEmpty() && state.mediaError == null -> Column(
                modifier = Modifier.fillMaxWidth().padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(painterResource(R.drawable.ic_media), contentDescription = null, modifier = Modifier.size(64.dp))
                Text(stringResource(R.string.media_empty))
            }
            shown.isNotEmpty() -> Text(
                stringResource(R.string.media_count, shown.size),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(shown, key = { it.path }) { item ->
                LaunchedEffect(item.path) { vm.loadThumbnail(item) }
                MediaCard(state, item, onSave = { vm.download(item) }, onDelete = { pendingDelete = item })
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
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
private fun MediaCard(state: CameraState, item: RemoteMedia, onSave: () -> Unit, onDelete: () -> Unit) {
    Card(shape = MaterialTheme.shapes.medium) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            val thumbnail = state.thumbnails[item.path]
            if (thumbnail != null) {
                Image(
                    thumbnail.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (thumbnail == null || item.isVideo) {
                Icon(
                    painterResource(if (item.isVideo) R.drawable.ic_video else R.drawable.ic_camera),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Text(
            item.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onSave, enabled = !state.busy) {
                Icon(painterResource(R.drawable.ic_download), contentDescription = stringResource(R.string.media_save))
            }
            IconButton(onClick = onDelete, enabled = !state.busy) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.media_delete))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OptionsScreen(state: CameraState, choice: Choice?, vm: CameraViewModel) {
    LaunchedEffect(Unit) { vm.loadSettings() }

    var confirmFormat by remember { mutableStateOf(false) }
    if (confirmFormat) {
        AlertDialog(
            onDismissRequest = { confirmFormat = false },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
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

    var confirmOff by remember { mutableStateOf(false) }
    var editWifi by remember { mutableStateOf(false) }
    var modeOnly by rememberSaveable { mutableStateOf(false) }
    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text(stringResource(R.string.power_title)) },
            text = { Text(stringResource(R.string.power_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmOff = false
                    vm.powerOff()
                }) { Text(stringResource(R.string.power_off)) }
            },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (editWifi) {
        WifiDialog(onDismiss = { editWifi = false }) { name, password ->
            editWifi = false
            vm.setWifi(name, password)
        }
    }

    // default_setting resets the camera when written, so it is not offered as an ordinary setting.
    val editable = state.settings.entries.filter {
        it.key != "default_setting" && (!modeOnly || it.key in state.modeSettings)
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item {
            Card(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.options_card), style = MaterialTheme.typography.titleLarge)
                    state.space?.let { space ->
                        Text(stringResource(R.string.card_free, space.freeBytes / BYTES_PER_GB))
                        val total = space.totalBytes
                        if (total != null && total > 0) {
                            LinearWavyProgressIndicator(
                                progress = { (1f - space.freeBytes.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(onClick = vm::syncClock, enabled = !state.busy) {
                            Text(stringResource(R.string.clock_sync))
                        }
                        OutlinedButton(
                            onClick = { confirmFormat = true },
                            enabled = !state.busy && !state.recording,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) { Text(stringResource(R.string.format_confirm)) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Card(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.camera_info), style = MaterialTheme.typography.titleLarge)
                    state.info?.let {
                        Text(listOf(it.brand, it.model).filter(String::isNotBlank).joinToString(" "))
                        Text(stringResource(R.string.camera_firmware, it.firmware, it.chip, it.apiVersion))
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(onClick = { editWifi = true }, enabled = !state.busy && !state.recording) {
                            Text(stringResource(R.string.wifi_change))
                        }
                        OutlinedButton(onClick = { confirmOff = true }, enabled = !state.busy && !state.recording) {
                            Text(stringResource(R.string.power_off))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.options_title), style = MaterialTheme.typography.titleMedium)
            if (state.modeSettings.isNotEmpty()) {
                FilterChip(
                    selected = modeOnly,
                    onClick = { modeOnly = !modeOnly },
                    label = { Text(stringResource(R.string.options_mode_only)) },
                )
            }
        }
        items(editable, key = { it.key }) { (name, value) ->
            ListItem(
                headlineContent = { Text(pretty(name)) },
                supportingContent = { Text(value) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.clip(MaterialTheme.shapes.medium)
                    .clickable(enabled = !state.busy) { vm.choose(name) },
            )
        }
    }

    choice?.let { current ->
        ModalBottomSheet(onDismissRequest = { vm.choice.value = null }) {
            Text(
                pretty(current.name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (current.readOnly) {
                    item { Text(stringResource(R.string.options_readonly), Modifier.padding(16.dp)) }
                }
                if (current.options.isEmpty()) {
                    item { Text(stringResource(R.string.options_none), Modifier.padding(16.dp)) }
                }
                items(current.options) { option ->
                    ListItem(
                        headlineContent = { Text(option) },
                        trailingContent = if (state.settings[current.name] == option) {
                            { Icon(Icons.Filled.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(enabled = !current.readOnly) { vm.apply(current.name, option) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WifiDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val length = AmbaClient.WIFI_PASSWORD_LENGTH
    val valid = name.isNotBlank() && password.length == length && password.all { it.code in 33..126 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            TextButton(enabled = valid, onClick = { onSave(name, password) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val BYTES_PER_GB = 1024f * 1024f * 1024f

private fun pretty(name: String): String = name.replace('_', ' ').replaceFirstChar { it.uppercase() }
