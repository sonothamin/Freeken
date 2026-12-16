package io.github.sonothamin.freeken.data

import androidx.annotation.StringRes

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
    data class Failed(@StringRes val message: Int, val args: List<String> = emptyList()) : ConnectionState
}
