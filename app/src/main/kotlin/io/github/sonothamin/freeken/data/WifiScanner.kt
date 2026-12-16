package io.github.sonothamin.freeken.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import io.github.sonothamin.freeken.camera.ScannedNetwork
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Wi-Fi scanning. Callers must hold ACCESS_FINE_LOCATION. */
class WifiScanner(context: Context) {
    private val context = context.applicationContext
    private val wifi = this.context.getSystemService(WifiManager::class.java)

    /** Emits the cached results at once, then again whenever the system finishes a scan. */
    fun results(): Flow<List<ScannedNetwork>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                trySend(read())
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(read())
        scan()
        awaitClose { context.unregisterReceiver(receiver) }
    }

    /** May be throttled by Android, in which case the cached results remain. */
    @Suppress("DEPRECATION")
    fun scan() {
        wifi.startScan()
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun read(): List<ScannedNetwork> = try {
        ScannedNetwork.ranked(
            wifi.scanResults.map { result ->
                ScannedNetwork(
                    ssid = result.SSID.orEmpty(),
                    bssid = result.BSSID,
                    level = result.level,
                    secured = listOf("WPA", "WEP", "SAE").any { it in result.capabilities },
                )
            },
        )
    } catch (_: SecurityException) {
        emptyList() // permission revoked while listening
    }
}
