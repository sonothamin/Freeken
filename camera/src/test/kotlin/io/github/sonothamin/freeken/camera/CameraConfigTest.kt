package io.github.sonothamin.freeken.camera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CameraConfigTest {
    @Test
    fun `defaults are valid and build the stream url`() {
        val config = CameraConfig()

        assertTrue(config.isValid)
        assertEquals("rtsp://192.168.1.1:554/MJPG?W=720&H=400&Q=50&BR=5000000/", config.streamUrl)
        assertEquals("192.168.1.", config.subnetPrefix)
    }

    @Test
    fun `bad address or port is rejected`() {
        assertFalse(CameraConfig(host = "192.168.1.999").isValid)
        assertFalse(CameraConfig(ftpPort = 0).isValid)
    }
}
