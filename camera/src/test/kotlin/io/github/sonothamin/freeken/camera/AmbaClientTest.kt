package io.github.sonothamin.freeken.camera

import java.io.ByteArrayOutputStream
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
}
