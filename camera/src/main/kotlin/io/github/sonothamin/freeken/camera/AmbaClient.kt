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

public data class DeviceInfo(
    val brand: String,
    val model: String,
    val chip: String,
    val firmware: String,
    val apiVersion: String,
)

public data class SettingOptions(val options: List<String>, val readOnly: Boolean)

public data class CardSpace(val freeBytes: Long, val totalBytes: Long?)

/** Blocking client for one camera session. Requests are serialised, as the camera expects. */
public class AmbaClient private constructor(
    private val config: CameraConfig,
    private val socket: Socket,
) : Closeable {
    private val reader = socket.getInputStream().reader(Charsets.UTF_8).buffered()
    private var token = 0

    // Refusals that will not change within a session, so these are not asked again.
    private var streamTypeRefused = false
    private var modeSettingsRefused = false

    /** Unsolicited camera events (msg_id 7). Seen only while a reply is being read. */
    @Volatile
    public var onNotification: ((String) -> Unit)? = null

    private fun request(msgId: Int, vararg extras: Pair<String, Any>): JsonObject =
        exchange(msgId, false, *extras)

    @Synchronized
    private fun exchange(msgId: Int, routine: Boolean, vararg extras: Pair<String, Any>): JsonObject {
        val fields = mapOf("msg_id" to msgId, "token" to token, *extras).mapValues { (_, v) ->
            if (v is Number) JsonPrimitive(v) else JsonPrimitive(v.toString())
        }
        val message = JsonObject(fields).toString()
        // Name the setting, so a refusal in the log says which one. SET_WIFI is excluded on purpose.
        val setting = extras.firstOrNull { it.first == "type" && msgId in SETTING_REQUESTS }?.second
        val label = describe(msgId) + setting?.let { " $it" }.orEmpty()
        val shown = if (msgId == SET_WIFI) JsonObject(fields + ("param" to JsonPrimitive("***"))).toString() else message
        ProtocolLog.add(LogLevel.SENT, "$label $shown", routine)
        val started = System.nanoTime()
        try {
            socket.getOutputStream().apply { write(message.toByteArray()) }.flush()
            repeat(MAX_UNRELATED) {
                val raw = reader.readJsonObject()
                val reply = try {
                    Json.parseToJsonElement(raw) as JsonObject
                } catch (e: IllegalArgumentException) {
                    ProtocolLog.add(LogLevel.ERROR, "Unreadable reply to $label: $raw")
                    throw IOException("Unreadable reply from camera", e)
                }
                val replyId = (reply["msg_id"] as? JsonPrimitive)?.intOrNull
                // Anything else is a notification (msg_id 7).
                if (replyId != msgId) {
                    ProtocolLog.add(LogLevel.RECEIVED, "while waiting for $label: $raw")
                    if (replyId == NOTIFICATION) (reply["type"].text ?: reply["param"].text)?.let { onNotification?.invoke(it) }
                    return@repeat
                }
                val millis = (System.nanoTime() - started) / 1_000_000
                val rval = (reply["rval"] as? JsonPrimitive)?.intOrNull ?: 0
                if (rval != 0) {
                    ProtocolLog.add(LogLevel.ERROR, "$label refused with rval $rval after $millis ms: $raw")
                    throw CameraRefused(msgId, rval)
                }
                ProtocolLog.add(LogLevel.RECEIVED, "$label ok in $millis ms: $raw", routine)
                return reply
            }
            throw IOException("No reply to request $msgId")
        } catch (e: CameraRefused) {
            throw e
        } catch (e: IOException) {
            ProtocolLog.add(LogLevel.ERROR, "$label failed: ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
    }

    public fun deviceInfo(): DeviceInfo {
        val reply = request(11)
        fun field(name: String) = reply[name].text.orEmpty()
        return DeviceInfo(field("brand"), field("model"), field("chip"), field("fw_ver"), field("api_ver"))
    }

    public fun battery(keepAlive: Boolean = false): Int? =
        exchange(13, keepAlive)["param"].text?.toIntOrNull()

    public fun startPreview() {
        // Some firmware only streams after this is set; others refuse the setting, which is fine.
        // Write it only when needed: some firmware refuses the write (rval -1).
        val current = attempt { request(1, "type" to "stream_out_type")["param"].text }
        if (current != "rtsp" && !streamTypeRefused) {
            streamTypeRefused = attempt { set("stream_out_type", "rtsp") } == null
        }
        request(259, "param" to "none_force")
    }

    public fun stopPreview() { request(260) }

    public fun setMode(mode: CameraMode) { request(mode.msgId) }

    public fun takePhoto() { request(769) }

    public fun startRecording() { request(513) }

    public fun stopRecording() { request(514) }

    public fun settings(): Map<String, String> =
        (request(3)["param"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            .flatMap { it.entries }.associate { it.key to it.value.text.orEmpty() }

    public fun options(name: String): SettingOptions {
        val reply = request(9, "param" to name)
        val options = (reply["options"] as? JsonArray).orEmpty().mapNotNull { it.text }
        return SettingOptions(options, readOnly = reply["permission"].text == "readonly")
    }

    /** Names of the settings that apply to the current capture mode. */
    public fun currentModeSettings(): Set<String> {
        if (modeSettingsRefused) return emptySet()
        return try {
            (request(2053)["param"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().flatMap { it.keys }.toSet()
        } catch (e: CameraRefused) {
            modeSettingsRefused = true
            throw e
        }
    }

    /** Seconds recorded so far. */
    public fun recordingSeconds(keepAlive: Boolean = false): Int? =
        exchange(515, keepAlive)["param"].text?.toIntOrNull()

    public fun powerOff() { request(12, "param" to "cam_off") }

    /** Takes effect after the camera restarts. The firmware keeps only the first 8 password characters. */
    public fun setWifi(name: String, password: String) {
        require(name.isNotBlank() && password.length == WIFI_PASSWORD_LENGTH)
        request(2055, "type" to name, "param" to password)
    }

    public fun set(name: String, value: String) { request(2, "type" to name, "param" to value) }

    /**
     * Firmware differs in how it lists files. First change into a media folder and list it,
     * then fall back to the vendor app's `photo` and `video` arguments.
     */
    public fun listMedia(): List<RemoteMedia> {
        val reported = attempt { request(11)["media_folder"].text }?.let(::unixPath)
        val roots = listOfNotNull(reported, "/tmp/SD0/DCIM", "/tmp/fuse_d/DCIM", "/var/www/DCIM").distinct()
        ProtocolLog.add(LogLevel.INFO, "Listing media; camera reports folder $reported; will try $roots")
        for (root in roots) {
            val found = attempt { listFolder(root, depth = 1) }
            if (found != null) {
                ProtocolLog.add(LogLevel.INFO, "Found ${found.size} files under $root")
                return found.sortedByDescending { it.name }
            }
            ProtocolLog.add(LogLevel.WARN, "Could not list $root, trying the next option")
        }
        // Seen on an H6s with a blank card: the media folder does not exist and listing is refused.
        if (attempt { cardIsBlank() } == true) {
            ProtocolLog.add(LogLevel.INFO, "The card holds no data, so there is no media to list")
            return emptyList()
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
        ProtocolLog.add(LogLevel.INFO, "Fallback photo/video listing returned ${found.size} files")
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
            ProtocolLog.add(LogLevel.INFO, "Opening data port ${config.host}:${config.dataPort} for ${media.path}")
            try {
                data.connect(InetSocketAddress(config.host, config.dataPort), config.timeoutMs)
            } catch (e: IOException) {
                ProtocolLog.add(LogLevel.ERROR, "Data port ${config.dataPort} failed: ${e.message}")
                throw e
            }
            data.soTimeout = config.timeoutMs
            request(261, "type" to "TCP", "param" to socket.localAddress.hostAddress.orEmpty())
            val reply = request(msgId, "param" to media.path, *extras)
            val size = reply["size"].text?.toLongOrNull() ?: throw IOException("Camera sent no file size")
            var left = size
            val input = data.getInputStream()
            val buffer = ByteArray(64 * 1024)
            while (left > 0) {
                val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (n < 0) {
                    ProtocolLog.add(LogLevel.ERROR, "Data port closed after ${size - left} of $size bytes")
                    throw IOException("Download ended early")
                }
                out.write(buffer, 0, n)
                left -= n
                if (!onProgress(1f - left.toFloat() / size)) {
                    request(1287, "param" to media.path)
                    throw TransferCancelled()
                }
            }
            ProtocolLog.add(LogLevel.INFO, "Received $size bytes of ${media.path}")
        }
    }

    public fun cardSpace(): CardSpace? {
        fun read(type: String) = request(5, "type" to type)["param"].text?.toLongOrNull()
        val free = read("free") ?: return null
        val total = attempt { read("total") }
        // Firmware disagrees on the unit (KB or bytes). No card holds 4 TB, so a bigger number is bytes.
        val unit = if ((total ?: free) > MAX_PLAUSIBLE_KB) 1L else 1024L
        return CardSpace(free * unit, total?.times(unit))
    }

    private fun cardIsBlank(): Boolean {
        val space = cardSpace() ?: return false
        val total = space.totalBytes ?: return false
        return total - space.freeBytes < BLANK_CARD_BYTES
    }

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
        private const val BLANK_CARD_BYTES = 1L shl 20
        private val SETTING_REQUESTS = setOf(1, 2)
        private const val MAX_UNRELATED = 20
        private const val NOTIFICATION = 7
        private const val SET_WIFI = 2055
        private const val MAX_PLAUSIBLE_KB = 4_000_000_000L

        /** Length of Wi-Fi password the camera accepts. */
        public const val WIFI_PASSWORD_LENGTH: Int = 8

        private const val ATTEMPTS = 10
        private const val RETRY_DELAY_MS = 500L

        private val NAMES = mapOf(
            1 to "get", 2 to "set", 3 to "get all settings", 4 to "format card", 5 to "card space",
            9 to "list options", 11 to "device info", 13 to "battery", 257 to "start session",
            258 to "stop session", 259 to "start preview", 260 to "stop preview", 261 to "register client",
            513 to "start recording", 514 to "stop recording", 769 to "take photo", 1025 to "thumbnail",
            1281 to "delete file", 1282 to "list files", 1283 to "change folder", 1285 to "download",
            1287 to "cancel download", 268435969 to "photo mode", 268435970 to "video mode",
            268435977 to "start timelapse", 268435978 to "stop timelapse", 12 to "power off",
            515 to "record time", 2053 to "current mode settings", 2055 to "set Wi-Fi",
        )

        private fun describe(msgId: Int): String = "[${NAMES[msgId] ?: "unknown"} $msgId]"

        public fun connect(config: CameraConfig): AmbaClient {
            repeat(ATTEMPTS - 1) {
                try {
                    return open(config)
                } catch (e: ConnectException) {
                    ProtocolLog.add(LogLevel.WARN, "Control connection attempt ${it + 1}/$ATTEMPTS: ${e.message}")
                    Thread.sleep(RETRY_DELAY_MS)
                }
            }
            return open(config)
        }

        private fun open(config: CameraConfig): AmbaClient {
            val socket = Socket()
            ProtocolLog.add(LogLevel.INFO, "Connecting to ${config.host}:${config.controlPort}")
            try {
                socket.connect(InetSocketAddress(config.host, config.controlPort), config.timeoutMs)
                socket.soTimeout = config.timeoutMs
                val client = AmbaClient(config, socket)
                client.token = client.request(257)["param"].text?.toIntOrNull()
                    ?: throw IOException("Camera did not start a session")
                return client
            } catch (e: IOException) {
                ProtocolLog.add(LogLevel.ERROR, "Session not started: ${e.javaClass.simpleName}: ${e.message}")
                socket.close()
                throw e
            }
        }
    }
}
