package io.github.sonothamin.freeken.camera

import org.mockftpserver.fake.FakeFtpServer
import org.mockftpserver.fake.UserAccount
import org.mockftpserver.fake.filesystem.DirectoryEntry
import org.mockftpserver.fake.filesystem.FileEntry
import org.mockftpserver.fake.filesystem.UnixFakeFileSystem
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CameraFtpClientTest {
    private val server = FakeFtpServer()
    private val creds = FtpCredentials("cam", "secret")

    @BeforeTest
    fun start() {
        server.serverControlPort = 0
        server.addUserAccount(UserAccount(creds.user, creds.password, "/"))
        server.fileSystem = UnixFakeFileSystem().apply {
            add(DirectoryEntry("/DCIM"))
            add(FileEntry("/DCIM/IMG_0001.JPG", "photo-bytes"))
            add(FileEntry("/DCIM/VID_0001.mp4", "video-bytes"))
            add(FileEntry("/DCIM/notes.txt", "ignored"))
        }
        server.start()
    }

    @AfterTest
    fun stop() = server.stop()

    private fun connect() = CameraFtpClient.connect("127.0.0.1", server.serverControlPort, creds)

    @Test
    fun `lists only photos and videos, recursively`() {
        connect().use { client ->
            val names = client.listMedia().map { it.name }.sorted()
            assertEquals(listOf("IMG_0001.JPG", "VID_0001.mp4"), names)
        }
    }

    @Test
    fun `downloads file contents`() {
        connect().use { client ->
            val out = ByteArrayOutputStream()
            client.download("/DCIM/IMG_0001.JPG", out)
            assertEquals("photo-bytes", out.toString(Charsets.UTF_8))
        }
    }

    @Test
    fun `deletes a file`() {
        connect().use { client ->
            client.delete("/DCIM/VID_0001.mp4")
            assertEquals(listOf("IMG_0001.JPG"), client.listMedia().map { it.name })
        }
    }

    @Test
    fun `wrong password fails with IOException`() {
        assertFailsWith<IOException> {
            CameraFtpClient.connect("127.0.0.1", server.serverControlPort, FtpCredentials("cam", "nope"))
        }
    }
}
