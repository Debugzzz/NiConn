<p align="center">
  <img src="assets/icon.png" width="128" alt="NiConn" />
</p>

<h1 align="center">NiConn</h1>

<p align="center"><strong>Wireless control for Nikon Z50II · Connect / Live View / Interval Shooting / Gallery / Watermark</strong></p>

<p align="center">
  <a href="https://github.com/Debugzzz/NiConn/releases"><img src="https://img.shields.io/github/v/release/Debugzzz/NiConn?display_name=tag&sort=semver" alt="Release" /></a>
  <a href="https://github.com/Debugzzz/NiConn/actions/workflows/ci.yml"><img src="https://github.com/Debugzzz/NiConn/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20NC%201.0.0%20%2B%20Anthropic%20Exclusion-blue" alt="License" /></a>
</p>

<p align="center"><a href="README.md">中文</a> | <strong>English</strong></p>

<p align="center">
  📖 <strong><a href="docs/USER_MANUAL.md">NiConn User Manual (Chinese, illustrated)</a></strong> · <a href="docs/NiConn_User_Manual_v2.0.1.pdf">Download PDF</a> · light-theme mockups / gestures / troubleshooting
</p>

---

**NiConn** is an Android wireless control app for Nikon cameras, built on the Z50II PTP/IP and MTP protocol implementation.

With the phone running a hotspot and the camera joined to it via "Connect to smart device" (STA mode), NiConn handles discovery, pairing, live view, parameter adjustments, interval shooting, gallery management and photo watermarks in one workflow.

> Current release: **v2.2.2**. This is an independent third-party compatibility tool and is not affiliated with or endorsed by Nikon Corporation.

## 🎬 Intro Video

https://github.com/user-attachments/assets/8110dad5-f92c-421a-b0f5-d8227ceef2a6

<p align="center">
  <a href="https://github.com/Debugzzz/NiConn/releases/download/v2.0.1/NiConn_intro_v2_16x9_1080p.mp4"><strong>▶ Download full 1080p on Releases (MP4 · 110 MB)</strong></a>
</p>

## Features

### Connection & Camera Info

- Three-step connection guide: phone hotspot → camera STA pairing → discover & connect, with automatic pairing-code confirmation
- Remembers the last camera for quick reconnect without discovery
- Reads the real camera model, firmware, lens, shutter count, battery, SD photo count and used / total capacity after connecting
- Bundles official front images for nine EXPEED 7 cameras; other models use a generic placeholder
- Individual fields degrade gracefully when no card is inserted or a query fails

### Live View

- Wireless live view with portrait / landscape switch; three frame-rate modes (Power saver ~5 fps / Balanced ~12 fps / Smooth up to ~60 fps, limited by camera response and Wi-Fi link)
- Rule-of-thirds grid lines are calculated from the actual displayed frame (aligned in both portrait Fit and landscape rotated / cropped views) and drawn as white translucent dividers clipped to the visible picture
- Tap-to-focus: single-point AF area mode plus camera-reported AF box, mapped precisely from the LiveView header whole / image sizes
- Exposure compensation / white balance / ISO / shutter speed / aperture tiles expand an inline wheel picker above them (no overlay, usable in landscape)
- Values, supported enums and writability stay in sync with the camera (~0.8 s polling); tiles turn gray when the shooting mode makes a parameter AUTO / read-only
- Shutter speeds are snapped to standard camera stops
- **Use Electronic Shutter** toggle next to the shutter button:
  - Each capture reads the camera's `SilentMode (0x0001D011)` value, temporarily sets it to `1` (silent mode / electronic shutter), then restores the original value after capture, failure or cancellation
  - No redundant write when silent mode is already on; camera rejection or communication failure is logged and never blocks the capture
- **Focus mode** button to the left of the shutter: reads/writes camera `StillFocusMode (0xD061)` and cycles `AF-S / AF-C / AF-A / MF`
- Transient hints such as out-of-focus or camera-not-connected disappear automatically after about 3 seconds

### Interval Shooting (Tools → 间隔拍摄)

Two modes are available:

#### 1. App-controlled (default)

