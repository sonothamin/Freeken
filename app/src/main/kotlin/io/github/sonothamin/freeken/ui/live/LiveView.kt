package io.github.sonothamin.freeken.ui.live

import io.github.sonothamin.freeken.camera.CameraConfig
import io.github.sonothamin.freeken.camera.LogLevel
import io.github.sonothamin.freeken.camera.ProtocolLog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import io.github.sonothamin.freeken.R
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

private enum class PlayerStatus { Starting, Playing, Error }

/**
 * Plays the RTSP stream with libVLC. The camera allows one stream at a time, so the player is created
 * when this composable enters the composition and fully released when it leaves. [config] is read once.
 */
@Composable
fun LiveView(config: CameraConfig, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PlayerStatus.Starting) }
    val libVlc = remember { LibVLC(
            context.applicationContext,
            ArrayList(listOfNotNull("--no-audio", "-vvv".takeIf { config.verboseVlc })),
        )
     }
    val player = remember { MediaPlayer(libVlc) }

    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx -> VLCVideoLayout(ctx).also { player.attachViews(it, null, false, false) } },
        )
        when (status) {
            PlayerStatus.Starting -> {
                CircularProgressIndicator()
            }
            PlayerStatus.Error -> {
                Text(
                    text = stringResource(R.string.live_error),
                    color = Color.White,
                    modifier = Modifier.padding(16.dp),
                )
            }
            PlayerStatus.Playing -> Unit
        }
    }

    DisposableEffect(Unit) {
        player.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> {
                    ProtocolLog.add(LogLevel.INFO, "Stream: playing")
                    status = PlayerStatus.Playing
                }
                MediaPlayer.Event.EncounteredError, MediaPlayer.Event.EndReached -> {
                    val reason = if (event.type == MediaPlayer.Event.EndReached) "ended" else "error"
                    ProtocolLog.add(LogLevel.ERROR, "Stream: $reason")
                    status = PlayerStatus.Error
                }
            }
        }
        val media = Media(libVlc, config.streamUrl.toUri()).apply {
            setHWDecoderEnabled(config.hardwareDecoding, false)
            addOption(":network-caching=${config.networkCachingMs}")
            if (config.rtspOverTcp) addOption(":rtsp-tcp")
        }
        ProtocolLog.add(LogLevel.SENT, "Stream: opening ${config.streamUrl} (tcp=${config.rtspOverTcp})")
        player.media = media
        media.release()
        player.play()

        onDispose {
            player.setEventListener(null)
            player.stop()
            player.detachViews()
            player.release()
            libVlc.release()
        }
    }
}
