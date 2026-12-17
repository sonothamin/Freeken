package io.github.sonothamin.freeken.ui

import kotlinx.coroutines.delay
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import io.github.sonothamin.freeken.camera.TransferCancelled
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.AmbaClient
import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.CameraMode
import io.github.sonothamin.freeken.camera.CameraRefused
import io.github.sonothamin.freeken.camera.CardSpace
import io.github.sonothamin.freeken.camera.DeviceInfo
import io.github.sonothamin.freeken.camera.LogLevel
import io.github.sonothamin.freeken.camera.ProtocolLog
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.data.SettingsStore
import io.github.sonothamin.freeken.data.shouldAutoConnect
import io.github.sonothamin.freeken.data.WifiBinder
import io.github.sonothamin.freeken.data.saveToGallery
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class CaptureMode { PHOTO, VIDEO, TIMELAPSE }

data class CameraState(
    val ready: Boolean = false,
    val busy: Boolean = false,
    val preview: Boolean = false,
    val recording: Boolean = false,
    val mode: CameraMode = CameraMode.VIDEO,
    val info: DeviceInfo? = null,
    val modeSettings: Set<String> = emptySet(),
    val battery: Int? = null,
    val media: List<RemoteMedia> = emptyList(),
    val mediaLoading: Boolean = false,
    val mediaFailed: Boolean = false,
    val settings: Map<String, String> = emptyMap(),
    val timelapse: Boolean = false,
    val recordingSeconds: Int = 0,
    val space: CardSpace? = null,
    val progress: Float? = null,
    val thumbnails: Map<String, Bitmap> = emptyMap(),
)

/** A setting and the values the camera says it accepts. */
data class Choice(val name: String, val options: List<String>, val readOnly: Boolean)

