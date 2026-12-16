package io.github.sonothamin.freeken.camera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CameraEndpointsTest {
    @Test
    fun `default stream url matches the one documented by Hacken`() {
        assertEquals(
            "rtsp://192.168.1.1/MJPG?W=720&H=400&Q=50&BR=5000000/",
            CameraEndpoints.mjpegStreamUrl(),
        )
    }

    @Test
    fun `rejects out-of-range quality`() {
        assertFailsWith<IllegalArgumentException> { CameraEndpoints.mjpegStreamUrl(quality = 0) }
    }
}
