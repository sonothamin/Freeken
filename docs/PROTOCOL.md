# Eken camera protocol notes

Everything here comes from **Hacken**, ["Reverse engineering the Eken Android App: Part 1: the
overview"](https://hackeken.blogspot.com/2017/01/reverse-engineering-eken-android-app.html)
(27 Jan 2017), plus its comments. Observed on an H8R; other models differ. Freeken is an
independent project and is not affiliated with Eken or Hacken.

## Network
| Fact | Value |
|---|---|
| Camera mode | Wi-Fi access point, **no encryption, no pairing** |
| Camera IP / DHCP server | `192.168.1.1` |
| Client lease seen | `192.168.1.10` |

## Joining
Some cameras hide their SSID, so the system Wi-Fi picker may not offer them (user-reported; not in the Hacken post).
Freeken lists scan results itself and joins with the hidden-SSID flag.

## Overrides
Address, ports and stream path can be changed under Settings → Developer options.

## Services
| Purpose | Protocol | Port | Notes |
|---|---|---|---|
| Control, settings, notifications | PTP/IP (ISO 15740) | TCP 15740 | Vendor messages are undocumented; the official app exposes settings (e.g. auto white balance) that the camera menu lacks |
| Live view | RTSP (MJPEG) | TCP 554 | H8R: `rtsp://IP/MJPG?W=720&H=400&Q=50&BR=5000000/`. Reported to crash VLC / the cam on some models unless the official app was started and closed first |
| Media list/download/delete | FTP | TCP 21 | Static credentials hardcoded in the vendor app (not reproduced here) |

## What Freeken uses
- Live view: libVLC opens the RTSP URL above (TCP transport).
- Media: Apache Commons Net speaks FTP; Freeken only picks the credentials and filters photos/videos.
- PTP/IP: not used yet. No maintained JVM PTP/IP library exists, and the vendor opcodes are undocumented.

## Known gaps
- Exact PTP/IP session setup and vendor opcodes (Part 2 of the blog was never published).
- Other models: H8 Plus (Ambarella A12), H9R (app drives an internet tether for live streaming), V5 doorbell (reported UDP video, no RTSP).

## Security note
Anyone in Wi-Fi range can read and delete media while the camera's Wi-Fi is on. This is a camera
firmware limitation Freeken cannot fix; the app should say so to the user.
