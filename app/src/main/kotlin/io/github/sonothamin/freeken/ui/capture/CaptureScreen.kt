package io.github.sonothamin.freeken.ui.capture

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.CameraMode
import io.github.sonothamin.freeken.ui.CameraState
import io.github.sonothamin.freeken.ui.CameraViewModel
import io.github.sonothamin.freeken.ui.CaptureMode
import io.github.sonothamin.freeken.ui.live.LiveView

private val INTERVALS = listOf(2, 5, 10, 30, 60)

private fun CaptureMode.label() = when (this) {
    CaptureMode.PHOTO -> R.string.mode_photo
    CaptureMode.VIDEO -> R.string.mode_video
    CaptureMode.TIMELAPSE -> R.string.mode_timelapse
}

private fun CaptureMode.icon() = when (this) {
    CaptureMode.PHOTO -> R.drawable.ic_camera
    CaptureMode.VIDEO -> R.drawable.ic_video
    CaptureMode.TIMELAPSE -> R.drawable.ic_timelapse
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CaptureScreen(state: CameraState, config: CameraConfig, vm: CameraViewModel) {
    var interval by rememberSaveable { mutableIntStateOf(INTERVALS[1]) }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // The stream stops when the app leaves the foreground or the tab changes.
    LifecycleStartEffect(vm) {
        vm.startPreview()
        onStopOrDispose { vm.stopPreview() }
    }
    val mode = when {
        state.timelapse -> CaptureMode.TIMELAPSE
        state.mode == CameraMode.PHOTO -> CaptureMode.PHOTO
        else -> CaptureMode.VIDEO
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.large).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (state.preview) {
                LiveView(config, Modifier.fillMaxSize())
            } else {
                FilledTonalButton(onClick = vm::startPreview, enabled = !state.busy) {
                    Text(stringResource(R.string.live_start))
                }
            }
            if (state.recording) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                ) {
                    Text(
                        stringResource(R.string.rec, state.recordingSeconds / 60, state.recordingSeconds % 60),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            CaptureMode.entries.forEachIndexed { index, option ->
                ToggleButton(
                    checked = mode == option,
                    onCheckedChange = { if (mode != option) vm.selectMode(option) },
                    enabled = !state.busy && !state.recording,
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        CaptureMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(option.label()), maxLines = 1)
                }
            }
        }
        if (mode == CaptureMode.TIMELAPSE) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                INTERVALS.forEach { seconds ->
                    FilterChip(
                        selected = interval == seconds,
                        enabled = !state.recording,
                        onClick = { interval = seconds },
                        label = { Text(stringResource(R.string.seconds, seconds)) },
                    )
                }
            }
        }
        Shutter(state, mode, onClick = { vm.shutter(interval) })
    }
}

/** A large round button that squares off while recording. */
@Composable
private fun Shutter(state: CameraState, mode: CaptureMode, onClick: () -> Unit) {
    val corner by animateDpAsState(if (state.recording) 28.dp else 56.dp, label = "shutter")
    val colors = MaterialTheme.colorScheme
    val label = stringResource(
        when {
            state.recording -> R.string.shutter_stop
            mode == CaptureMode.TIMELAPSE -> R.string.shutter_timelapse
            mode == CaptureMode.PHOTO -> R.string.shutter_photo
            else -> R.string.shutter_record
        },
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            onClick = onClick,
            enabled = !state.busy,
            shape = RoundedCornerShape(corner),
            color = when {
                state.busy -> colors.surfaceContainerHighest
                state.recording || mode == CaptureMode.VIDEO -> colors.error
                else -> colors.primary
            },
            modifier = Modifier.size(112.dp).semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state.recording) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(colors.onError))
                } else {
                    Icon(painterResource(mode.icon()), contentDescription = null, Modifier.size(44.dp))
                }
            }
        }
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}
