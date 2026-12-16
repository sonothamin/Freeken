package io.github.sonothamin.freeken.camera

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import java.io.IOException
import java.io.OutputStream
import java.time.Duration
import java.time.Instant

/** FTP login. The vendor app uses a fixed pair (see docs/PROTOCOL.md); anonymous is the default. */
public data class FtpCredentials(val user: String, val password: String) {
    public companion object {
        public val ANONYMOUS: FtpCredentials = FtpCredentials("anonymous", "anonymous@")
    }
}

public enum class MediaKind {
    PHOTO,
    VIDEO,
    ;

    public companion object {
        private val photoExtensions = setOf("jpg", "jpeg")
        private val videoExtensions = setOf("mp4", "mov", "avi", "mkv", "ts", "3gp")

        /** Classifies a file by extension, or returns null if it is not camera media. */
        public fun fromName(name: String): MediaKind? = when (name.substringAfterLast('.', "").lowercase()) {
            in photoExtensions -> PHOTO
            in videoExtensions -> VIDEO
            else -> null
        }
    }
}

public data class RemoteMedia(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val kind: MediaKind,
    val modified: Instant?,
)

/**
 * Thin wrapper over Apache Commons Net's [FTPClient] for the camera's media store.
 * Blocking: call from a background dispatcher. Failures surface as [IOException].
 */
public class CameraFtpClient private constructor(private val ftp: FTPClient) : AutoCloseable {

    /** Recursively lists photos and videos below [root], newest first. */
    public fun listMedia(root: String = "/"): List<RemoteMedia> {
        val found = mutableListOf<RemoteMedia>()
        walk(root, MAX_DEPTH, found)
        return found.sortedByDescending { it.modified ?: Instant.EPOCH }
    }

    public fun download(path: String, out: OutputStream) {
        if (!ftp.retrieveFile(path, out)) throw IOException("Download failed: ${ftp.replyString.trim()}")
    }

    public fun delete(path: String) {
        if (!ftp.deleteFile(path)) throw IOException("Delete failed: ${ftp.replyString.trim()}")
    }

    override fun close() {
        try {
            if (ftp.isConnected) {
                try {
                    ftp.logout()
                } catch (_: IOException) {
                    // best effort: the camera may already have dropped us
                }
                ftp.disconnect()
            }
        } catch (_: IOException) {
            // nothing useful left to do
        }
    }

    private fun walk(dir: String, depth: Int, out: MutableList<RemoteMedia>) {
        val entries = ftp.listFiles(dir) ?: throw IOException("Cannot list $dir: ${ftp.replyString.trim()}")
        for (entry in entries) {
            val file: FTPFile = entry ?: continue
            val name = file.name ?: continue
            if (name == "." || name == "..") continue
            val path = if (dir.endsWith("/")) dir + name else "$dir/$name"
            when {
                file.isDirectory -> if (depth > 0) walk(path, depth - 1, out)
                file.isFile -> MediaKind.fromName(name)?.let {
                    out += RemoteMedia(path, name, file.size, it, file.timestampInstant)
                }
            }
        }
    }

    public companion object {
        private const val MAX_DEPTH = 3

        public fun connect(
            host: String = CameraEndpoints.HOST,
            port: Int = CameraEndpoints.FTP_PORT,
            credentials: FtpCredentials = FtpCredentials.ANONYMOUS,
            timeoutMs: Int = 8_000,
        ): CameraFtpClient {
            val ftp = FTPClient()
            ftp.connectTimeout = timeoutMs
            ftp.defaultTimeout = timeoutMs
            ftp.setDataTimeout(Duration.ofMillis(timeoutMs.toLong()))
            try {
                ftp.connect(host, port)
                if (!FTPReply.isPositiveCompletion(ftp.replyCode)) {
                    throw IOException("FTP refused: ${ftp.replyString.trim()}")
                }
                if (!ftp.login(credentials.user, credentials.password)) {
                    throw IOException("FTP login failed: ${ftp.replyString.trim()}")
                }
                ftp.enterLocalPassiveMode()
                ftp.setFileType(FTP.BINARY_FILE_TYPE)
                return CameraFtpClient(ftp)
            } catch (e: IOException) {
                try {
                    if (ftp.isConnected) ftp.disconnect()
                } catch (_: IOException) {
                    // keep the original failure
                }
                throw e
            }
        }
    }
}
