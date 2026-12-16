package io.github.sonothamin.freeken.data

import io.github.sonothamin.freeken.camera.CameraConfig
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

    /** Developer overrides. Anything invalid on disk falls back to the defaults. */
    var config: CameraConfig
        get() {
            val d = CameraConfig()
            return CameraConfig(
                host = prefs.getString("host", d.host) ?: d.host,
                ftpPort = prefs.getInt("ftp_port", d.ftpPort),
                rtspPort = prefs.getInt("rtsp_port", d.rtspPort),
                ptpPort = prefs.getInt("ptp_port", d.ptpPort),
                rtspPath = prefs.getString("rtsp_path", d.rtspPath) ?: d.rtspPath,
                ftpTimeoutMs = prefs.getInt("ftp_timeout", d.ftpTimeoutMs),
                networkCachingMs = prefs.getInt("caching", d.networkCachingMs),
                rtspOverTcp = prefs.getBoolean("rtsp_tcp", d.rtspOverTcp),
                hardwareDecoding = prefs.getBoolean("hw_decode", d.hardwareDecoding),
                verifyCameraNetwork = prefs.getBoolean("verify_network", d.verifyCameraNetwork),
                verboseVlc = prefs.getBoolean("verbose_vlc", d.verboseVlc),
            ).takeIf { it.isValid } ?: d
        }
        set(value) = prefs.edit()
            .putString("host", value.host)
            .putInt("ftp_port", value.ftpPort)
            .putInt("rtsp_port", value.rtspPort)
            .putInt("ptp_port", value.ptpPort)
            .putString("rtsp_path", value.rtspPath)
            .putInt("ftp_timeout", value.ftpTimeoutMs)
            .putInt("caching", value.networkCachingMs)
            .putBoolean("rtsp_tcp", value.rtspOverTcp)
            .putBoolean("hw_decode", value.hardwareDecoding)
            .putBoolean("verify_network", value.verifyCameraNetwork)
            .putBoolean("verbose_vlc", value.verboseVlc)
            .apply()

    private companion object {
        const val KEY_USER = "ftp_user"
        const val KEY_PASSWORD = "ftp_password"
    }
}
