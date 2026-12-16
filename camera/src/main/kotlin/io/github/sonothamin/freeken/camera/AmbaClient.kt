package io.github.sonothamin.freeken.camera

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.io.Reader
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** The camera answered, but refused the request. The session is still usable. */
public class CameraRefused(public val msgId: Int, public val rval: Int) :
    IOException("Camera refused request $msgId (code $rval)")

public class TransferCancelled : IOException("Download cancelled")

public enum class CameraMode(internal val msgId: Int) { PHOTO(268435969), VIDEO(268435970) }

public data class RemoteMedia(val path: String, val name: String) {
    public val isVideo: Boolean get() = name.substringAfterLast('.').lowercase() in setOf("mp4", "mov", "avi")
}

/** Reads one bare JSON object: the protocol has no length prefix or delimiter. */
internal fun Reader.readJsonObject(limit: Int = 1_000_000): String {
    val out = StringBuilder()
    var depth = 0
    var quoted = false
    var escaped = false
    while (out.length < limit) {
        val code = read()
        if (code < 0) throw IOException("Camera closed the connection")
        val c = code.toChar()
        if (depth == 0 && c != '{') continue
        out.append(c)
        when {
            escaped -> escaped = false
            quoted && c == '\\' -> escaped = true
            c == '"' -> quoted = !quoted
            quoted -> Unit
            c == '{' -> depth++
            c == '}' -> if (--depth == 0) return out.toString()
        }
    }
    throw IOException("Oversized reply from camera")
}

private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull

