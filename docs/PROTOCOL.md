# Ez iCam 5.7.0 protocol reference (H6s)

Dec 16, 2026 · @Sonoth

## Summary

This app treats the H6s as an Ambarella camera: it is controlled by JSON messages over TCP at `192.168.42.1:7878`, not by PTP/IP. PTP/IP serves the app's iCatch/Sunplus cameras.

|  | Ambarella (H6s) | iCatch / Sunplus |
| --- | --- | --- |
| Camera IP | 192.168.42.1 | 192.168.1.1 |
| Control | JSON, TCP 7878 | PTP/IP (TCP 15740) |
| File transfer | TCP 8787, or HTTP `/DCIM` | FTP, inside the native SDK |
| Live view | `rtsp://192.168.42.1/live` | RTSP (H.264 or MJPG) |
| Protocol code in this APK | Complete (Java) | Java wrapper only |

**Basis.** Static analysis of `Ez_iCam_V5.7.0.apk` (DEX bytecode). Nothing here has been run against a real camera. Class names such as `b2.a` are the app's obfuscated names.

**Gap.** The APK has no `.so` libraries, so the iCatch PTP/IP and FTP code is not in it. It is probably in a split APK such as `split_config.arm64_v8a.apk`.

**Key classes**

- `h2.g`: detects the camera type and picks the screen
- `b2.a`: Ambarella client (sockets, request queue)
- `AmbaMainV8SActivity`: screen for model `h6s`
- `AmbaMainWeiShiActivity`: screen for model `h6s_new`
- `j2.*`, `com.icatch.wificam.*`: iCatch side

## Device discovery and connection

The phone joins the camera's own access point, and the app then tries each protocol until one answers. There is no discovery broadcast in this mode.

*Diagram: The model string from the camera selects the H6s screen (device detection · from h2.g)*

**Ambarella session**

1. Open TCP `192.168.42.1:7878` (up to 10 tries, 500 ms apart).
2. The detection probe sends `{"token":-3,"msg_id":257}`.
3. A reply with `rval: 0` marks an Ambarella camera. The app reads `model` and `fw_ver` from it.
4. The control client then opens 7878 for commands and 8787 for data.
5. `param` in the 257 reply is the session token. Every later request carries it.

**Keep-alive and timeouts.** The socket read timeout is 12 s (3 s for the probe). The app tests the link every 3 s with a TCP urgent byte. A request with no reply after 3 reads becomes `{"rval":-1,"param":"timeout"}` and disconnects.

**iCatch session.** `prepareSession("192.168.1.1", "anonymous", "anonymous@icatchtek.com")`.

**Phone-hotspot mode (H9s screen).** The app broadcasts UDP `{"msg":"Ez iCam friends","code":1234}` to `192.168.43.255:4960`. Replies carry `secret`, `modelName` and `udid`. This screen is not part of the H6s path.

## PTP/IP protocol (iCatch cameras only)