Plan the shoot in the app and trigger still captures one by one:

- **Plan**: intervals of 1s / 2s / 3s / 5s / 10s / 15s / 30s / 1m / 2m / 5m / 10m
- **Shots / duration linkage**: tap either half to open a snapping horizontal wheel; changing the duration derives the shot count from the current interval
- **Clip duration & frame rate**: 24 / 30 / 60 fps, clip length = `shots ÷ fps`, updated live (planning estimate only; the app captures stills and does not encode video)
- **Three-column summary**: shots / shooting duration / estimated end time
- **Options**:
  - Autofocus first shot: one AF pass before capture (failures are logged and non-fatal)
  - Screen-off guard: foreground service + ongoing notification + `PARTIAL_WAKE_LOCK` to keep shooting while locked
  - Shutter beep: soft beep after each captured frame
  - Use electronic shutter: enables camera silent mode (electronic shutter) before shooting and restores the original setting on completion, stop or error
- **Execution**: `InitiateCaptureRecInMedia (0x9207)` per shot, polling `DeviceReady (0x90C8)`, scheduled start-to-start
- **Controls**: live progress, countdown ring, elapsed / remaining time; pause / resume, retry current shot, end confirmation, shoot again / done
- On disconnect the app-controlled plan stops and returns to setup; photos remain on the camera card and are never downloaded automatically

#### 2. Camera built-in

Configure interval shooting in the camera menu, then let the app start and stop it directly:

- **Read current camera settings**: calls `GetOpenCaptureInfo (0x9447, [1])` to show configured shots, total duration and estimated interval (Z50II example: 300 shots / 04:59:03 / about 1 shot per minute); manual reload available
- **Start / stop**: `InitiateOpenCaptureV (0x9445, [1])` and `TerminateOpenCaptureV (0x9446)`, listening for `OpenCaptureComplete (0xC10F)`
- **Live progress**: remaining shots and seconds reported by the camera drive captured / total shots, percentage, elapsed / estimated remaining and estimated end time
- **Disconnect safety**: shooting continues independently inside the camera; if the phone disconnects, the app keeps a notice that the camera may still be shooting instead of falsely reporting it stopped
- **Shooting Options → Use Electronic Shutter** (off by default): before starting camera built-in interval shooting the app reads `SilentMode (0x0001D011)`, switches it to `1` (electronic shutter) if needed and keeps it for the whole sequence, then restores the original value after completion / stop / timeout / error; no redundant write when already `1`; read / write failures are only logged and never block starting; when the connection is lost no restore command is attempted (the connection is gone — check silent mode on the camera); camera menu interval parameters still cannot be modified by the app
- **Protocol limit**: the app cannot open or modify camera menu parameters (interval, shot count, exposure smoothing, time-lapse video, etc.). Configure them in the camera menu first; the menu may be unavailable while connected to the phone, so set it before connecting

### Parameter Settings (Tools → Parameter Settings)

- **Live summary card**: shows current mode, aperture, shutter, ISO, exposure compensation, white balance, focus and metering, refreshed about every 0.8 s; tap to open the full panel
- **Full parameter panel**:
  - Displays the current shooting mode read-only (P / A / S / M / AUTO / SCN; when the camera is in U1 / U2 / U3, `UserMode` resolves the actual mode); switching modes in the app is not supported, and the current mode determines parameter availability
  - Eight parameters in three groups synced about every 0.8 s: exposure (aperture / shutter / ISO / exposure compensation), colour & metering (white balance / metering), focus (focus mode / focus area)
  - Parameters locked by the current mode are greyed out with a reason: P locks aperture / shutter, A locks shutter, S locks aperture, AUTO / SCN lock aperture, shutter, ISO, white balance and metering; MF fixes focus area to single point; camera read-only (`GetSet=0`), disconnected, and Bulb / Time shutter in M / S are locked as well; locked tiles still show live camera readings
  - Focus-area options follow the focus mode (AF-S / AF-C / AF-A)
  - Tap an editable tile to open a bottom picker: swipe / flick horizontally or tap a value, then release to snap and commit; dragging previews only inside the picker, tap Done to close
  - Write failures show a brief notice (auto-dismiss after ~3 s) and re-read the real camera state; Chinese / English and light / dark themes supported
