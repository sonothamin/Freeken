package io.github.sonothamin.freeken.data

import java.net.Inet4Address
import io.github.sonothamin.freeken.camera.CameraConfig
import android.net.MacAddress
import android.net.wifi.WifiNetworkSpecifier
import io.github.sonothamin.freeken.camera.CameraNetwork
import io.github.sonothamin.freeken.camera.LogLevel
import io.github.sonothamin.freeken.camera.ProtocolLog
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import io.github.sonothamin.freeken.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android drops Wi-Fi networks without internet in favour of mobile data, which would route our
 * traffic away from the camera. This binds the whole process to the camera's Wi-Fi instead
 * (standard ConnectivityManager API), after checking the gateway is the camera's address.
 */
class WifiBinder(context: Context, private val config: () -> CameraConfig) {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var callback: ConnectivityManager.NetworkCallback? = null

    /** Binds to whichever Wi-Fi the phone has already joined. */
    fun connect() {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        ProtocolLog.add(LogLevel.INFO, "Wi-Fi: using the network the phone is on")
        start(request, JOINED_TIMEOUT_MS)
    }

    /** Joins [target] (hidden SSIDs included), then binds the process to it. */
    fun connect(target: CameraNetwork) {
        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid(target.ssid)
            .setIsHiddenSsid(target.hidden)
        target.bssid?.let { specifier.setBssid(MacAddress.fromString(it)) }
        if (target.password.isNotEmpty()) specifier.setWpa2Passphrase(target.password)
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier.build())
            .build()
        ProtocolLog.add(LogLevel.INFO, "Wi-Fi: joining \"${target.ssid}\" (hidden=${target.hidden})")
        start(request, APPROVAL_TIMEOUT_MS)
    }

    private fun start(request: NetworkRequest, timeoutMs: Int) {
        release()
        _state.value = ConnectionState.Connecting

        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                // The first callbacks can arrive before DHCP finishes: wait for an IPv4 address.
                val address = linkProperties.linkAddresses
                    .firstOrNull { it.address is Inet4Address }?.address?.hostAddress ?: return
                val current = config()
                val isCamera = !current.verifyCameraNetwork ||
                    linkProperties.routes.any { it.gateway?.hostAddress == current.host } ||
                    address.startsWith(current.subnetPrefix)
                ProtocolLog.add(LogLevel.INFO, "Wi-Fi: got $address, camera network=$isCamera")
                if (isCamera) {
                    cm.bindProcessToNetwork(network)
                    _state.value = ConnectionState.Connected
                } else {
                    release()
                    _state.value = ConnectionState.Failed(R.string.error_not_camera_network,
                        listOf(current.host, address),
                    )
                }
            }

            override fun onLost(network: Network) {
                ProtocolLog.add(LogLevel.WARN, "Wi-Fi: network lost")
                release()
                _state.value = ConnectionState.Disconnected
            }

            override fun onUnavailable() {
                ProtocolLog.add(LogLevel.ERROR, "Wi-Fi: network unavailable (timed out or declined)")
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