The APK exposes PTP property codes, but the packets are built in native code that it does not include. [Pen Test Partners](https://www.pentestpartners.com/security-blog/ghost-hardware-device-no-1-the-ghost-pro/) and a [hackeken write-up](https://hackeken.blogspot.com/2017/01/reverse-engineering-eken-android-app.html) saw PTP/IP on port 15740 on other Eken models.

**Framing (from the PTP/IP standard, not from this APK).** Each packet is a 4-byte length, a 4-byte type, then the payload, all little-endian. A client opens a command connection and an event connection.

| Type | Packet | Type | Packet |
| --- | --- | --- | --- |
| 1 | Init command request | 7 | Operation response |
| 2 | Init command ack | 8 | Event |
| 3 | Init event request | 9 | Start data |
| 4 | Init event ack | 10 | Data |
| 5 | Init fail | 12 | End data |
| 6 | Operation request | 13 / 14 | Probe request / response |

**Property codes the app uses (from the APK)**

| Code | Meaning |
| --- | --- |
| 0x5001 | Battery level |
| 0x5003 | Image size |
| 0x5005 | White balance |
| 0x5011 | Date and time, `yyyyMMddTHHmmss.0` |
| 0x5012 | Capture delay: 0, 2000, 10000 ms |
| 0x5016 | Digital zoom |
| 0x5018 | Burst number |
| 0x501B | Still timelapse |
| 0x501E / 0x501F | Product name / firmware version |
| 0xD605 | Video size |
| 0xD606 / 0xD607 | Light frequency / date stamp |
| 0xD611 | Timelapse video |
| 0xD614 / 0xD615 | Upside down / slow motion |
| 0xD7F0 | Recording time and delay (custom) |
| 0xD82C | JSON string; `"live":"on"` enables live streaming |
| 0xD82D | Set string used in hotspot setup |
| 0xD82E | Camera ID string |
| 0xD83C / 0xD83D | Wi-Fi SSID / password |
| 0xE204 | Movie record |

**SDK events (IDs are SDK values, not PTP codes):** file added 1, removed 2; SD full 17, error 18, removed 19; video on 33, off 34; capture complete 35; battery 36; disconnected 74; firmware update 96–100.

## Camera control (H6s)

Each request is one bare JSON object on port 7878, such as `{"msg_id":769,"token":3}`. Replies echo `msg_id` with `rval` (0 = success). There is no length prefix or newline, so parse JSON objects from the stream. The app sends one request at a time.

**Session and information**

| msg\_id | Action | Extra fields |
| --- | --- | --- |
| 257 | Start session | returns token in `param` |
| 258 | Stop session |  |
| 1 | Get one setting | `type`: `app_status` |
| 2 | Set setting | `type`: name, `param`: value |
| 3 | Get all settings | reply `param` is an array of one-key objects |
| 4 | **Format SD card (erases it)** | `param`: `D:` |
| 5 | Card space | `type`: `free`; app treats under 409600 as full |
| 9 | List allowed values | `param`: setting name; reply has `options` |
| 11 | Device info | reply: `brand`, `model`, `fw_ver`, `chip`, `api_ver`, `media_folder` |
| 13 | Battery | `param` in reply |

**Capture and preview**

| msg\_id | Action | Extra fields |
| --- | --- | --- |
| 259 | Start preview stream | `param`: `none_force` |
| 260 | Stop preview |  |
| 261 | Register client | `type`: `TCP`, `param`: phone IP |
| 513 / 514 | Start / stop recording |  |
| 769 | Take photo |  |
| 7 | Notification from camera | the client ignores it |

**Vendor extensions (decimal on the wire)**

| msg\_id | Hex | Action | Extra fields |
| --- | --- | --- | --- |
| 268435969 | 0x10000201 | Photo mode |  |
| 268435970 | 0x10000202 | Video mode |  |
| 268435977 | 0x10000209 | Start timelapse photo | `resolution`, `time` |
| 268435978 | 0x1000020A | Stop timelapse photo |  |
| 268435979 | 0x1000020B | Video resolution with EIS | `resolution`, `eis_mode` |
| 268435981 | 0x1000020D | Timelapse video (`h6s_new` screen) | `resolution`, `param`, `type` |
| 268436248 | 0x10000318 | Purpose not determined (`h6s_new` screen) | `param` |

0x10000203 to 0x10000206 appear only on screens for other models.

**Setting names:** `video_resolution`, `video_quality`, `photo_size`, `photo_resolution`, `timelapse_video_resolution`, `timelapse_video_times`, `camera_clock`, `default_setting`. Ask the camera for allowed values with msg\_id 9 before setting one.

**Cross-check.** A [community write-up on the SJCAM SJ8 Pro](https://www2.rigacci.org/wiki/doku.php/doc/appunti/hardware/sjcam-8pro-ambarella-wifi-api), another Ambarella camera, lists the same base IDs.

## File transfer, FTP and live view

The H6s path uses no FTP: files move over TCP 8787 or HTTP.

**File commands (port 7878)**

| msg\_id | Action | Extra fields |
| --- | --- | --- |
| 1282 | List files | `param`: `photo`, `video` or a folder; reply `listing` |
| 1025 | Thumbnail | `param`: file, `type`: `thumb` or `idr` |
| 1285 | Download | `param`: file, `offset`: 0, `fetch_size`: 0 |
| 1287 | Cancel download | `param`: file |
| 1281 | **Delete file** | `param`: file |

**Download sequence**

1. Connect to 8787 before asking.
2. Send 1285 (or 1025) on 7878.
3. The reply has `rval: 0` and `size`.
4. Read exactly `size` raw bytes from 8787.

The app removes backslashes from these file requests, so send `/`, not `\/`. It also converts paths between `C:` and `/tmp/SD0`.

**HTTP.** The `h6s_new` history screen fetches files from `http://192.168.42.1/DCIM/...`.

**Live view.** Send 259 with `none_force`, then open `rtsp://192.168.42.1/live`. Send 260 to stop. The app stops the preview around captures and mode changes.

**FTP (iCatch cameras).** The APK has no FTP client in Java; transfers go through the native SDK (`downloadFile`, `uploadFile`, `deleteFile`). On the Eken-built camera it tested, [Pen Test Partners](https://www.pentestpartners.com/security-blog/ghost-hardware-device-no-1-the-ghost-pro/) saw all file transfer over FTP, with `wificam` / `wificam` and any login accepted.

## Firmware

**Do not flash the bundled firmware on an H6s.** It is built for an iCatch chip, a different platform, and could brick the camera.

| Property | Value |
| --- | --- |
| Path in APK | `res/raw/sphost.BRN` |
| Size | 9,772,244 bytes |
| Header | `SUNP BURN FILE` |
| Chip string | `iCatch CA6350A` |
| RTOS string | ThreadX, MIPS32 4Kx |
| SHA-256 | `22f3681fe1b36f99ed2aece43629107c34c12f13fe5e480763aba6f61dffbd93` |

- `FileTools.copyFile` can copy it to `/sdcard/SportCamResoure/sphost.BRN`. No caller of that function was found.
- The iCatch SDK has `updateFw(session, path)` and update events 96–100. The app's own code does not appear to call it.
- No Ambarella firmware update command was found. This app cannot update an H6s as far as the code shows.
- For H6s firmware, ask Eken for the file matching the `model` and `fw_ver` your camera reports.

## Testing on your H6s

The companion script `h6s_probe.py` is read-only by default. It was tested against a simulated camera, not a real one.

1. Turn on the camera's Wi-Fi and join it from a laptop (or Termux on the phone).
2. Close Ez iCam. Cameras of this kind usually accept one controller at a time.
3. Run `python3 h6s_probe.py`.
4. Then try `--options video_resolution`, and `--photo` to take one picture.

**Minimal exchange** (values illustrative)

```
> {"msg_id":257,"token":0}
< {"rval":0,"msg_id":257,"param":1,"model":"...","fw_ver":"..."}
> {"msg_id":769,"token":1}
< {"rval":0,"msg_id":769}
> {"msg_id":258,"token":1}
```

**To confirm on the camera**

- [ ] It answers on 192.168.42.1:7878
- [ ] The `model` it reports: `h6s` or `h6s_new`
- [ ] Whether files are served over HTTP, port 8787 or both
- [ ] The allowed values for each setting
- [ ] The meaning of msg\_id 268436248
