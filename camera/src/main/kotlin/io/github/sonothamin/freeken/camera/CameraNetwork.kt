package io.github.sonothamin.freeken.camera

/** A Wi-Fi network the user wants to join. */
public data class CameraNetwork(
    val ssid: String,
    val password: String = "",
    val bssid: String? = null,
    val hidden: Boolean = false,
)

/** One access point from a scan. [ssid] is empty when the access point hides its name. */
public data class ScannedNetwork(
    val ssid: String,
    val bssid: String,
    val level: Int,
    val secured: Boolean,
) {
    public val likelyCamera: Boolean get() = CAMERA_NAME.containsMatchIn(ssid)

    public companion object {
        private val CAMERA_NAME = Regex("icam|eken|^h[389](r|s|pro|plus)?|^v8", RegexOption.IGNORE_CASE)

        /** One row per access point: likely cameras first, then strongest signal. */
        public fun ranked(networks: List<ScannedNetwork>): List<ScannedNetwork> =
            networks.distinctBy { it.bssid }
                .sortedWith(compareByDescending<ScannedNetwork> { it.likelyCamera }.thenByDescending { it.level })
    }
}
