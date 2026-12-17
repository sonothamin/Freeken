package io.github.sonothamin.freeken.camera

import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AmbaClientTest {
    @Test
    fun `frames objects that contain braces in strings`() {
        val reader = """{"a":"}\"{","b":{"c":1}}{"d":2}""".reader()

        assertEquals("""{"a":"}\"{","b":{"c":1}}""", reader.readJsonObject())
        assertEquals("""{"d":2}""", reader.readJsonObject())
    }

    @Test
    fun `downloads exactly the announced bytes from the data port`() {
        ServerSocket(0).use { control ->
            ServerSocket(0).use { data ->
                thread {
                    control.accept().use { s ->
                        val input = s.getInputStream().reader()
                        fun answer(json: String) {
                            input.readJsonObject()
                            s.getOutputStream().write(json.toByteArray())
                        }
                        answer("""{"rval":0,"msg_id":257,"param":1}""")
                        data.accept().use { d ->
                            answer("""{"rval":0,"msg_id":261}""")
                            answer("""{"rval":0,"msg_id":1285,"size":3}""")
                            d.getOutputStream().write("abcXYZ".toByteArray())
                        }
                    }
                }
                val config = CameraConfig(host = "127.0.0.1", controlPort = control.localPort, dataPort = data.localPort)
                val out = ByteArrayOutputStream()
                AmbaClient.connect(config).use { it.download(RemoteMedia("/tmp/SD0/a.jpg", "a.jpg"), out) }

                assertEquals("abc", out.toString())
            }
        }
    }

    @Test
    fun `lists files under the directory the camera reports`() {
        ServerSocket(0).use { server ->
            thread {
                server.accept().use { s ->
                    val input = s.getInputStream().reader()
                    listOf(
                        """{"rval":0,"msg_id":257,"param":1}""",
                        """{"rval":0,"msg_id":11,"media_folder":"C:\\DCIM"}""",
                        """{"rval":0,"msg_id":1283,"pwd":"/tmp/fuse_d/DCIM"}""",
                        """{"rval":0,"msg_id":1282,"listing":[{"a.jpg":"1 bytes"}]}""",
                    ).forEach {
                        input.readJsonObject()
                        s.getOutputStream().write(it.toByteArray())
                    }
                }
            }
            AmbaClient.connect(CameraConfig(host = "127.0.0.1", controlPort = server.localPort)).use {
                assertEquals(listOf("/tmp/fuse_d/DCIM/a.jpg"), it.listMedia().map(RemoteMedia::path))
            }
        }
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

    @Test
    fun `logs every sent message and why a request was refused`() {
        ServerSocket(0).use { server ->
            thread {
                server.accept().use { s ->
                    val input = s.getInputStream().reader()
                    listOf(
                        """{"rval":0,"msg_id":257,"param":1}""",
                        """{"rval":-5,"msg_id":769}""",
                        """{"rval":0,"msg_id":258}""",
                    ).forEach {
                        input.readJsonObject()
                        s.getOutputStream().write(it.toByteArray())
                    }
                }
            }
            ProtocolLog.clear()
            AmbaClient.connect(CameraConfig(host = "127.0.0.1", controlPort = server.localPort)).use {
                assertFailsWith<CameraRefused> { it.takePhoto() }
            }

            val entries = ProtocolLog.entries()
            assertEquals(3, entries.count { it.level == LogLevel.SENT })
            assertTrue(entries.any { it.level == LogLevel.ERROR && "[take photo 769] refused with rval -5" in it.message })
        }
    }

    @Test
    fun `keep-alive traffic cannot push other entries out of the log`() {
        ProtocolLog.clear()
        ProtocolLog.add(LogLevel.ERROR, "important")
        repeat(5_000) { ProtocolLog.add(LogLevel.SENT, "battery", routine = true) }

        assertEquals("important", ProtocolLog.entries().first().message)
        assertEquals(101, ProtocolLog.entries().size)
    }

    @Test
    fun `reports events, converts card space and hides the Wi-Fi password in the log`() {
        ServerSocket(0).use { server ->
            thread {
                server.accept().use { s ->
                    val input = s.getInputStream().reader()
                    listOf(
                        """{"rval":0,"msg_id":257,"param":1}""",
                        """{"msg_id":7,"type":"start_normal_record"}{"rval":0,"msg_id":5,"param":1000}""",
                        """{"rval":0,"msg_id":5,"param":4000}""",
                        """{"rval":0,"msg_id":2055}""",
                        """{"rval":0,"msg_id":258}""",
                    ).forEach {
                        input.readJsonObject()
                        s.getOutputStream().write(it.toByteArray())
                    }
                }
            }
            ProtocolLog.clear()
            val events = mutableListOf<String>()
            AmbaClient.connect(CameraConfig(host = "127.0.0.1", controlPort = server.localPort)).use {
                it.onNotification = { event -> events += event }
                assertEquals(CardSpace(1_024_000, 4_096_000), it.cardSpace())
                it.setWifi("cam", "s3cretpw")
            }

            assertEquals(listOf("start_normal_record"), events)
            assertTrue(ProtocolLog.entries().none { "s3cretpw" in it.message })
        }
    }
}
