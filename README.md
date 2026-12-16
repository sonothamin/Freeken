# Freeken

A free and open source companion app for Eken action cameras (H8R and friends), built because the
official "Ez iCam" app is often marked incompatible with modern phones.

> **Status:** early. Built for Ambarella cameras (H6s) from docs/PROTOCOL.md; not yet verified on hardware. Join the camera, preview, shoot, change settings, and save or delete media.

## Features
- In-app Wi-Fi list (needs precise location) that can join hidden camera networks
- One-tap connect that pins the app to the camera's Wi-Fi (other apps keep using mobile data)
- Live view over RTSP, photo and video capture, camera settings
- Media list: save to the gallery, delete

Only Ambarella cameras are supported. The earlier FTP browser for other models was removed.

## Built on existing libraries
| Job | Library |
|---|---|
| RTSP / MJPEG playback | [libVLC for Android](https://code.videolan.org/videolan/vlc-android) (LGPL-2.1) |
| JSON | kotlinx.serialization |
| UI | Jetpack Compose, Material 3 Expressive |

How the camera talks is documented in [docs/PROTOCOL.md](docs/PROTOCOL.md), from static analysis of the Ez iCam app.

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
