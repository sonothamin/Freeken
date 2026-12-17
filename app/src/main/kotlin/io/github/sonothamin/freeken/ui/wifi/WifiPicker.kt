package io.github.sonothamin.freeken.ui.wifi

import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.CameraNetwork
import io.github.sonothamin.freeken.camera.ScannedNetwork
import io.github.sonothamin.freeken.data.WifiScanner

private fun Context.hasFineLocation() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.locationEnabled() =
    LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))

/** In-app network list, for cameras the system Wi-Fi picker does not offer. */
@Composable
fun WifiPicker(onConnect: (CameraNetwork) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasFineLocation()) }
    var locationOn by remember { mutableStateOf(context.locationEnabled()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = context.hasFineLocation()
        denied = !granted
    }
    // The user may change either one in system settings and come back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = context.hasFineLocation()
        locationOn = context.locationEnabled()
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            !granted -> {
                Text(stringResource(R.string.wifi_permission))
                Button(onClick = {
                    request.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }) { Text(stringResource(R.string.wifi_grant)) }
                if (denied) {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }) { Text(stringResource(R.string.wifi_app_settings)) }
                }
            }
            !locationOn -> {
                Text(stringResource(R.string.wifi_location_off))
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) {
                    Text(stringResource(R.string.wifi_location_settings))
                }
            }
            else -> NetworkList(onConnect)
        }
    }
}

@Composable
private fun NetworkList(onConnect: (CameraNetwork) -> Unit) {
    val context = LocalContext.current
    val scanner = remember { WifiScanner(context) }
    val networks by remember { scanner.results() }.collectAsStateWithLifecycle(emptyList<ScannedNetwork>())
    var joining by remember { mutableStateOf<CameraNetwork?>(null) }

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.wifi_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        FilledTonalButton(onClick = scanner::scan) { Text(stringResource(R.string.wifi_scan)) }
    }
    TextButton(onClick = { joining = CameraNetwork(ssid = "", hidden = true) }) {
        Text(stringResource(R.string.wifi_add_hidden))
    }
    if (networks.isEmpty()) Text(stringResource(R.string.wifi_empty))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(networks, key = { it.bssid }) { network ->
            val hidden = network.ssid.isEmpty()
            val signal = if (network.likelyCamera) R.string.wifi_likely_camera else R.string.wifi_signal
            val container = if (network.likelyCamera) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = container)) {
                ListItem(
                    leadingContent = if (network.likelyCamera) {
                        { Icon(painterResource(R.drawable.ic_camera), contentDescription = null) }
                    } else {
                        null
                    },
                    headlineContent = {
                        Text(if (hidden) stringResource(R.string.wifi_hidden) else network.ssid)
                    },
                    supportingContent = { Text("${stringResource(signal, network.level)} · ${network.bssid}") },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        val target = CameraNetwork(network.ssid, bssid = network.bssid, hidden = hidden)
                        if (hidden || network.secured) joining = target else onConnect(target)
                    },
                )
            }
        }
    }

    joining?.let { target ->
        JoinDialog(target, onDismiss = { joining = null }) {
            joining = null
            onConnect(it)
        }
    }
}

@Composable
private fun JoinDialog(initial: CameraNetwork, onDismiss: () -> Unit, onJoin: (CameraNetwork) -> Unit) {
    var ssid by remember { mutableStateOf(initial.ssid) }
    var password by remember { mutableStateOf("") }
    // WPA2 passphrases are 8 to 63 characters; anything else would crash the platform builder.
    val valid = ssid.isNotBlank() && ssid.toByteArray().size <= 32 &&
        (password.isEmpty() || (password.length in 8..63 && password.all { it.code in 32..126 }))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_join_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = { Text(stringResource(R.string.wifi_ssid)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.wifi_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onJoin(initial.copy(ssid = ssid, password = password)) },
            ) { Text(stringResource(R.string.wifi_join)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
