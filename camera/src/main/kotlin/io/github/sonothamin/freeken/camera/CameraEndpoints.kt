package io.github.sonothamin.freeken.camera

/**
 * Network layout observed on Eken cameras (H8R and similar) while they run as a Wi-Fi access point.
 *
 * Source: Hacken, "Reverse engineering the Eken Android App: Part 1" (see docs/PROTOCOL.md).
 * Values are model/firmware dependent; treat them as defaults, not guarantees.
 */
public object CameraEndpoints {
    /** The camera is its own DHCP server and always answers on this address. */
    public const val HOST: String = "192.168.1.1"

    /** Prefix of addresses the camera's DHCP server hands out. */
    public const val SUBNET_PREFIX: String = "192.168.1."

    /** PTP/IP (ISO 15740): control, configuration, notifications. */
    public const val PTP_IP_PORT: Int = 15740

    /** RTSP: live viewfinder stream (MJPEG over RTSP). */
    public const val RTSP_PORT: Int = 554

    /** FTP: media listing, download and deletion. */
    public const val FTP_PORT: Int = 21

    /**
     * Playback URL reported by the Hacken blog author for the H8R:
     * `rtsp://IP/MJPG?W=720&H=400&Q=50&BR=5000000/`.
     * Other models (e.g. H8 Plus) may expose a different path.
     */
    public fun mjpegStreamUrl(
        width: Int = 720,
        height: Int = 400,
        quality: Int = 50,
        bitrateBps: Int = 5_000_000,
    ): String {
        require(width > 0 && height > 0) { "width/height must be positive" }
        require(quality in 1..100) { "quality must be in 1..100" }
        require(bitrateBps > 0) { "bitrate must be positive" }
        return "rtsp://$HOST/MJPG?W=$width&H=$height&Q=$quality&BR=$bitrateBps/"
    }
}