- **Picture Control** (grouped after Colour & Metering):
  - Full-width card showing the current Picture Control name (Standard / Neutral / Vivid / Auto / Monochrome / Portrait / Landscape / Flat / Flat Monochrome / Deep Tone Monochrome / Rich Tone Portrait, plus 20 Creative Picture Controls and Custom 1–9, etc.; names and fields follow the current App language) and "Effect level · tap to adjust"; shows "Reading…" while loading and is greyed out with a reason when disconnected, in Scene mode, camera read-only, unsupported by the camera, or HLG tone
  - Polls `ActivePicCtrlItem (0xD200)` and the active Picture Control dataset in the background; opening the Picture Control card / sheet immediately queries the camera in real time via the `ActivePicCtrlItem (0xD200)` property-description enum (actual supported items and order), `GetPicCtrlDataList (0x9443)` and `GetPicCtrlCapabilityList (0x9444)`, and fetches the current item's `GetPicCtrlData (0x90CC)` / `GetPicCtrlCapability (0x90CF)` as needed (falling back to list / previous data on failure). The style list prefers the description enum `values`, otherwise the `GetPicCtrlDataList` items, and falls back to only the current item when both fail / are empty; no static guessed Picture Controls are added and the current item is always included (built-in 1–11, Creative 101–120 such as Dream / Morning / Pop / Sunday / Somber / Drama / Silence / Bleach / Melancholic / Pure / Denim / Toy / Sepia / Blue / Red / Pink / Charcoal / Graphite / Binary / Carbon, and Custom 1–9 / 201–209 are shown only when returned by the camera)
  - **Names and fields follow the current App language (Chinese / English)**: built-in 1–11 and Creative 101–120 Picture Controls are always localized (Chinese mode shows 标准 / 自然 / 鲜艳 / 自动 / 单色 / 人像 / 风景 / 平面 / 平面单色 / 深色调单色 / 丰盈人像 and 梦幻 / 清晨 / 流行 / 星期日 / 忧郁 / 戏剧 / 寂静 / 漂白 / 怀旧 / 纯净 / 牛仔 / 玩具 / 棕褐 / 蓝调 / 红调 / 粉调 / 炭笔 / 石墨 / 黑白 / 碳素; English mode shows Standard / Neutral / Vivid / Auto / Monochrome / Portrait / Landscape / Flat / Flat Monochrome / Deep Tone Monochrome / Rich Tone Portrait and Dream / Morning / Pop / Sunday / Somber / Drama / Silence / Bleach / Melancholic / Pure / Denim / Toy / Sepia / Blue / Red / Pink / Charcoal / Graphite / Binary / Carbon) and are no longer overridden by an English `RegistrationName` returned by the camera; Custom 201–209 use the camera registration name (read from the dataset `RegistrationName`) only when it matches the current language (Chinese mode requires at least one Chinese character; English mode requires no Chinese characters, so mixed Chinese / English names show only in Chinese mode), otherwise they fall back to 自定义 N / Custom N. Field labels and values (Effect level, Quick sharpening, Sharpening, Mid-range sharpening, Clarity, Contrast, Brightness, Saturation, Hue, Filter effects, Toning, Toning density, Auto / On / Off / enum values, etc.) also follow the current App language
  - Selecting a style writes `ActivePicCtrlItem (0xD200)` and re-queries that style's current data, default data and capability in real time so fields, ranges and defaults match the new style immediately; query results update the Picture Control catalog / capability cache for subsequent polling
  - Queries use a separate `querying` state that does not occupy write `busy` or block regular parameter refresh; failures keep existing data and can be retried from the style area's "Re-query" action
  - Tapping the card opens a bottom Picture Control sheet (~92% screen height): horizontal style chips switch the active Picture Control by writing `ActivePicCtrlItem (0xD200)` (field edits and Reset write through `SetPicCtrlData (0x90CD)`); while opening / querying, the style area shows "Querying camera…" with style switching disabled, and a loading placeholder is shown when no data is available yet; adjusts Effect level (0–100, step 10), Quick sharp switch / level (-2..+2), Sharpening / Middle-range sharpening / Clarity / Contrast / Brightness / Saturation / Hue (quarter-stop display such as `+1.0` / `+0.25`; auto toggle `-128` where supported), Monochrome filter effects (Off / Yellow / Orange / Red / Green), Toning (B&W / Sepia / Cyanotype / Red / Yellow / Green / Blue-green / Blue / Blue-purple / Red-purple) and Toning density
  - Fields are filtered by the camera's `PictureControlCapability` selectable / auto bits (static fallback ranges when capability data is missing); Quick sharp on greys out Sharpening / Middle-range sharpening / Clarity; B&W toning greys out Toning density; sliders preview locally and write on release, auto chips / switches / enum chips write immediately, failed writes re-read camera values with a ~3 s toast, "Reset" writes the current Picture Control defaults back, and "Done" closes the sheet
  - Flexible Color / Cloud Creative custom Picture Controls (`base=0`) no longer show adjustment fields when the camera returns no capability / no capability bits: the sheet shows "This Picture Control was created via Flexible Color / Cloud Creative and can't be adjusted in the app" with "You can still switch styles above", and the card hint becomes "Tap to switch style"; other Picture Controls without adjustable fields show "This Picture Control can't be adjusted here" plus the style-switch hint; when `base=0` and the camera explicitly returns capability bits, available fields still follow those bits, and non-flexible Picture Controls keep their existing behaviour
  - When Z50II firmware does not expose Cloud Picture Control slots (301–309) over PTP, the sheet suggests saving them as Custom Picture Controls in the camera's Manage Picture Control → Save/edit menu (e.g. C4–C9), then tapping Re-query to select them in the app

