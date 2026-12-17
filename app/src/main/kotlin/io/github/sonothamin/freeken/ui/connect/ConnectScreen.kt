package io.github.sonothamin.freeken.ui.connect

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.data.ConnectionState

/** Onboarding: turn on the camera's Wi-Fi, join it in system settings, come back. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectScreen(
    connection: ConnectionState,
    busy: Boolean,
    host: String,
    onExpectCamera: () -> Unit,
    onConnect: () -> Unit,
    onRetrySession: () -> Unit,
) {
    val context = LocalContext.current
    val joined = connection == ConnectionState.Connected
    val working = connection == ConnectionState.Connecting || (joined && busy)
    val height = ButtonDefaults.MediumContainerHeight

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (working) {
                ContainedLoadingIndicator(Modifier.size(144.dp))
            } else {
                Surface(
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(144.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_wifi), contentDescription = null, Modifier.size(64.dp))
                    }
                }
            }
            Text(
                stringResource(
                    when {
                        working -> R.string.connect_working
                        joined -> R.string.connect_no_answer
                        else -> R.string.connect_title
                    },
                ),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            if (!working) {
                if (joined) {
                    Text(stringResource(R.string.connect_no_answer_body, host), textAlign = TextAlign.Center)
                } else {
                    Steps()
                    (connection as? ConnectionState.Failed)?.let {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(it.message, *it.args.toTypedArray()), Modifier.padding(16.dp))
                        }
                    }
                }
            }
            Button(
                onClick = {
                    if (joined) {
                        onRetrySession()
                    } else {
                        onExpectCamera()
                        context.openWifiSettings()
                    }
                },
                enabled = !(joined && busy),
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.fillMaxWidth().heightIn(min = height),
            ) {
                Text(
                    stringResource(if (joined) R.string.action_retry else R.string.action_wifi_settings),
                    style = ButtonDefaults.textStyleFor(height),
                )
            }
            if (!joined) {
                TextButton(onClick = onConnect, enabled = !working) {
                    Text(stringResource(R.string.action_already_joined))
                }
            }
        }
    }
}

@Composable
private fun Steps() {
    val steps = listOf(R.string.step_power, R.string.step_wifi_button, R.string.step_join)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        steps.forEachIndexed { index, text ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun Context.openWifiSettings() {
    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
}
