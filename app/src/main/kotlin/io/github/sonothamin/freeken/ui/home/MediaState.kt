package io.github.sonothamin.freeken.ui.home

import io.github.sonothamin.freeken.camera.RemoteMedia

sealed interface MediaState {
    data object Idle : MediaState
    data object Loading : MediaState
    data class Loaded(val items: List<RemoteMedia>) : MediaState
    data class Error(val message: String) : MediaState
}