/** Blocking client for one camera session. Requests are serialised, as the camera expects. */
public class AmbaClient private constructor(
    private val config: CameraConfig,
    private val socket: Socket,
) : Closeable {
    private val reader = socket.getInputStream().reader(Charsets.UTF_8).buffered()
    private var token = 0

    @Synchronized
    private fun request(msgId: Int, vararg extras: Pair<String, Any>): JsonObject {
        val fields = mapOf("msg_id" to msgId, "token" to token, *extras).mapValues { (_, v) ->
            if (v is Number) JsonPrimitive(v) else JsonPrimitive(v.toString())
        }
        val message = JsonObject(fields).toString()
        ProtocolLog.add("> $message")
        socket.getOutputStream().apply { write(message.toByteArray()) }.flush()
        repeat(MAX_UNRELATED) {
            val reply = try {
                val raw = reader.readJsonObject()
                ProtocolLog.add("< $raw")
                Json.parseToJsonElement(raw) as JsonObject
            } catch (e: IllegalArgumentException) {
                throw IOException("Unreadable reply from camera", e)
            }
            // Anything else is a notification (msg_id 7).
            if ((reply["msg_id"] as? JsonPrimitive)?.intOrNull == msgId) {
                val rval = (reply["rval"] as? JsonPrimitive)?.intOrNull ?: 0
                if (rval != 0) throw CameraRefused(msgId, rval)
                return reply
            }
        }
        throw IOException("No reply to request $msgId")
    }

    public fun model(): String = request(11)["model"].text.orEmpty()

    public fun battery(): Int? = request(13)["param"].text?.toIntOrNull()

    public fun startPreview() { request(259, "param" to "none_force") }

    public fun stopPreview() { request(260) }

    public fun setMode(mode: CameraMode) { request(mode.msgId) }

    public fun takePhoto() { request(769) }

    public fun startRecording() { request(513) }

    public fun stopRecording() { request(514) }

    public fun settings(): Map<String, String> =
        (request(3)["param"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            .flatMap { it.entries }.associate { it.key to it.value.text.orEmpty() }

    public fun options(name: String): List<String> =
        (request(9, "param" to name)["options"] as? JsonArray).orEmpty().mapNotNull { it.text }

    public fun set(name: String, value: String) { request(2, "type" to name, "param" to value) }

    /**
     * Firmware differs in how it lists files. First change into a media folder and list it,
     * then fall back to the vendor app's `photo` and `video` arguments.
     */
    public fun listMedia(): List<RemoteMedia> {
        val reported = attempt { request(11)["media_folder"].text }?.let(::unixPath)
        val roots = listOfNotNull(reported, "/tmp/SD0/DCIM", "/tmp/fuse_d/DCIM", "/var/www/DCIM").distinct()
        for (root in roots) {
            val found = attempt { listFolder(root, depth = 1) }
            if (found != null) return found.sortedByDescending { it.name }
        }
        var refusal: CameraRefused? = null
        val found = listOf("photo", "video").flatMap { kind ->
            try {
                entries(request(1282, "param" to kind)).map { media(it, reported ?: roots.first()) }
            } catch (e: CameraRefused) {
                refusal = e
                emptyList()
            }
        }
        if (found.isEmpty()) refusal?.let { throw it }
        return found.distinctBy { it.path }.sortedByDescending { it.name }
    }

    private fun listFolder(folder: String, depth: Int): List<RemoteMedia> {
        // The reply names the real directory, which may differ from the one asked for.
        val pwd = request(1283, "param" to folder)["pwd"].text?.let(::unixPath) ?: folder
        val reply = attempt { request(1282, "param" to "-D -S") } ?: request(1282)
        val (files, folders) = entries(reply).partition { '.' in it.trimEnd('/').substringAfterLast('/') }
        val nested = if (depth > 0) {
            folders.flatMap { listFolder(media(it, pwd).path, depth - 1) }
        } else {
            emptyList()
        }
        return files.map { media(it, pwd) } + nested
    }

    private fun entries(reply: JsonObject): List<String> =
        (reply["listing"] as? JsonArray).orEmpty()
            .mapNotNull { if (it is JsonObject) it.keys.firstOrNull() else it.text }
            .filterNot { it.substringAfterLast('/').startsWith(".") || it.isEmpty() }

    private fun media(entry: String, folder: String): RemoteMedia {
        val clean = unixPath(entry).trimEnd('/')
        val path = if (clean.startsWith("/")) clean else folder.trimEnd('/') + "/" + clean
        return RemoteMedia(path, path.substringAfterLast('/'))
    }

    /** The camera may answer with Windows-style paths, which the vendor app maps to the SD mount. */
    private fun unixPath(path: String): String = path.replace('\\', '/').replaceFirst(Regex("^[Cc]:"), "/tmp/SD0")

    private fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (_: CameraRefused) {
        null
    }

    public fun delete(media: RemoteMedia) { request(1281, "param" to media.path) }

    /** Writes [media] to [out]. Returning false from [onProgress] cancels the transfer. */
    public fun download(media: RemoteMedia, out: OutputStream, onProgress: (Float) -> Boolean = { true }) {
        transfer(media, out, onProgress, 1285, "offset" to 0, "fetch_size" to 0)
    }

    public fun thumbnail(media: RemoteMedia): ByteArray = ByteArrayOutputStream().also {
        transfer(media, it, { true }, 1025, "type" to if (media.isVideo) "idr" else "thumb")
    }.toByteArray()

    /** The data socket must be open before the file is requested. */
    @Synchronized
    private fun transfer(
        media: RemoteMedia,
        out: OutputStream,
        onProgress: (Float) -> Boolean,
        msgId: Int,
        vararg extras: Pair<String, Any>,
    ) {
        Socket().use { data ->
            data.connect(InetSocketAddress(config.host, config.dataPort), config.timeoutMs)
            data.soTimeout = config.timeoutMs
            request(261, "type" to "TCP", "param" to socket.localAddress.hostAddress.orEmpty())
            val reply = request(msgId, "param" to media.path, *extras)
            val size = reply["size"].text?.toLongOrNull() ?: throw IOException("Camera sent no file size")
            var left = size
            val input = data.getInputStream()
            val buffer = ByteArray(64 * 1024)
            while (left > 0) {
                val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (n < 0) throw IOException("Download ended early")
                out.write(buffer, 0, n)
                left -= n
                if (!onProgress(1f - left.toFloat() / size)) {
                    request(1287, "param" to media.path)
                    throw TransferCancelled()
                }
            }
        }
    }

    public fun freeKilobytes(): Long? = request(5, "type" to "free")["param"].text?.toLongOrNull()

    /** True when the camera reports that it is already recording. */
    public fun isRecording(): Boolean = request(1, "type" to "app_status")["param"].text in setOf("record", "vf_record")

    /** Erases the whole SD card. */
    public fun formatCard() { request(4, "param" to "D:") }

    public fun startTimelapse(resolution: String, seconds: Int) {
        request(268435977, "resolution" to resolution, "time" to seconds.toString())
    }

    public fun stopTimelapse() { request(268435978) }

    override fun close() {
        try {
            socket.use { request(258) }
        } catch (_: IOException) {
            // the camera may already be gone
        }
    }

    public companion object {
        private const val MAX_UNRELATED = 20

        private const val ATTEMPTS = 10
        private const val RETRY_DELAY_MS = 500L

        public fun connect(config: CameraConfig): AmbaClient {
            repeat(ATTEMPTS - 1) {
                try {
                    return open(config)
                } catch (_: ConnectException) {
                    Thread.sleep(RETRY_DELAY_MS)
                }
            }
            return open(config)
        }

        private fun open(config: CameraConfig): AmbaClient {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(config.host, config.controlPort), config.timeoutMs)
                socket.soTimeout = config.timeoutMs
                val client = AmbaClient(config, socket)
                client.token = client.request(257)["param"].text?.toIntOrNull()
                    ?: throw IOException("Camera did not start a session")
                return client
            } catch (e: IOException) {
                socket.close()
                throw e
            }
        }
    }
}
