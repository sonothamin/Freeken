package io.github.sonothamin.freeken.data

import android.content.Context
import io.github.sonothamin.freeken.camera.CameraConfig

/** Developer overrides. A new file name, so values saved for the old protocol are not reused. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("camera_v2", Context.MODE_PRIVATE)

    /** Unlocks diagnostics; off for ordinary users. */
    var developerMode: Boolean
        get() = prefs.getBoolean("developer", false)
        set(v) = prefs.edit().putBoolean("developer", v).apply()

    var config: CameraConfig
        get() {
            val d = CameraConfig()
            return CameraConfig(
                host = prefs.getString("host", d.host) ?: d.host,
                controlPort = prefs.getInt("control", d.controlPort),
                dataPort = prefs.getInt("data", d.dataPort),
                rtspPort = prefs.getInt("rtsp", d.rtspPort),
                rtspPath = prefs.getString("path", d.rtspPath) ?: d.rtspPath,
                timeoutMs = prefs.getInt("timeout", d.timeoutMs),
                networkCachingMs = prefs.getInt("caching", d.networkCachingMs),
                rtspOverTcp = prefs.getBoolean("tcp", d.rtspOverTcp),
                hardwareDecoding = prefs.getBoolean("hw", d.hardwareDecoding),
                verifyCameraNetwork = prefs.getBoolean("verify", d.verifyCameraNetwork),
                verboseVlc = prefs.getBoolean("verbose", d.verboseVlc),
            ).takeIf { it.isValid } ?: d
        }
        set(v) = prefs.edit()
            .putString("host", v.host).putInt("control", v.controlPort).putInt("data", v.dataPort)
            .putInt("rtsp", v.rtspPort).putString("path", v.rtspPath).putInt("timeout", v.timeoutMs)
            .putInt("caching", v.networkCachingMs).putBoolean("tcp", v.rtspOverTcp)
            .putBoolean("hw", v.hardwareDecoding).putBoolean("verify", v.verifyCameraNetwork)
            .putBoolean("verbose", v.verboseVlc)
            .apply()
}
