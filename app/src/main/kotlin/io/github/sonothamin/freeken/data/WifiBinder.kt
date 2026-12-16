package io.github.sonothamin.freeken.data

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

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var callback: ConnectivityManager.NetworkCallback? = null

    fun connect() {
        if (callback != null) return
        _state.value = ConnectionState.Connecting

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                val isCamera = linkProperties.routes.any {
                    it.isDefaultRoute && it.gateway?.hostAddress == CameraEndpoints.HOST
                }
                if (isCamera) {
                    cm.bindProcessToNetwork(network)
                    _state.value = ConnectionState.Connected
                } else {
                    cm.bindProcessToNetwork(null)
                    _state.value = ConnectionState.Failed(R.string.error_not_camera_network, CameraEndpoints.HOST)
                }
            }

            override fun onLost(network: Network) {
                cm.bindProcessToNetwork(null)
                _state.value = ConnectionState.Disconnected
            }

            override fun onUnavailable() {
                release()
                _state.value = ConnectionState.Failed(R.string.error_no_wifi)
            }
        }
        callback = cb
        cm.requestNetwork(request, cb, REQUEST_TIMEOUT_MS)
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
        const val REQUEST_TIMEOUT_MS = 10_000
    }
}
