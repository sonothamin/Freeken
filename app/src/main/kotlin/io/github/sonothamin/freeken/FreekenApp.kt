package io.github.sonothamin.freeken

import android.app.Application
import android.os.Build
import android.util.Log
import io.github.sonothamin.freeken.camera.LogLevel
import io.github.sonothamin.freeken.camera.ProtocolLog

class FreekenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Camera traffic reaches logcat in debug builds only.
        if (BuildConfig.DEBUG) ProtocolLog.sink = { entry ->
            val priority = when (entry.level) {
                LogLevel.ERROR -> Log.ERROR
                LogLevel.WARN -> Log.WARN
                else -> Log.DEBUG
            }
            Log.println(priority, "Freeken", "${entry.level.symbol} ${entry.message}")
        }
        ProtocolLog.add(
            LogLevel.INFO,
            "Freeken ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA}), Android ${Build.VERSION.RELEASE}, " +
                "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }
}
