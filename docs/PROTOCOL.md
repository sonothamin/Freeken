# Ez iCam 5.7.0 protocol reference (H6s)

## Summary

The app treats the H6s as an **Ambarella** camera: JSON over TCP at `192.168.42.1:7878`, not PTP/IP. PTP/IP serves the app's iCatch/Sunplus cameras.

| | Ambarella (H6s) | iCatch / Sunplus |
| --- | --- | --- |
| Camera IP | 192.168.42.1 | 192.168.1.1 |
| Control | JSON, TCP 7878 | PTP/IP (TCP 15740) |
| File transfer | TCP 8787, or HTTP `/DCIM` | Native SDK (FTP on other Eken models) |
| Live view | `rtsp://192.168.42.1/live` | RTSP (H.264 or MJPG) |
| Protocol code in APK | Complete (Java) | Java wrapper only |

Basis: static analysis of the APK's DEX bytecode. The APK has no `.so` libraries, so the iCatch wire code is missing; it is probably in `split_config.arm64_v8a.apk`.

Key classes: `h2.g` (detection), `b2.a` (Ambarella client), `AmbaMainV8SActivity` (model `h6s`), `AmbaMainWeiShiActivity` (model `h6s_new`), `j2.*` and `com.icatch.wificam.*` (iCatch).

## Scan of the user's camera (16 Dec 2026)

`nmap 192.168.42.1` (default 1000 ports) from Termux:

