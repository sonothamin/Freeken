package io.github.sonothamin.freeken.camera

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Blocking TCP connect test. */
public fun isPortOpen(host: String, port: Int, timeoutMs: Int = 2_000): Boolean = try {
    Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
    true
} catch (_: IOException) {
    false
}