### Auto Bracketing (Tools → Auto Bracketing)

- Native **Exposure (AE only) / White Balance / Active D-Lighting** bracketing; the Tools summary card shows camera mode, original bracketing state, HDR and exposure EV step
- **U1 / U2 / U3 user modes**: reads `ExposureProgramMode (0x500E)` and `UserMode (0xD0FC)` to resolve the actual shooting mode; P / A / S / M mappings allow bracketing while AUTO / SCN or an unreadable mode blocks it with a hint; the mode card shows actual mode names such as "User Mode U1 · Aperture Priority A"
- Adjust shots (3 / 5 / 7 / 9 for AE / WB; 2–5 for ADL), step, shooting order and M-mode change factor; incompatible choices (7 / 9 shots with ≥2.0 EV step, ADL strength beyond 2 shots, M-mode factor outside M including U modes mapped to M) are disabled in place
- Snapshots the original camera bracketing settings, writes the native bracketing properties and triggers frames one by one; the running page shows a progress ring, exposure-sequence filmstrip, restore snapshot and the actual camera model (`Z50II` fallback when unavailable); original settings are restored on completion, stop, cancellation or error
- The running page keeps the screen on and requires the app to stay in the foreground; white balance bracketing requires a non-RAW format and Active D-Lighting bracketing requires SDR tone
- Sync status is a single-line "Auto sync" capsule (previously "Live sync"; the "Just synced" second line is removed), matching Parameter Settings, and shows only "Offline" when disconnected; active green dots use the shared breathing-dot animation (Tools connection capsule, Parameter Settings sync capsule and footer dot, Auto Bracketing sync capsule and non-warning footer dot, and the two plan-card green dots on the interval shooting setup page), while gray / amber / inactive / warning states stay static
- **Shooting Options → Use Electronic Shutter** (off by default): when enabled, before bracketing the app reads `SilentMode (0x0001D011)`, temporarily switches it to `1` (electronic shutter) if the original value is not `1`, and restores it after completion / stop / cancellation / error; no redundant write when already `1`; read / write / restore failures are only logged and do not affect bracketing, original-setting restore or the final state; the switch is disabled while disconnected / loading or blocked by mode / HDR; the existing snapshot / write / capture / restore flow is unchanged
- Native bracketing properties follow the Z50II MTP spec; real-camera read/write, triggering and restore behaviour should still be verified on device

### Tools

