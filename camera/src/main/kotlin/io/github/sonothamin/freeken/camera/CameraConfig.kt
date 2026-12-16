package io.github.sonothamin.freeken.camera

/** Ambarella (H6s) defaults, see docs/PROTOCOL.md. */
public data class CameraConfig(
    val host: String = "192.168.42.1",
    val controlPort: Int = 7878,
    val dataPort: Int = 8787,
    val rtspPort: Int = 554,
    val rtspPath: String = "live",
    val timeoutMs: Int = 12_000,
    val networkCachingMs: Int = 150,
    val rtspOverTcp: Boolean = true,
    val hardwareDecoding: Boolean = true,
    val verifyCameraNetwork: Boolean = true,
    val verboseVlc: Boolean = false,
) {
    public val isValid: Boolean
        get() = IPV4.matches(host) && listOf(controlPort, dataPort, rtspPort).all { it in 1..65535 } &&
            timeoutMs in 1_000..60_000 && networkCachingMs in 0..10_000

    public val streamUrl: String get() = "rtsp://$host:$rtspPort/${rtspPath.removePrefix("/")}"

    public val subnetPrefix: String get() = host.substringBeforeLast('.') + "."

    private companion object {
        private val IPV4 = Regex("""((25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(25[0-5]|2[0-4]\d|1?\d?\d)""")
    }
}
