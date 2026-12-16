package io.github.sonothamin.freeken.data

import android.net.MacAddress
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import androidx.annotation.RequiresApi
import io.github.sonothamin.freeken.camera.CameraNetwork
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.CameraEndpoints
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android drops Wi-Fi networks without internet in favour of mobile data, which would route our
 * traffic away from the camera. This binds the whole process to the camera's Wi-Fi instead
 * (standard ConnectivityManager API), after checking the gateway is the camera's address.
 */
class WifiBinder(context: Context) {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var callback: ConnectivityManager.NetworkCallback? = null

    /** Binds to whichever Wi-Fi the phone has already joined. */
    fun connect() {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        start(request, JOINED_TIMEOUT_MS)
    }

    /** Joins [target] (hidden SSIDs included), then binds the process to it. */
    fun connect(target: CameraNetwork) {
        release()
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> start(specifierRequest(target), APPROVAL_TIMEOUT_MS)
            joinLegacy(target) -> connect()
            else -> _state.value = ConnectionState.Failed(R.string.error_join)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun specifierRequest(target: CameraNetwork): NetworkRequest {
        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid(target.ssid)
            .setIsHiddenSsid(target.hidden)
        target.bssid?.let { specifier.setBssid(MacAddress.fromString(it)) }
        if (target.password.isNotEmpty()) specifier.setWpa2Passphrase(target.password)
        return NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier.build())
            .build()
    }

    /** Android 8 and 9 have no specifier API, so add and enable a classic network entry. */
    @Suppress("DEPRECATION")
    private fun joinLegacy(target: CameraNetwork): Boolean {
        val config = WifiConfiguration().apply {
            SSID = "\"${target.ssid}\""
            hiddenSSID = target.hidden
            if (target.password.isEmpty()) {
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
            } else {
                preSharedKey = "\"${target.password}\""
            }
        }
        return try {
            val id = wifi.addNetwork(config)
            id != -1 && wifi.enableNetwork(id, true)
        } catch (_: SecurityException) {
            false
        }
    }

    private fun start(request: NetworkRequest, timeoutMs: Int) {
        release()
        _state.value = ConnectionState.Connecting

        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                val isCamera = linkProperties.routes.any { it.gateway?.hostAddress == CameraEndpoints.HOST } ||
                    linkProperties.linkAddresses.any {
                        it.address.hostAddress?.startsWith(CameraEndpoints.SUBNET_PREFIX) == true
                    }
                if (isCamera) {
                    cm.bindProcessToNetwork(network)
                    _state.value = ConnectionState.Connected
                } else {
                    release()
                    _state.value = ConnectionState.Failed(R.string.error_not_camera_network, CameraEndpoints.HOST)
                }
            }

            override fun onLost(network: Network) {
                release()
                _state.value = ConnectionState.Disconnected
            }

            override fun onUnavailable() {
                release()
                _state.value = ConnectionState.Failed(R.string.error_join)
            }
        }
        callback = cb
        cm.requestNetwork(request, cb, timeoutMs)
    }

    fun disconnect() {
        release()
        _state.value = ConnectionState.Disconnected
    }

    private fun release() {
        cm.bindProcessToNetwork(null)
        callback?.let {
            try {
                cm.unregisterNetworkCallback(it)
            } catch (_: IllegalArgumentException) {
                // already released by the system
            }
        }
        callback = null
    }

    private companion object {
        const val JOINED_TIMEOUT_MS = 10_000

        // Android shows an approval dialog first, so allow the user time to answer it.
        const val APPROVAL_TIMEOUT_MS = 45_000
    }
}
