package io.github.sonothamin.freeken.data

import android.content.Context
import io.github.sonothamin.freeken.camera.FtpCredentials

/**
 * Camera FTP login. The camera's FTP is unencrypted with a static login, so this is not a secret
 * worth a keystore; plain SharedPreferences is enough.
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var ftpUser: String
        get() = prefs.getString(KEY_USER, "").orEmpty()
        private set(value) = prefs.edit().putString(KEY_USER, value).apply()

    var ftpPassword: String
        get() = prefs.getString(KEY_PASSWORD, "").orEmpty()
        private set(value) = prefs.edit().putString(KEY_PASSWORD, value).apply()

    fun saveCredentials(user: String, password: String) {
        ftpUser = user.trim()
        ftpPassword = password
    }

    fun credentials(): FtpCredentials =
        if (ftpUser.isBlank()) FtpCredentials.ANONYMOUS else FtpCredentials(ftpUser, ftpPassword)

    private companion object {
        const val KEY_USER = "ftp_user"
        const val KEY_PASSWORD = "ftp_password"
    }
}
