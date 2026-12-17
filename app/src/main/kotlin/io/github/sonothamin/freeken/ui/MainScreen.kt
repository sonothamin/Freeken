package io.github.sonothamin.freeken.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.ui.camera.CameraScreen
import io.github.sonothamin.freeken.ui.capture.CaptureScreen
import io.github.sonothamin.freeken.ui.components.BatteryIndicator
import io.github.sonothamin.freeken.ui.connect.ConnectScreen
import io.github.sonothamin.freeken.ui.library.LibraryScreen

private enum class Tab(val label: Int, val icon: Int) {
    CAPTURE(R.string.tab_capture, R.drawable.ic_camera),
    LIBRARY(R.string.tab_library, R.drawable.ic_media),
    CAMERA(R.string.tab_camera, R.drawable.ic_tune),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScreen(vm: CameraViewModel, onSettings: () -> Unit) {
    val connection by vm.connection.collectAsStateWithLifecycle()
    val camera by vm.camera.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val choice by vm.choice.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.CAPTURE) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            // Fixed short titles: camera model names are long and belong on the Camera tab.
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (camera.ready) tab.label else R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    camera.battery?.let { BatteryIndicator(it) }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        bottomBar = {
            if (camera.ready) {
                ShortNavigationBar {
                    Tab.entries.forEach { item ->
                        ShortNavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(painterResource(item.icon), contentDescription = null) },
                            label = { Text(stringResource(item.label)) },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (!camera.ready) {
                ConnectScreen(
                    connection = connection,
                    busy = camera.busy,
                    host = config.host,
                    onExpectCamera = vm::expectCamera,
                    onConnect = vm::connect,
                    onRetrySession = vm::openSession,
                )
            } else {
                when (tab) {
                    Tab.CAPTURE -> CaptureScreen(camera, config, vm)
                    Tab.LIBRARY -> LibraryScreen(camera, vm)
                    Tab.CAMERA -> CameraScreen(camera, choice, vm)
                }
                // Overlaid so content does not jump while the camera works.
                if (camera.busy && camera.progress == null) {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }
            }
        }
    }
}
