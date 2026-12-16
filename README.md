# Freeken

A free and open source companion app for Eken action cameras (H8R and friends), built because the
official "Ez iCam" app is often marked incompatible with modern phones.

> **Status:** early scaffold. Protocol constants and PTP/IP framing exist; connecting, live view
> and media browsing are not implemented yet.

## Planned features
- Live view over RTSP
- Camera control and settings over PTP/IP
- Browse, download and delete media over FTP

How the camera talks is documented in [docs/PROTOCOL.md](docs/PROTOCOL.md), based on the
[Hacken](https://hackeken.blogspot.com/2017/01/reverse-engineering-eken-android-app.html) writeup.

## Project layout
| Module | Purpose |
|---|---|
| `:camera` | Pure Kotlin/JVM protocol code (PTP/IP, endpoints). Unit-testable without Android |
| `:app` | Jetpack Compose UI, Material 3 Expressive, minSdk 26 |

## Build
Requires JDK 17 and the Android SDK (API 36).

```sh
./gradlew :camera:test :app:lintDebug :app:assembleDebug
```

CI (`.github/workflows/ci.yml`) runs the same on every push and PR and uploads the debug APK.

## License
GPL-3.0-or-later. See [LICENSE](LICENSE).
