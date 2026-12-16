# Freeken

A free and open source companion app for Eken action cameras (H8R and friends), built because the
official "Ez iCam" app is often marked incompatible with modern phones.

> **Status:** MVP. Connect to the camera's Wi-Fi, watch the live view, and browse, save and delete
> media. Camera settings and shutter control over PTP/IP are not implemented yet.

## Features
- In-app Wi-Fi list (needs precise location) that can join hidden camera networks
- One-tap connect that pins the app to the camera's Wi-Fi (other apps keep using mobile data)
- Live view over RTSP
- Media browser over FTP: list, save to the phone, delete

## Built on existing libraries
| Job | Library |
|---|---|
| RTSP / MJPEG playback | [libVLC for Android](https://code.videolan.org/videolan/vlc-android) (LGPL-2.1) |
| FTP | [Apache Commons Net](https://commons.apache.org/proper/commons-net/) |
| UI | Jetpack Compose, Material 3 Expressive |

How the camera talks is documented in [docs/PROTOCOL.md](docs/PROTOCOL.md), based on the
[Hacken](https://hackeken.blogspot.com/2017/01/reverse-engineering-eken-android-app.html) writeup.

## Project layout
| Module | Purpose |
|---|---|
| `:camera` | Pure Kotlin/JVM camera access (endpoints, FTP media client). Unit-tested against a fake FTP server |
| `:app` | Jetpack Compose UI, Material 3 Expressive, minSdk 29 |

## Build
Requires JDK 17 and the Android SDK (API 36).

```sh
./gradlew :camera:test :app:lintDebug :app:assembleDebug
```

CI (`.github/workflows/ci.yml`) runs the same on every push and PR and uploads the debug APK.

## License
GPL-3.0-or-later. See [LICENSE](LICENSE).