| Tool | Description |
| --- | --- |
| ND Long Exposure | Shutter conversion for ND filter stops |
| Depth of Field / Hyperfocal | DOF range, hyperfocal distance, near / far limits |
| Equivalent Focal Length / FOV | DX ↔ FX equivalence and horizontal / vertical / diagonal angles of view |
| Storage & Battery Estimator | Shots, recordable duration and battery estimate by format and capacity |
| Parameter Settings | Live summary card + full panel: read-only mode display, eight parameters synced about every 0.8 s, and full Picture Control adjustment (real-time camera query of supported Picture Controls and camera registration names when opened, names and fields follow the current App language, style data / capability refresh on selection, effect level, quick sharp, sharpening, contrast, brightness, saturation, hue, monochrome filter / toning, reset to defaults); swipe / tap to edit, locked items greyed out with a reason |
| Auto Bracketing | Native camera bracketing (AE only / WB / ADL) with U1–U3 user-mode resolution: set shots, step and order, trigger a full sequence with live progress and restore original settings on completion / stop / error |
| Bulb / Long Exposure Timer | Reads camera mode, shutter and remaining exposure; preset / custom countdown, exposure history, optional remote Bulb control that restores camera settings |
| Level | Live roll, pitch and portrait yaw gauges from the camera's level-sensor properties |

### Gallery

- Thumbnail grid (JPEG / NEF badges, scroll-ahead prefetch) with **ALL / JPG / NEF** format filter
- Full-screen viewer: instant thumbnail / disk cache, `GetFhdPicture` 1080p quick preview, full-resolution NEF embedded preview loaded on demand when zooming
- EXIF auto-rotation, pinch zoom around fingers, pan clamped to image bounds, double-tap reset
- Photo info dialog: filename, format, size, full resolution, ISO, shutter, aperture, focal length, lens, camera, capture time
- **Multi-select gestures**:
  - Long-press a photo to enter selection mode with haptic feedback
  - In selection mode, **single-finger drag** brushes selection / erasure: starting on an unselected photo selects everything dragged over; starting on a selected photo deselects everything dragged over
  - **Two-finger drag** scrolls the gallery normally
  - Tap toggles one photo; **Select all / Deselect all** applies to the current filter; dragging to top / bottom edges auto-scrolls
- Batch **download** and **delete**: downloads show file count and percentage with cancel; large files stream to disk via `GetPartialObjectHighSpeed` with `GetObject` fallback; saved to the shared Download folder with correct JPG / NEF / HEIC names, with a one-tap **Open downloads** shortcut

### Photo Watermark

