package io.github.sonothamin.freeken.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.ui.CameraState
import io.github.sonothamin.freeken.ui.CameraViewModel
import io.github.sonothamin.freeken.ui.components.ConfirmDialog

private enum class MediaFilter(val label: Int) {
    ALL(R.string.media_all),
    PHOTOS(R.string.media_photos),
    VIDEOS(R.string.media_videos),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryScreen(state: CameraState, vm: CameraViewModel) {
    var filter by rememberSaveable { mutableStateOf(MediaFilter.ALL) }
    var selected by remember { mutableStateOf<RemoteMedia?>(null) }
    var pendingDelete by remember { mutableStateOf<RemoteMedia?>(null) }
    LaunchedEffect(vm) { vm.loadMedia() }
    val shown = state.media.filter { filter == MediaFilter.ALL || it.isVideo == (filter == MediaFilter.VIDEOS) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MediaFilter.entries.forEach {
                FilterChip(selected = filter == it, onClick = { filter = it }, label = { Text(stringResource(it.label)) })
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                IconButton(onClick = vm::loadMedia, enabled = !state.busy) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.media_refresh))
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.mediaFailed -> Message(R.string.media_failed) {
                    Button(onClick = vm::loadMedia, enabled = !state.busy) { Text(stringResource(R.string.action_retry)) }
                }
                state.mediaLoading -> Message(R.string.media_loading)
                shown.isEmpty() -> Message(R.string.media_empty)
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(shown, key = { it.path }) { item ->
                        LaunchedEffect(item.path) { vm.loadThumbnail(item) }
                        Tile(state, item, Modifier.clickable { selected = item })
                    }
                }
            }
        }
        state.progress?.let { done ->
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinearWavyProgressIndicator(progress = { done }, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }

    selected?.let { item ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(
                Modifier.padding(24.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Tile(state, item, Modifier.fillMaxWidth())
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Button(
                    onClick = {
                        selected = null
                        vm.download(item)
                    },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.media_save)) }
                OutlinedButton(
                    onClick = {
                        selected = null
                        pendingDelete = item
                    },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.media_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    pendingDelete?.let { item ->
        ConfirmDialog(
            title = stringResource(R.string.media_delete_title),
            body = stringResource(R.string.media_delete_body, item.name),
            confirm = stringResource(R.string.media_delete),
            onConfirm = { vm.delete(item) },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun Tile(state: CameraState, item: RemoteMedia, modifier: Modifier) {
    Box(
        modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val thumbnail = state.thumbnails[item.path]
        if (thumbnail != null) {
            Image(
                thumbnail.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (thumbnail == null || item.isVideo) {
            Icon(
                painterResource(if (item.isVideo) R.drawable.ic_video else R.drawable.ic_camera),
                contentDescription = if (thumbnail == null) item.name else null,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun Message(text: Int, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(R.drawable.ic_media), contentDescription = null, Modifier.size(56.dp))
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        action()
    }
}
