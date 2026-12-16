package io.github.sonothamin.freeken.camera

import kotlin.test.Test
import kotlin.test.assertEquals

class ScannedNetworkTest {
    private fun network(ssid: String, bssid: String, level: Int) = ScannedNetwork(ssid, bssid, level, false)

    @Test
    fun `cameras rank first, then signal, without duplicate access points`() {
        val home = network("Home", "a", -30)
        val camera = network("iCam-H8R", "b", -80)
        val hidden = network("", "c", -50)

        assertEquals(listOf(camera, home, hidden), ScannedNetwork.ranked(listOf(hidden, home, camera, home)))
    }
}