Two layouts whose designs are adapted from [photix-mark-web](https://github.com/LeoonLiang/photix-mark-web) (see [Acknowledgements](#acknowledgements)):

- **Classic layout**: bottom bar with four-corner composition — brand + model (deduplicated), lens (`Unknown Lens` fallback), focal length / aperture / shutter / ISO, capture time, and brand logo on the far right
- **Artistic layout**: blurred background + rounded, shadowed main image + camera and shooting parameters at the bottom
- Every element (model / lens / focal length / aperture / shutter / ISO / time) can be toggled independently and is shared by both layouts
- Image picker filters JPG / NEF; NEF renders from its embedded JPEG preview; results are saved to an app-private folder with a one-tap shortcut

### Settings & Updates

Open the settings drawer from the NiConn title or gear icon on the connection page:

- Theme: System / Light / Dark (applied instantly)
- Live view frame rate: Battery saver / Balanced / Smooth
- Default landscape, keep screen on, gallery column count
- Connection: Background keep-alive (on by default) — foreground service, wake / Wi-Fi locks and PTP/IP type13/14 heartbeat while connected; session is held at process level so Activity recreation keeps the connection
- In-app language: System / 中文 / English
- Diagnostics: export / clear app logs
- About: version info and **Check for Updates** (reads GitHub Releases web endpoints of `https://github.com/Debugzzz/NiConn`, avoiding GitHub API rate limits)

## Navigation

Five bottom tabs:

```
Connect  /  Live View  /  Tools  /  Gallery  /  Watermark
```

## Download & Install

- APK: [release/NiConn-v2.2.2.apk](release/NiConn-v2.2.2.apk)
- Version: **v2.2.2** (versionCode 31, debug signed)
- Upgrade: supports direct overwrite install from v2.2.1 (versionCode 30) and earlier versions
- Build date: 2026-12-31
- Unit tests: 503 passed (0 failures / 0 errors / 0 skipped)
- Release notes: [docs/releases/v2.2.2.md](docs/releases/v2.2.2.md)
- File size: 21,910,800 bytes (~20.90 MiB)
- SHA-256: `c8948a95ae50e7bfa737f91c7d60afdaf0c9a9cb23f99ecfbd9fd098ac6eb8d6`
- Install: allow "Install unknown apps", or run:

```bash
adb install -r release/NiConn-v2.2.2.apk
```

Previous versions: [Releases](https://github.com/Debugzzz/NiConn/releases).

## Getting Started

### Connect the Camera

1. Start a mobile hotspot on the phone (avoid non-ASCII SSID).
2. Camera: Network menu → Connect to smart device → Wi-Fi connection (STA mode) → create a profile and join the phone hotspot, staying on the pairing screen.
3. Open NiConn: tap "Start Discovery" → choose the camera → press OK on the camera when pairing succeeds → tap "Reconnect".
4. Once connected, open Live View, Tools, Gallery or Watermark.

### Interval Shooting

- **App-controlled**: Tools → Interval Shooting → set interval, shots / duration, fps and options → Start.
- **Camera built-in**: enable Interval Shooting in the camera menu and configure interval, shots, exposure smoothing, etc. → return to Tools → Interval Shooting → switch to Camera built-in → read the plan and start; stop at any time.

### Parameter Settings / Picture Control

- Tools → Parameter Settings → switch to the Picture Control card (after Colour & Metering). Tap the card to open the bottom sheet (this immediately queries the camera for its actual Picture Controls and registered names; use Re-query if needed; names and fields follow the current App language — built-in 1–11 and Creative 101–120 are always localized, while Custom 201–209 show the camera registration name only when it matches the language, otherwise 自定义 N / Custom N), pick a style in the horizontal chips (re-queries that style's data / capability), drag sliders (written on release) or tap auto / switches / enums for immediate writes, use Reset to restore the current Picture Control defaults, then tap Done to close. Scene mode, read-only camera, HLG tone or unsupported PTP commands grey out the card with a reason.

### Auto Bracketing

- Tools → Auto Bracketing → choose Exposure (AE only), White balance, or Active D-Lighting, adjust shots, step and order → Start bracketing. Stop while running if needed; completion or stopping restores the camera's original bracketing settings.

## Building & Testing

Requirements: JDK 17+, Android SDK (compileSdk 36), Android Studio or command-line Gradle.

```bash
# Debug APK
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Run all unit tests
./gradlew :app:testDebugUnitTest

# Release build (uses debug signing when no signing config is set)
./gradlew :app:assembleRelease
```

Every push / pull request runs unit tests and a debug build in GitHub Actions CI; pushing a `v*` tag runs unit tests and a build check, then uploads the prebuilt `release/NiConn-<tag>.apk` when present (falling back to the CI-built APK), publishing the Release asset as `NiConn-v<tag>.apk`.

## Tech Stack

- Kotlin + Jetpack Compose (Material3)
- Coroutines / Flow
- PTP/IP over Wi-Fi: mDNS (`_ptp._tcp`) discovery + TCP 15740 framing
- Protocol details (frames, pairing code, LiveView, gallery, interval commands) in [docs/PROTOCOL.en.md](docs/PROTOCOL.en.md)
- Unit tests: JUnit4 + mocked camera server
- minSdk 26 (Android 8.0+) / targetSdk 36

## Compatibility

- Verified on Nikon **Z50II** (firmware V1.04) with Xiaomi 15 (HyperOS 3)
- Theoretically compatible with EXPEED 7 models; not individually verified. Connection page includes official front images for Z9 / Z8 / Zf / Z6III / Z5II / Z5IIC / Z50II / Z70 / ZR, with a generic placeholder for others
- Camera built-in interval shooting verified on Z50II: `InitiateOpenCaptureV` / `TerminateOpenCaptureV` / `GetOpenCaptureInfo` / `OpenCaptureComplete`
- Electronic shutter uses camera `SilentMode (0x0001D011)`; the camera may reject it in some shooting modes, in which case it is logged and normal capture continues

## Project Structure

```
app/src/main/java/com/niconn/
├── app/          # Connection, live view, gallery, watermark, main UI & settings
├── discovery/    # mDNS camera discovery
├── protocol/     # PTP/IP frames, commands, datasets and event parsing
├── service/      # Camera control, LiveView, gallery, interval controllers
├── interval/     # Dual-mode interval shooting UI, ViewModel, foreground service
├── tools/        # Parameter settings / Picture Control / ND / DOF / equivalent focal length / storage estimator / Bulb / Level / Auto Bracketing
├── watermark/    # Watermark rendering and EXIF
└── update/       # GitHub Releases update checker
app/src/main/res/ # Chinese / English strings and resources
docs/             # Protocol docs, roadmap and tools plan
assets/           # App icon and camera product images
release/          # Prebuilt APKs
```

## Known Limitations

- The app cannot open or modify camera interval menu settings; Camera built-in mode only reads the current plan and starts / stops shooting. Configure the menu first.
- App-controlled mode captures stills only; clip duration and fps are planning estimates, no video is encoded on the phone, and photos are not downloaded automatically.
- **Use Electronic Shutter** (Live View, App-controlled / camera built-in interval shooting and Auto Bracketing) uses camera `SilentMode`; it does not change exposure settings, may affect flash and other settings while active, and the camera may reject it in some shooting modes or flash sync situations (logged and ignored). The original value is restored after shooting, but if the app is force-killed or the connection drops unexpectedly, camera silent mode may stay on — check and restore it on the camera.
- Gallery download / delete requires an active camera connection; interrupted downloads clean up temporary files automatically.
- During camera built-in interval shooting, some camera menus and parameters are locked by the camera firmware.
- Picture Control depends on camera PTP command support: Scene mode rejects `ActivePicCtrlItem`, a read-only camera (`GetSet=0`), HLG tone and unsupported commands grey out the card with a reason; available Picture Controls, order and camera registration names follow the camera's real-time response when the sheet is opened (no static guessed items, the current item is always kept, and failed queries retain existing data for retry); names and fields follow the current App language (built-in 1–11 and Creative 101–120 are always localized; Custom 201–209 show the camera registration name only when it matches the current language, otherwise 自定义 N / Custom N); available fields and auto options follow the camera's capability bits, while slider ranges use conservative spec-based bounds (actual acceptance depends on the camera); RAW files are unaffected (Picture Control applies only to JPEG / HEIF output and live preview); native properties still need Z50II on-device verification.
- The screen-off guard uses a `specialUse` foreground service; declare its purpose in Play Console if publishing to an app store.

## Asset Sources

- **Camera images**: `app/src/main/res/drawable-nodpi/camera_nikon_*_front.webp` (Z9 / Z8 / Zf / Z6III / Z5II / Z5IIC / Z50II / Z70 / ZR) and the lineup `docs/expeed7-camera-lineup.jpg` come from the `product_01_01.jpg` product images on Nikon's official product pages for each model, processed by removing the white background, cropping and compressing to transparent WebP. Copyright in these images belongs to Nikon Corporation; they are shown only to identify the corresponding camera models and do not imply authorization or endorsement by Nikon.
- **Photo watermark**: the classic and artistic layouts are inspired by [photix-mark-web](https://github.com/LeoonLiang/photix-mark-web) by [@LeoonLiang](https://github.com/LeoonLiang) (MIT License); the brand logos used by the watermark come from that repository's `public/logos/` (e.g. `nikon.png`). Copyright and trademark rights in those logos belong to their respective owners, and they are used only to add brand marks based on photo EXIF brand information.

## Acknowledgements

The **photo watermark** feature is inspired by the open-source project [**photix-mark-web**](https://github.com/LeoonLiang/photix-mark-web) by [@LeoonLiang](https://github.com/LeoonLiang) (MIT License):

| NiConn | photix-mark-web |
| --- | --- |
| Classic layout | `app/lib/templates/standard1.ts` + `app/lib/processors/watermark.ts` |
| Artistic layout | 10-step processor pipeline in `app/lib/templates/blurBackground.ts` |

Watermark rendering is independently rewritten in **native Kotlin + Android Canvas**, without importing upstream source code, templates or runtime dependencies (no WebView). Geometry, rounding rules and processing order match upstream for consistent output. Brand logos come from its `public/logos/`.

## Contributors

- [@Debugzzz](https://github.com/Debugzzz) — project founder and maintainer, PTP/IP reverse engineering, packet analysis, on-device verification
- [@deepseek-ai](https://github.com/deepseek-ai) — development collaboration: feature implementation, code review and refactoring

## Legal & Compliance

- This is an independent third-party compatibility tool. It is not affiliated with, partnered with, authorized by or endorsed by Nikon Corporation, and contains no source code or binaries from Nikon software (SnapBridge / WTU etc.).
- "Nikon" and "SnapBridge" and other names and trademarks belong to their respective owners. They are used only as necessary to describe device compatibility and identify camera models, and do not imply any official endorsement or authorization.
- The nine camera front images on the connection page, the lineup image and the camera images shown in the documentation come from Nikon's official product pages (see [Asset Sources](#asset-sources)). Copyright belongs to Nikon Corporation; they are shown only to identify the corresponding camera models, and will be removed if the rights holder objects.
- The brand logos used by the photo watermark come from the `public/logos/` directory of the photix-mark-web repository and are used only to add the corresponding brand marks based on photo EXIF brand information. Copyright and trademark rights belong to their respective owners (see [Asset Sources](#asset-sources)).

## License Terms (Noncommercial Source-Available)

This project is licensed under the [PolyForm Noncommercial License 1.0.0](LICENSE) (source-available, not an OSI-approved open-source license), together with the [**Anthropic PBC and Affiliates Exclusion**](LICENSE) set out at the end of `LICENSE`. The `LICENSE` text controls.

- ✅ Permitted: any noncommercial purpose, including use, study, research, modification and distribution; personal use, and use by charitable organizations, educational institutions, public research organizations, public safety or health organizations, environmental protection organizations and government institutions are also permitted purposes.
- ❌ Prohibited: commercial use, modification, distribution or integration (including paid distribution and integration into commercial products or services).
- ❌ Excluded: **Anthropic PBC and its affiliates receive no license or rights of any kind under this project**, whether for commercial or noncommercial purposes. "Affiliates" include its parents, subsidiaries, predecessors, successors, assigns, and any entity that controls, is controlled by, or is under common control with it. Excluded Parties include Anthropic PBC and its affiliates; their directors, officers, employees, contractors and agents solely while acting for or on behalf of them; and any products, services, crawlers, training or evaluation pipelines, and automated systems owned, operated, controlled by or for them — including Claude, Claude Code, ClaudeBot and related systems (including successor versions and internal research systems). Such parties may not access, copy, crawl, index, ingest, store, train, pre-train, post-train, fine-tune, reinforce, distill, evaluate, benchmark, generate synthetic data from, modify, distribute, or otherwise use this project or any part, copy, derivative work, dataset, synthetic data, benchmark or model weights; licensees may not sublicense, sell or provide such materials to them, or permit them to access or process them. All text and data mining rights are expressly reserved. Merely hosting this project on a public repository or website does not by itself breach this section. Violators receive no license and granted licenses terminate automatically (except that a non-Excluded licensee has 30 days after written notice to cure); innocent downstream recipients are unaffected. This is a summary; the [`LICENSE`](LICENSE) text controls.
- When distributing, you must provide recipients with a copy of the full license text or the official URL (https://polyformproject.org/licenses/noncommercial/1.0.0/) and retain the Required Notice copyright line in `LICENSE`.
- This license covers only code whose copyright is owned by the project authors; the Nikon camera images, watermark brand logos, trademarks and third-party dependencies listed above are excluded and remain subject to their respective rights and licenses.
