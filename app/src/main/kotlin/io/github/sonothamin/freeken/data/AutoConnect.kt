package io.github.sonothamin.freeken.data

/** Connect on return to the app, unless already connected or the user chose to disconnect. */
fun shouldAutoConnect(state: ConnectionState, userDisconnected: Boolean): Boolean =
    !userDisconnected && state != ConnectionState.Connected