| Port | Service (nmap's guess from the number) |
| --- | --- |
| 23/tcp | telnet |
| 53/tcp | domain |
| 111/tcp | rpcbind |
| 554/tcp | rtsp |

The other 996 scanned ports were closed. Ports 7878 and 8787 are still to be checked explicitly: `nmap -p 80,7878,8787 192.168.42.1`.

## Device discovery and connection

The phone joins the camera's Wi-Fi. For an SSID without `h8pro`, `h360` or `r360`, the app tries an iCatch session, then Ambarella.

1. Open TCP `192.168.42.1:7878` (up to 10 tries, 500 ms apart).
2. The detection probe sends `{"token":-3,"msg_id":257}`.
3. `rval: 0` marks an Ambarella camera; the app reads `model` and `fw_ver`.
4. The control client opens 7878 for commands and 8787 for data.
5. `param` in the 257 reply is the session token, sent with every later request.

Read timeout is 12 s (3 s for the probe). The link is tested every 3 s with a TCP urgent byte. No reply after 3 reads disconnects.

iCatch session: `prepareSession("192.168.1.1", "anonymous", "anonymous@icatchtek.com")`.

Hotspot mode (H9s screen, not H6s): UDP `{"msg":"Ez iCam friends","code":1234}` to `192.168.43.255:4960`; replies carry `secret`, `modelName`, `udid`.

## PTP/IP (iCatch cameras only)

Port 15740 comes from external write-ups of other Eken models: [Pen Test Partners](https://www.pentestpartners.com/security-blog/ghost-hardware-device-no-1-the-ghost-pro/), [hackeken](https://hackeken.blogspot.com/2017/01/reverse-engineering-eken-android-app.html).

Framing (PTP/IP standard, not from this APK): 4-byte length, 4-byte type, payload, little-endian; one command and one event connection. Types: 1 init command request, 2 ack, 3 init event request, 4 ack, 5 init fail, 6 operation request, 7 response, 8 event, 9 start data, 10 data, 12 end data, 13/14 probe.

| Property | Meaning |
| --- | --- |
| 0x5001 | Battery |
| 0x5003 | Image size |
| 0x5005 | White balance |
| 0x5011 | Date and time, `yyyyMMddTHHmmss.0` |
| 0x5012 | Capture delay: 0, 2000, 10000 ms |
| 0x5016 | Digital zoom |
| 0x5018 | Burst |
| 0x501B | Still timelapse |
| 0x501E / 0x501F | Product name / firmware version |
| 0xD605 | Video size |
| 0xD606 / 0xD607 | Light frequency / date stamp |
| 0xD611 | Timelapse video |
| 0xD614 / 0xD615 | Upside down / slow motion |
| 0xD7F0 | Recording time and delay |
| 0xD82C | JSON; `"live":"on"` enables live streaming |
| 0xD82D | String used in hotspot setup |
| 0xD82E | Camera ID |
| 0xD83C / 0xD83D | Wi-Fi SSID / password |
| 0xE604 | Movie record |

SDK event IDs: file added 1, removed 2; SD full 17, error 18, removed 19; video on 33, off 34; capture complete 35; battery 36; disconnected 74; firmware update 96-100.

## Camera control (H6s)

Each request is one bare JSON object, e.g. `{"msg_id":769,"token":3}`. Replies echo `msg_id` with `rval` (0 = success). No length prefix or newline; one request at a time.

| msg_id | Action | Extra fields |
| --- | --- | --- |
| 257 / 258 | Start / stop session | |
| 1 | Get setting | `type`: `app_status` |
| 2 | Set setting | `type`: name, `param`: value |
| 3 | Get all settings | |
| 4 | **Format SD card (erases it)** | `param`: `D:` |
| 5 | Card space | `type`: `free` |
| 9 | List allowed values | `param`: setting name |
| 11 | Device info | |
| 13 | Battery | |
| 259 / 260 | Start / stop preview | 259: `param`: `none_force` |
| 261 | Register client | `type`: `TCP`, `param`: phone IP |
| 513 / 514 | Start / stop recording | |
| 769 | Take photo | |
| 7 | Camera notification | ignored by client |
| 268435969 (0x10000201) | Photo mode | |
| 268435970 (0x10000202) | Video mode | |
| 268435977 (0x10000209) | Start timelapse photo | `resolution`, `time` |
| 268435978 (0x1000020A) | Stop timelapse photo | |
| 268435979 (0x1000020B) | Video resolution with EIS | `resolution`, `eis_mode` |
| 268435981 (0x1000020D) | Timelapse video (`h6s_new`) | `resolution`, `param`, `type` |
| 268436248 (0x10000318) | Unknown (`h6s_new`) | `param` |

Settings: `video_resolution`, `video_quality`, `photo_size`, `photo_resolution`, `timelapse_video_resolution`, `timelapse_video_times`, `camera_clock`, `default_setting`.

Also used, from the SJ8 Pro write-up below and **not verified on the H6s**:

| msg_id | Action | Extra fields |
| --- | --- | --- |
| 12 | Power off | `param`: `cam_off` |
| 515 | Recorded seconds | |
| 2053 | Settings of the current mode | |
| 2055 | Set Wi-Fi (after reboot) | `type`: name, `param`: 8-character password |

Base IDs match a [write-up on the SJCAM SJ8 Pro](https://www2.rigacci.org/wiki/doku.php/doc/appunti/hardware/sjcam-8pro-ambarella-wifi-api).

## File transfer, FTP and live view

| msg_id | Action | Extra fields |
| --- | --- | --- |
| 1282 | List files | `param`: `photo`, `video` or folder; reply `listing` |
| 1025 | Thumbnail | `param`: file, `type`: `thumb` or `idr` |
| 1285 | Download | `param`: file, `offset`: 0, `fetch_size`: 0 |
| 1287 | Cancel download | `param`: file |
| 1281 | **Delete file** | `param`: file |

Download: connect to 8787, send 1285 on 7878, read `size` from the reply, then read that many raw bytes from 8787. Send `/`, not `\/`. The app converts paths between `C:` and `/tmp/SD0`.

The `h6s_new` history screen also uses `http://192.168.42.1/DCIM/...`.

Live view: send 259, open `rtsp://192.168.42.1/live`, send 260 to stop.

FTP: not used on the H6s path. iCatch transfers go through the native SDK; [Pen Test Partners](https://www.pentestpartners.com/security-blog/ghost-hardware-device-no-1-the-ghost-pro/) saw FTP on another model.

## Firmware

**Do not flash the bundled firmware on an H6s.** It targets an iCatch chip and could brick the camera.

- Path: `res/raw/sphost.BRN`, 9,772,244 bytes
- Header `SUNP BURN FILE`, chip `iCatch CA6350A`, ThreadX on MIPS
- SHA-256: `22f3681fe1b36f99ed2aece43629107c34c12f13fe5e480763aba6f61dffbd93`
- No caller of the app's copy or update functions was found
- No Ambarella firmware update command was found

## Testing

`h6s_probe.py` is read-only by default and was tested only against a simulated camera.

1. Join the camera's Wi-Fi and close Ez iCam.
2. Run `python3 h6s_probe.py`.
3. Then `--options video_resolution`, and `--photo` to take one picture.

To confirm: port 7878, the `model` string (`h6s` or `h6s_new`), how files are served, allowed setting values, and msg_id 268436248.
