package io.github.sonothamin.freeken.camera

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

class AmbaClientTest {
    @Test
    fun `frames objects that contain braces in strings`() {
        val reader = """{"a":"}\"{","b":{"c":1}}{"d":2}""".reader()

        assertEquals("""{"a":"}\"{","b":{"c":1}}""", reader.readJsonObject())
        assertEquals("""{"d":2}""", reader.readJsonObject())
    }

    @Test
    fun `starts a session and skips notifications`() {
        ServerSocket(0).use { server ->
            thread {
                server.accept().use { s ->
                    val input = s.getInputStream().reader()
                    input.readJsonObject()
                    s.getOutputStream().write("""{"rval":0,"msg_id":257,"param":4}""".toByteArray())
                    input.readJsonObject()
                    s.getOutputStream().write("""{"msg_id":7}{"rval":0,"msg_id":13,"param":"80"}""".toByteArray())
                }
            }
            AmbaClient.connect(CameraConfig(host = "127.0.0.1", controlPort = server.localPort)).use {
                assertEquals(80, it.battery())
            }
        }
    }
}
