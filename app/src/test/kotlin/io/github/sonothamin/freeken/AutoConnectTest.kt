package io.github.sonothamin.freeken

import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.data.shouldAutoConnect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoConnectTest {
    @Test
    fun reconnectsOnlyWhenWanted() {
        assertTrue(shouldAutoConnect(ConnectionState.Disconnected, userDisconnected = false))
        assertTrue(shouldAutoConnect(ConnectionState.Connecting, userDisconnected = false))
        assertFalse(shouldAutoConnect(ConnectionState.Connected, userDisconnected = false))
        assertFalse(shouldAutoConnect(ConnectionState.Disconnected, userDisconnected = true))
    }
}