private const val KEEP_ALIVE_SECONDS = 5

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val _config = MutableStateFlow(store.config)
    val config = _config.asStateFlow()
    private val wifi = WifiBinder(application) { _config.value }
    val connection = wifi.state
    private val _camera = MutableStateFlow(CameraState())
    val camera = _camera.asStateFlow()
    val choice = MutableStateFlow<Choice?>(null)
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()
    private var client: AmbaClient? = null
    private val lock = Mutex()

    init {
        viewModelScope.launch {
            wifi.state.collect { if (it == ConnectionState.Connected) openSession() else closeSession() }
        }
    }

    @Volatile
    private var cancelDownload = false

    init {
        // Keep-alive, battery and the recording timer.
        viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(1_000)
                val state = _camera.value
                if (state.recording) _camera.update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
                if (++tick % KEEP_ALIVE_SECONDS == 0 && state.ready && !state.busy) {
                    act(quiet = true) {
                        val level = session().battery(keepAlive = true)
                        _camera.update { it.copy(battery = level) }
                        if (_camera.value.recording && !_camera.value.timelapse) syncRecordingTime(keepAlive = true)
                    }
                }
            }
        }
    }

    private var userDisconnected = false
    private val _developerMode = MutableStateFlow(store.developerMode)
    val developerMode = _developerMode.asStateFlow()

    fun connect() {
        userDisconnected = false
        wifi.connect()
    }

    /** Called whenever the app comes to the front, for example back from system Wi-Fi settings. */
    fun autoConnect() {
        if (shouldAutoConnect(wifi.state.value, userDisconnected)) wifi.connect()
    }

    /** The user is heading to Wi-Fi settings to join the camera, so reconnect when they return. */
    fun expectCamera() {
        userDisconnected = false
    }

    fun disconnect() {
        userDisconnected = true
        wifi.disconnect()
    }

    fun setDeveloperMode(on: Boolean) {
        store.developerMode = on
        _developerMode.value = on
    }

    fun saveConfig(config: CameraConfig) {
        wifi.disconnect()
        store.config = config
        _config.value = config
        wifi.connect()
    }

    fun openSession() {
        if (client != null || _camera.value.busy) return
        act {
            val opened = AmbaClient.connect(_config.value)
            client = opened
            opened.onNotification = ::onCameraEvent
            val info = opened.deviceInfo()
            _camera.update { it.copy(ready = true, info = info) }
            _camera.update { it.copy(battery = opened.battery()) }
            // Optional on some firmware, so a refusal here must not block the session.
            val recording = try {
                opened.isRecording()
            } catch (_: CameraRefused) {
                false
            }
            _camera.update { it.copy(recording = recording) }
            if (recording) syncRecordingTime()
        }
    }

    /** Keeps the screen in step when recording is started or stopped on the camera itself. */
    private fun onCameraEvent(event: String) {
        when (event) {
            "start_normal_record" -> _camera.update {
                if (it.recording) it else it.copy(recording = true, recordingSeconds = 0)
            }
            "stop_normal_record" -> _camera.update { it.copy(recording = false) }
        }
    }

    /** Optional on some firmware: the local timer carries on if the camera refuses. */
    private fun syncRecordingTime(keepAlive: Boolean = false) {
        try {
            val seconds = session().recordingSeconds(keepAlive) ?: return
            _camera.update { it.copy(recordingSeconds = seconds) }
        } catch (_: CameraRefused) {
            // already logged
        }
    }

    private fun closeSession() {
        val old = client ?: return
        client = null
        _camera.value = CameraState()
        viewModelScope.launch(Dispatchers.IO) { old.close() }
    }

    /** Runs one camera operation at a time. A broken link ends the session; a refusal does not. */
    private fun act(quiet: Boolean = false, block: () -> Unit) {
        viewModelScope.launch {
            lock.withLock {
                if (!quiet) _camera.update { it.copy(busy = true) }
                try {
                    withContext(Dispatchers.IO) { block() }
                } catch (_: CameraRefused) {
                    // Already in the log with the full reply.
                    if (!quiet) report(R.string.error_refused)
                } catch (_: TransferCancelled) {
                    report(R.string.download_cancelled)
                } catch (e: IOException) {
                    ProtocolLog.add(LogLevel.ERROR, "Ending session: ${e.javaClass.simpleName}: ${e.message}")
                    report(R.string.error_link_lost)
                    closeSession()
                }
                _camera.update { it.copy(busy = false) }
            }
        }
    }

    private fun session() = client ?: throw IOException(getApplication<Application>().getString(R.string.error_session))

    private fun report(@StringRes id: Int, vararg args: Any) {
        messageChannel.trySend(getApplication<Application>().getString(id, *args))
    }

    fun startPreview() = act {
        session().startPreview()
        _camera.update { it.copy(preview = true) }
    }

    fun stopPreview() = act {
        _camera.update { it.copy(preview = false) }
        client?.stopPreview()
    }

    fun selectMode(target: CaptureMode) = act {
        val mode = if (target == CaptureMode.VIDEO) CameraMode.VIDEO else CameraMode.PHOTO
        pausingPreview { session().setMode(mode) }
        _camera.update { it.copy(mode = mode, timelapse = target == CaptureMode.TIMELAPSE) }
    }

    fun shutter(intervalSeconds: Int) = act {
        val state = _camera.value
        when {
            state.timelapse && state.recording -> session().stopTimelapse()
            state.timelapse -> {
                val settings = session().settings()
                val size = settings["photo_resolution"] ?: settings["photo_size"].orEmpty()
                session().startTimelapse(size, intervalSeconds)
            }
            state.mode == CameraMode.PHOTO -> pausingPreview { session().takePhoto() }
            state.recording -> session().stopRecording()
            else -> session().startRecording()
        }
        if (state.timelapse || state.mode == CameraMode.VIDEO) {
            _camera.update { it.copy(recording = !state.recording, recordingSeconds = 0) }
        }
    }

    private fun pausingPreview(block: () -> Unit) {
        val wasOn = _camera.value.preview
        if (wasOn) {
            _camera.update { it.copy(preview = false) }
            session().stopPreview()
        }
        try {
            block()
        } finally {
            if (wasOn && client != null) {
                session().startPreview()
                _camera.update { it.copy(preview = true) }
            }
        }
    }

    fun loadMedia() = act {
        _camera.update { it.copy(mediaLoading = true, mediaFailed = false) }
        try {
            val media = session().listMedia()
            _camera.update { it.copy(media = media) }
        } catch (e: IOException) {
            _camera.update { it.copy(mediaFailed = true) }
            throw e
        } finally {
            _camera.update { it.copy(mediaLoading = false) }
        }
    }

    /** Fetched one row at a time as rows appear. A missing thumbnail is not an error. */
    fun loadThumbnail(item: RemoteMedia) {
        if (item.path in _camera.value.thumbnails) return
        act(quiet = true) {
            // Never end the session over a preview image; the keep-alive notices a dead link.
            val bytes = try {
                session().thumbnail(item)
            } catch (e: IOException) {
                ProtocolLog.add(LogLevel.WARN, "No thumbnail for ${item.path}: ${e.message}")
                return@act
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bitmap == null) {
                ProtocolLog.add(LogLevel.WARN, "Thumbnail for ${item.path} is not an image (${bytes.size} bytes)")
                return@act
            }
            _camera.update { it.copy(thumbnails = it.thumbnails + (item.path to bitmap)) }
        }
    }

    fun download(item: RemoteMedia) = act {
        cancelDownload = false
        try {
            saveToGallery(getApplication(), item.name, item.isVideo) { out ->
                session().download(item, out) { done ->
                    _camera.update { it.copy(progress = done) }
                    !cancelDownload
                }
            }
            report(R.string.media_saved, item.name)
        } finally {
            _camera.update { it.copy(progress = null) }
        }
    }

    fun cancel() {
        cancelDownload = true
    }

    fun syncClock() = act {
        session().set("camera_clock", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
        report(R.string.clock_synced)
    }

    fun formatCard() = act {
        pausingPreview { session().formatCard() }
        _camera.update { it.copy(media = emptyList(), thumbnails = emptyMap(), space = optional { session().cardSpace() }) }
    }

    fun delete(item: RemoteMedia) = act {
        session().delete(item)
        _camera.update { it.copy(media = it.media - item) }
    }

    fun loadSettings() = act {
        val settings = session().settings()
        val space = optional { session().cardSpace() }
        val mode = optional { session().currentModeSettings() }.orEmpty()
        _camera.update { it.copy(settings = settings, space = space, modeSettings = mode) }
    }

    fun choose(name: String) = act {
        val result = session().options(name)
        choice.value = Choice(name, result.options, result.readOnly)
    }

    fun powerOff() = act {
        _camera.update { it.copy(preview = false) }
        session().powerOff()
        viewModelScope.launch { disconnect() }
    }

    fun setWifi(name: String, password: String) = act {
        session().setWifi(name, password)
        report(R.string.wifi_changed)
    }

    private fun <T> optional(block: () -> T): T? = try {
        block()
    } catch (_: CameraRefused) {
        null
    }

    fun apply(name: String, value: String) = act {
        choice.value = null
        pausingPreview { session().set(name, value) }
        _camera.update { it.copy(settings = it.settings + (name to value)) }
    }

    override fun onCleared() {
        val old = client
        client = null
        // viewModelScope is already cancelled here.
        Thread {
            old?.close()
            wifi.disconnect()
        }.start()
    }
}
