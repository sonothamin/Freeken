package io.github.sonothamin.freeken.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.AmbaClient
import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.CameraMode
import io.github.sonothamin.freeken.camera.CameraNetwork
import io.github.sonothamin.freeken.camera.CameraRefused
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.data.SettingsStore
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

data class CameraState(
    val ready: Boolean = false,
    val busy: Boolean = false,
    val preview: Boolean = false,
    val recording: Boolean = false,
    val mode: CameraMode = CameraMode.VIDEO,
    val model: String = "",
    val battery: Int? = null,
    val media: List<RemoteMedia> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
)

/** A setting and the values the camera says it accepts. */
data class Choice(val name: String, val options: List<String>)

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

    fun connect() = wifi.connect()

    fun connect(target: CameraNetwork) = wifi.connect(target)

    fun disconnect() = wifi.disconnect()

    fun saveConfig(config: CameraConfig) {
        disconnect()
        store.config = config
        _config.value = config
    }

    fun openSession() {
        if (client != null || _camera.value.busy) return
        act {
            val opened = AmbaClient.connect(_config.value)
            client = opened
            _camera.update { it.copy(ready = true, model = opened.model()) }
            _camera.update { it.copy(battery = opened.battery()) }
        }
    }

    private fun closeSession() {
        val old = client ?: return
        client = null
        _camera.value = CameraState()
        viewModelScope.launch(Dispatchers.IO) { old.close() }
    }

    /** Runs one camera operation at a time. A broken link ends the session; a refusal does not. */
    private fun act(block: () -> Unit) {
        viewModelScope.launch {
            lock.withLock {
                _camera.update { it.copy(busy = true) }
                try {
                    withContext(Dispatchers.IO) { block() }
                } catch (e: CameraRefused) {
                    report(e.message)
                } catch (e: IOException) {
                    report(e.message)
                    closeSession()
                }
                _camera.update { it.copy(busy = false) }
            }
        }
    }

    private fun session() = client ?: throw IOException(getApplication<Application>().getString(R.string.error_session))

    private fun report(text: String?) {
        messageChannel.trySend(text.orEmpty())
    }

    fun startPreview() = act {
        session().startPreview()
        _camera.update { it.copy(preview = true) }
    }

    fun stopPreview() = act {
        _camera.update { it.copy(preview = false) }
        client?.stopPreview()
    }

    fun setMode(mode: CameraMode) = act {
        pausingPreview { session().setMode(mode) }
        _camera.update { it.copy(mode = mode) }
    }

    fun shutter() = act {
        val state = _camera.value
        when {
            state.mode == CameraMode.PHOTO -> pausingPreview { session().takePhoto() }
            state.recording -> session().stopRecording()
            else -> session().startRecording()
        }
        if (state.mode == CameraMode.VIDEO) _camera.update { it.copy(recording = !state.recording) }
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
        val media = session().listMedia()
        _camera.update { it.copy(media = media) }
    }

    fun download(item: RemoteMedia) = act {
        saveToGallery(getApplication(), item.name, item.isVideo) { session().download(item, it) }
        report(getApplication<Application>().getString(R.string.media_saved, item.name))
    }

    fun delete(item: RemoteMedia) = act {
        session().delete(item)
        _camera.update { it.copy(media = it.media - item) }
    }

    fun loadSettings() = act {
        val settings = session().settings()
        _camera.update { it.copy(settings = settings) }
    }

    fun choose(name: String) = act { choice.value = Choice(name, session().options(name)) }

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
