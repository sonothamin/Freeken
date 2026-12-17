# Freeken

A free and open source companion app for Eken action cameras (H8R and friends), built because the
official "Ez iCam" app is often marked incompatible with modern phones.

> **Status:** early. Built for Ambarella cameras (H6s) from docs/PROTOCOL.md; not yet verified on hardware. Capture, timelapse, settings, media with thumbnails, and card tools.

## Features
- Guided connection: press the camera's Wi-Fi button, join it in system settings, and Freeken connects on return
- Live view, photo, video and timelapse capture
- Library of files on the camera: save to the gallery, delete
- Shooting settings, SD card tools, clock sync, power off

## Connecting
1. Turn the camera on and press its Wi-Fi button.
2. In Freeken, tap **Open Wi-Fi settings** and join the camera's network.
3. Return to Freeken. Stay connected if Android warns that the network has no internet.

Diagnostics (connection overrides, protocol log) are hidden. Tap **Settings → Version** seven times to enable them.

Only Ambarella cameras are supported. The earlier FTP browser for other models was removed.

## Built on existing libraries
| Job | Library |
|---|---|
| RTSP / MJPEG playback | [libVLC for Android](https://code.videolan.org/videolan/vlc-android) (LGPL-2.1) |
| JSON | kotlinx.serialization |
| UI | Jetpack Compose, Material 3 Expressive |

How the camera talks is documented in [docs/PROTOCOL.md](docs/PROTOCOL.md), from static analysis of the Ez iCam app. Background: the [Hacken](http://hackeken.blogspot.com/) blog.

## Project layout
| Module | Purpose |
|---|---|
| `:camera` | Pure Kotlin/JVM camera access (Ambarella JSON client). Unit-tested against a fake camera |
| `:app` | Jetpack Compose UI, Material 3 Expressive, minSdk 29 |

## Build
Requires JDK 17 and the Android SDK (API 36).

```sh
./gradlew :camera:test :app:lintDebug :app:assembleDebug
```

CI (`.github/workflows/ci.yml`) runs the same on every push and PR and uploads the debug APK.

## License
GPL-3.0-or-later. See [LICENSE](LICENSE).
