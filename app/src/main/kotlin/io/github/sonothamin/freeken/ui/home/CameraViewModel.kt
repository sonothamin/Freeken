package io.github.sonothamin.freeken.ui.home

import io.github.sonothamin.freeken.camera.CameraNetwork
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.CameraFtpClient
import io.github.sonothamin.freeken.camera.RemoteMedia
import io.github.sonothamin.freeken.data.ConnectionState
import io.github.sonothamin.freeken.data.SettingsStore
import io.github.sonothamin.freeken.data.WifiBinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val wifi = WifiBinder(application)
    private val settings = SettingsStore(application)

    val connection: StateFlow<ConnectionState> = wifi.state

    private val _media = MutableStateFlow<MediaState>(MediaState.Idle)
    val media: StateFlow<MediaState> = _media.asStateFlow()

    /** Remote paths with a download or delete in flight. */
    private val _busy = MutableStateFlow<Set<String>>(emptySet())
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    val ftpUser: String get() = settings.ftpUser
    val ftpPassword: String get() = settings.ftpPassword

    fun connect() = wifi.connect()

    fun connect(target: CameraNetwork) = wifi.connect(target)

    fun disconnect() {
        wifi.disconnect()
        _media.value = MediaState.Idle
    }

    fun saveCredentials(user: String, password: String) = settings.saveCredentials(user, password)

    fun refreshMedia() {
        if (_media.value is MediaState.Loading) return
        _media.value = MediaState.Loading
        viewModelScope.launch {
            _media.value = try {
                val items = withContext(Dispatchers.IO) {
                    CameraFtpClient.connect(credentials = settings.credentials()).use { it.listMedia() }
                }
                MediaState.Loaded(items)
            } catch (e: IOException) {
                MediaState.Error(ftpError(e))
            }
        }
    }

    fun download(item: RemoteMedia) {
        if (!markBusy(item)) return
        viewModelScope.launch {
            val message = try {
                val file = withContext(Dispatchers.IO) { downloadToAppStorage(item) }
                string(R.string.media_saved, file.absolutePath)
            } catch (e: IOException) {
                ftpError(e)
            }
            _busy.update { it - item.path }
            messageChannel.trySend(message)
        }
    }

    fun delete(item: RemoteMedia) {
        if (!markBusy(item)) return
        viewModelScope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    CameraFtpClient.connect(credentials = settings.credentials()).use { it.delete(item.path) }
                }
                _media.update { state ->
                    if (state is MediaState.Loaded) state.copy(items = state.items - item) else state
                }
                string(R.string.media_deleted, item.name)
            } catch (e: IOException) {
                ftpError(e)
            }
            _busy.update { it - item.path }
            messageChannel.trySend(message)
        }
    }

    private fun markBusy(item: RemoteMedia): Boolean {
        var added = false
        _busy.update { current ->
            added = item.path !in current
            if (added) current + item.path else current
        }
        return added
    }

    private fun downloadToAppStorage(item: RemoteMedia): File {
        val app = getApplication<Application>()
        val dir = app.getExternalFilesDir(null)?.resolve("Freeken")?.also { it.mkdirs() } ?: app.filesDir
        // The name comes from the camera's FTP listing: never trust it as a path.
        val safeName = File(item.name).name.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "media"
        val target = File(dir, safeName)
        try {
            CameraFtpClient.connect(credentials = settings.credentials()).use { client ->
                target.outputStream().use { client.download(item.path, it) }
            }
        } catch (e: IOException) {
            target.delete()
            throw e
        }
        return target
    }

    private fun ftpError(e: IOException) = string(R.string.error_ftp, e.message.orEmpty())

    private fun string(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    override fun onCleared() {
        wifi.disconnect()
    }
}
