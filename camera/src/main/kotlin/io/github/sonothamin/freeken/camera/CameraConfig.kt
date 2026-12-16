package io.github.sonothamin.freeken.camera

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Everything model or firmware dependent about reaching a camera. Defaults follow docs/PROTOCOL.md. */
public data class CameraConfig(
    val host: String = CameraEndpoints.HOST,
    val ftpPort: Int = CameraEndpoints.FTP_PORT,
    val rtspPort: Int = CameraEndpoints.RTSP_PORT,
    val ptpPort: Int = CameraEndpoints.PTP_IP_PORT,
    val rtspPath: String = "MJPG?W=720&H=400&Q=50&BR=5000000/",
    val ftpTimeoutMs: Int = 8_000,
    val networkCachingMs: Int = 150,
    val rtspOverTcp: Boolean = true,
    val hardwareDecoding: Boolean = true,
    val verifyCameraNetwork: Boolean = true,
    val verboseVlc: Boolean = false,
) {
    public val isValid: Boolean
        get() = IPV4.matches(host) &&
            listOf(ftpPort, rtspPort, ptpPort).all { it in 1..65535 } &&
            ftpTimeoutMs in 1_000..60_000 &&
            networkCachingMs in 0..10_000

    public val streamUrl: String get() = "rtsp://$host:$rtspPort/${rtspPath.removePrefix("/")}"

    /** Assumes a /24, which is what the camera's DHCP server hands out. */
    public val subnetPrefix: String get() = host.substringBeforeLast('.') + "."

    private companion object {
        private val IPV4 = Regex("""((25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(25[0-5]|2[0-4]\d|1?\d?\d)""")
    }
}

/** Blocking TCP connect test. */
public fun isPortOpen(host: String, port: Int, timeoutMs: Int = 2_000): Boolean = try {
    Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
    true
} catch (_: IOException) {
    false
}
