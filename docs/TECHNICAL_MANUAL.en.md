# NiConn Technical Manual

This manual documents how NiConn is built and how its main features are implemented. It applies to **v2.2.2** (versionCode 31) and is intended for developers, contributors and troubleshooting.

- For day-to-day usage, see [USER_MANUAL.md](USER_MANUAL.md).
- For PTP/IP frame formats, opcodes and datasets, see [PROTOCOL.en.md](PROTOCOL.en.md).

## 1. Tech Stack & Architecture

### Stack

- **Language / UI**: Kotlin + Jetpack Compose (Material3)
- **Concurrency / state**: Kotlin Coroutines and Flow (`StateFlow` exposed from controllers and ViewModels)
- **Transport**: PTP/IP over Wi-Fi, mDNS discovery (`_ptp._tcp`) and TCP port 15740
- **Testing**: JUnit4 unit tests with a mock camera server; no instrumentation tests are required to run the suite
- **Android**: minSdk 26 (Android 8.0+), targetSdk 36, compileSdk 36, JDK 17

### Layers

The code is organized in layers under `com.niconn`:

1. **Protocol layer** (`protocol/`): PTP/IP framing, TCP reassembly, command/data/event codecs, `PtpIpSession`, dataset parsers and Nikon opcodes.
2. **Discovery layer** (`discovery/`): mDNS/NSD camera discovery and camera info parsing.
3. **Service layer** (`service/`): session-facing controllers for camera info, device properties, live view, gallery, App-controlled interval shooting, camera built-in interval shooting, settings persistence, keep-alive and EXIF/NEF parsing.
4. **Feature / UI layer** (`app/`, `interval/`, `tools/`, `watermark/`, `update/`): Compose screens, ViewModels, feature controllers and foreground services.
5. **State ownership**: the PTP session lives at process level in `NiConnApplication`, so Activity recreation keeps the connection; `CameraService` exposes connection state to the UI.

### Data flow

- UI screens collect `StateFlow` state from ViewModels; ViewModels call service-layer controllers (`CameraInfoController`, `DevicePropController`, `LiveViewController`, `GalleryController`, `AppIntervalController`, `IntervalShootingController`, `BracketController`).
- Controllers serialize command-channel traffic through `PtpIpSession`; long-running work runs on `Dispatchers.IO`/`Default` and reports progress through `StateFlow`.
- The separate event channel receives camera events (and type 14 Pong replies); `GetEventEx` is polled where camera events drive progress, such as camera built-in interval shooting.
- Feature-specific parsing stays close to its protocol codec (`PtpDataCodec`, `PictureControlCodec`, `OpenCaptureCodec`, `NikonExifReader`, `NefPreviewLocator`) so codecs and rules are unit-testable without Android UI or hardware.

## 2. Project Structure

```
app/src/main/java/com/niconn/
├── AppLog.kt             # In-memory diagnostics log (ring buffer)
├── app/                  # Connection, Live View, Gallery, Watermark UI, main shell & settings
├── discovery/            # mDNS discovery (NsdCameraDiscovery) and info parser
├── protocol/             # PTP/IP frames, commands, datasets, events, session, opcodes
├── service/              # CameraService and controllers (info, props, live view, gallery, interval, keep-alive)
├── interval/             # Dual-mode interval shooting UI, ViewModel, foreground service
├── tools/                # Hub + params/ (Parameter Settings & Picture Control), bracket/, bulb/, dof/, fov/, level/, nd/, storage/
├── watermark/            # Native Canvas watermark renderer, EXIF, embedded JPEG, layout, storage
└── update/               # GitHub Releases update checker
app/src/main/res/         # Chinese / English strings, themes and camera artwork
docs/                     # User/technical/protocol docs, releases, manual sources and assets
assets/                   # App icon and documentation images
release/                  # Prebuilt APKs (release/NiConn-v<ver>.apk)
.github/workflows/        # ci.yml and release.yml
```

## 3. Build, Test & Release

Requirements: JDK 17+, Android SDK with compileSdk 36, and Android Studio or the command-line Gradle wrapper.

```bash
# Unit tests + debug APK (matches CI)
./gradlew :app:testDebugUnitTest :app:assembleDebug

# Outputs
app/build/outputs/apk/debug/app-debug.apk
app/build/reports/tests/testDebugUnitTest/
```

- **Unit tests**: 503 tests as of v2.2.2 (0 failures / 0 errors / 0 skipped).
- **CI** (`.github/workflows/ci.yml`): runs on every `push` and `pull_request`; executes `:app:testDebugUnitTest --no-daemon` and `:app:assembleDebug --no-daemon`, then uploads the test report and debug APK as artifacts.
- **Release** (`.github/workflows/release.yml`): triggered by pushing a `v*` tag; runs unit tests and a debug build check, then creates a GitHub Release:
  - Release notes are read from `docs/releases/v<ver>.md` (for example `docs/releases/v2.2.2.md`).
  - The APK asset is `NiConn-v<ver>.apk`. If `release/NiConn-v<ver>.apk` exists it is preferred; otherwise the debug APK built by the release workflow is used.
  - Published artifacts are **debug-signed** (they come from the debug build; `assembleRelease` produces an unsigned APK unless a signing config is added). Upgrade installs keep app data; if a signature mismatch occurs, uninstalling clears saved cameras, settings, exposure history and caches.
- **Version rules**: `versionName` and `versionCode` live in `app/build.gradle.kts`; bump both together, keep `versionCode` strictly increasing for overwrite upgrades, tag the commit as `v<versionName>`, and add `docs/releases/v<versionName>.md` before pushing the tag.

## 4. Core Implementation

### 4.1 Connection & Camera Info

- **Discovery**: `NsdCameraDiscovery` browses mDNS service `_ptp._tcp.local`. Instances are named `<model>_<serial>` with SRV port 15740 and TXT records (`guid`, `vid`, `pid`, `apps`).
- **Session & pairing**: the command channel sends a type 1 Init Command Request (persisted client UUID from `ClientIdentityStore`, device name, 64 KiB buffer) and receives a type 2 ACK; a second TCP connection carries the event channel (type 3/4). The app then sends `GetDeviceInfo (0x1001)` and `OpenSession (0x1002)`. If pairing is required, it calls `GetPtpipPairingCode (0x952B)` and `CompletePairing (0x935A)`; the camera may then close the session, and paired clients skip the pairing-code flow on reconnect.
- **Saved camera**: `SavedCameraStore` remembers the last camera for quick reconnect without discovery.
- **Camera info**: `CameraInfoController` reads model, firmware and serial from DeviceInfo; battery via `0x5001`; lens via `LensSort (0xD0E1)` / `LensID (0xD0E0)` with EXIF `LensModel` fallback; storage via `GetVendorStorageIDs (0x9209)` (fallback `0x1004`), `GetStorageInfo (0x1005)` and `GetNumObjects (0x1006)` (with JPEG/NEF/HEIF handle-count fallback); shutter count from the first 256 KiB of the latest JPEG/NEF (`GetPartialObjectEx 0x9431`, fallback `0x101B`) by parsing EXIF MakerNote tag `0x00A7` (fallback `0x0037`). Each field degrades independently when a card is absent or a query fails; storage IDs `0` and `0x00010000` are treated as no card.
- **Model artwork**: `CameraProductImages` maps nine EXPEED 7 models (Z9, Z8, Zf, Z6III, Z5II, Z5IIC, Z50II, Z70, ZR) to bundled transparent WebP front images; other models use a generic placeholder. The connection page also offers a three-step guide (phone hotspot → camera STA pairing → discover & connect) and automatic pairing-code confirmation.

### 4.2 Live View & Focus

- **Frames**: `StartLiveView (0x9201)` / `EndLiveView (0x9202)` control the stream; `GetLiveViewImageEx (0x9428)` polls frames. Each LiveViewObject is a 1024-byte big-endian header plus a 640×424 JPEG (Z50II whole size 5568×3712). `Device_Busy (0x2019)` backs off and retries; `Not_LiveView (0xA00B)` triggers a restart.
- **Frame rate**: `FrameRateMode` sets the minimum start-to-start interval: Power saver 200 ms (~5 fps), Balanced 80 ms (~12 fps), Smooth 16 ms (up to ~60 fps, limited by camera response and Wi-Fi). Communication time counts inside the interval.
- **Grid & orientation**: the rule-of-thirds grid is computed from the actually displayed frame, drawn as translucent white dividers clipped to the picture, and aligned for both portrait Fit and landscape rotated/cropped views.
- **Tap-to-focus**: `ChangeAfArea (0x9205)` sends full-sensor coordinates derived per frame from the LiveView header whole/image sizes; `AfDrive (0x90C1)` starts focus. The AF box is drawn from camera-returned whole coordinates (axes swapped when the bitmap is rotated 90° in landscape). Out-of-focus results (`0xA002`) and other transient hints auto-dismiss after ~3 s.
- **Parameter sync**: exposure tiles (aperture, shutter, ISO, exposure compensation, white balance) refresh about every 0.8 s (`PROP_SYNC_INTERVAL_MS = 800`), using camera-supported enums and writability; shutter speeds snap to standard stops. Tiles grey out when the shooting mode makes a value AUTO/read-only. Tapping a tile expands an inline wheel picker above it (no overlay, usable in landscape); drag/flick to preview and release to commit, or tap a value, then Done to close.
- **Focus mode**: `StillFocusMode (0xD061)` is read/written by the focus-mode button, cycling AF-S / AF-C / AF-A / MF.
- **Electronic shutter (Live View)**: each capture reads `SilentMode (0x0001D011)`, writes `1` only if not already on, and restores the original value after success, failure or cancellation. Read/write/restore failures are logged and never block capture. `SilentMode` does not change exposure settings and may affect flash behavior; the camera may reject it in some modes.

### 4.3 Parameter Settings & Picture Control

- **Read-only mode & polling**: the current mode comes from `ExposureProgramMode (0x500E)`; for U1/U2/U3, `UserMode (0xD0FC)` resolves the actual mode (P/A/S/M/AUTO/SCN). The app never switches modes. Eight parameters in three groups (exposure: aperture/shutter/ISO/EV; colour & metering: white balance/metering; focus: focus mode/focus area) are polled every 800 ms via `GetDevicePropDesc (0x1014)` (fallback `GetDevicePropValue 0x1015`); writes use `SetDevicePropValue (0x1016)` with raw value bytes.
- **Grey-out rules** (`ParamsRules`): P locks aperture/shutter, A locks shutter, S locks aperture; AUTO/SCN lock aperture, shutter, ISO, white balance and metering; MF fixes focus area to single point; disconnected, camera read-only (`GetSet=0`), and Bulb/Time shutter values in M/S are locked. Locked tiles still show live camera readings. Focus-area options follow the focus mode. Write failures show a ~3 s notice and re-read the real camera state.
- **Picture Control query**: opening the card/sheet queries `ActivePicCtrlItem (0xD200)` property-description enum values (supported items/order), `GetPicCtrlDataList (0x9443)`, `GetPicCtrlCapabilityList (0x9444)`, then the active item's `GetPicCtrlData (0x90CC)` / `GetPicCtrlCapability (0x90CF)`. No static guessed items are added; the current item is always kept, and failed queries retain previous data for Re-query. Querying uses a separate state and does not occupy write `busy` or block polling.
- **Picture Control editing**: style chips write `ActivePicCtrlItem (0xD200)` and re-query data/defaults/capability; field edits and Reset write `SetPicCtrlData (0x90CD)`. Fields include Effect level (0–100, step 10), Quick sharp and its level, Sharpening, Mid-range sharpening, Clarity, Contrast, Brightness, Saturation, Hue, Monochrome filter effects, Toning and Toning density. Fields are filtered by capability bits (conservative spec-based ranges when missing); Quick sharp greys Sharpening/Mid-range sharpening/Clarity, and B&W toning greys Toning density. Sliders preview locally and write on release; auto chips/switches/enums write immediately; failed writes re-read camera values with a ~3 s toast.
- **Localization rules**: built-in 1–11 and Creative 101–120 names/fields always follow the App language. Custom / cloud / other unknown items display the camera `RegistrationName` whenever non-empty (trimmed, regardless of App language); when blank, 201–209 fall back to `自定义 N` / `Custom N`, others to `优化校准 N` / `Picture Control N`.
- **Restrictions & edge cases**: Scene mode, read-only camera (`GetSet=0`), HLG tone, unsupported PTP commands or disconnect grey out the card with a reason. Flexible Color / Cloud Creative items (`base=0`) show no adjustment fields when the camera returns no capability bits, with a hint to switch styles; if capability bits are returned they are honored. Z50II firmware does not expose Cloud slots (301–309) over PTP, so the sheet suggests saving them as Custom Picture Controls in the camera's Manage Picture Control menu (e.g. C4–C9) and tapping Re-query. RAW files are unaffected; Picture Control applies only to JPEG/HEIF output and live preview.

### 4.4 Interval Shooting

#### App-controlled mode

- **Planning**: intervals 1 s / 2 s / 3 s / 5 s / 10 s / 15 s / 30 s / 1 min / 2 min / 5 min / 10 min, shots/duration linkage, and 24/30/60 fps clip estimates (`shots ÷ fps`). The estimate is planning only; the app captures stills and never encodes video. Setup options include autofocus on the first shot, screen-off guard, shutter beep and electronic shutter.
- **Scheduling**: `AppIntervalController` uses a 50 ms tick on a monotonic clock and schedules start-to-start. The next deadline is the actual capture start plus the interval, so communication/capture time does not accumulate drift. If a capture overruns the interval, the next shot starts immediately when due (catch-up without skipping shots or building a burst debt), then re-anchors from that start. The running screen shows progress, a countdown ring, elapsed/remaining time, and supports pause/resume, retry current shot, end confirmation and shoot again.
- **Pre-focus**: optional one-time pre-focus before the first shot sends `StartLiveView`, polls `DeviceReady` (up to 10 busy polls), sends `AfDrive`, then polls `DeviceReady` (up to 30 polls). Failures are logged and non-fatal.
- **Capture**: each shot sends `InitiateCaptureRecInMedia (0x9207)` with parameters `[-1, 0]` (`0xFFFFFFFF, 0`), then polls `DeviceReady (0x90C8)` every 100 ms up to 10 s. Pause freezes countdown/elapsed time; resume shifts the deadline; retry resumes from the next shot preserving progress; errors stop to an error state. Photos stay on the camera card and are not downloaded.
- **Electronic shutter**: optional whole-run `SilentMode` handling — read before the first shot, set to `1` if needed, restore the original value in a `finally` block on completion/stop/error; no redundant write when already `1`; failures are only logged.
- **Screen-off guard**: `IntervalShootingService` (foreground service, `specialUse`) with notification, `PARTIAL_WAKE_LOCK` and the process-level session keeps the plan running while locked. On disconnect the plan stops and returns to setup.

#### Camera built-in mode

- **Read-only configuration & progress**: `GetOpenCaptureInfo (0x9447, [1])` returns the configured shots/total duration/estimated interval when idle and remaining shots/seconds while shooting. Menu parameters (interval, shot count, exposure smoothing, time-lapse video, etc.) cannot be opened or modified by the app; they must be configured in the camera menu first.
- **Start / stop**: `InitiateOpenCaptureV (0x9445, [1])` starts (with busy retries, 800 ms apart, up to 4), `TerminateOpenCaptureV (0x9446)` stops, and `OpenCaptureComplete (0xC10F)` is consumed from `GetEventEx` event polling (`ObjectAdded` as fallback). Stop sends Terminate once and waits for completion or an 8 s timeout; cancel/disconnect sends no command.
- **Disconnect behavior**: `abortForDisconnect()` marks an error and cancels monitoring without sending Terminate; the UI keeps a notice that the camera may still be shooting.
- **Electronic shutter**: applied before start, held for the whole sequence, and restored after completion/stop/timeout/error; no redundant write when already `1`; read/write/restore failures are logged and never block starting; on disconnect no restore is attempted (the connection is gone — check silent mode on the camera).

### 4.5 Auto Bracketing

- **Native properties**: AE/WB/ADL bracketing uses `EnableBracketing (0xD0C0)`, `BracketingType (0xD078)`, AE step/pattern/next-count (`0xD0C1`–`0xD0C3`), WB step/pattern (`0xD0C4`/`0xD0C5`), ADL pattern/step (`0xD0C6`/`0xD0C7`), `SelectBracketChangeFactor (0xD079)`, `BracketingOrder (0xD07A)`, `ExposureEvStep (0xD056)`, `HdrMode (0xD130)` and `UserMode (0xD0FC)`. U1–U3 resolve the actual mode; P/A/S/M allow bracketing while AUTO/SCN or unreadable modes block it.
- **Flow**: `BracketController` snapshots the original bracketing properties, writes `EnableBracketing=0`, type and type-specific parameters, then `EnableBracketing=1` with readback verification. Each frame is triggered with `InitiateCaptureRecInMedia (0x9207, [-1, 0])` (up to 5 busy retries), followed by `DeviceReady` polling every 100 ms up to 10 s. Completion, stop, cancellation or error settles the camera (`DeviceReady` up to 1.5 s) and restores the snapshot; if nothing was written yet, no restore is needed. The setup page shows the resolved mode (e.g. `User Mode U1 · Aperture Priority A`), original bracketing state, HDR and EV step; the running page shows progress, exposure-sequence filmstrip and restore snapshot.
- **Constraints & estimate**: 3/5/7/9 shots for AE/WB, 2–5 for ADL; 7/9 shots are disabled at ≥2.0 EV step; M-mode change factor applies only to M (including U modes mapped to M); WB bracketing requires non-RAW output and ADL requires SDR tone. Duration is estimated as `max(2, count × 2)` seconds. The running page keeps the screen on and requires the app to stay in the foreground; sync status is shown as a single-line Auto sync/Offline capsule.
- **Electronic shutter**: optional `SilentMode (0x0001D011)` apply/restore around the run, with no redundant write when already `1`. Failures are isolated: read/write/restore errors are only logged and never affect bracketing capture, original-setting restore or the final state. The switch is disabled while disconnected/loading or blocked by mode/HDR.

### 4.6 Gallery

- **Listing & thumbnails**: `GetObjectHandles (0x1007)` is queried unfiltered plus format-filtered (JPEG/NEF) to derive format badges; `ObjectInfo` fields are little-endian with a 52-byte fixed area. Thumbnails come from memory → disk cache (`cacheDir/camera-thumbs/<camera>`, keyed by handle) → `GetThumb`. If a refresh sees cached handles disappear (deletion can shift handles), the cache is invalidated.
- **Viewer tiers**: grid thumbnail → `GetLargeThumb (0x90C4)` transitional image → `GetFhdPicture (0x920F)` (up to 1920×1080 JPEG, cached in `camera-fhd-v1`) → when zoomed ≥1.5×, the full-resolution embedded preview loads on demand. For NEF, `NefPreviewLocator` parses the TIFF IFD and `GetPartialObjectEx (0x9431)` reads only the embedded JPEG range; if locating fails, the object streams to a temp file. Results are cached in `camera-full-v2`. EXIF auto-rotation, pinch zoom, bounded pan and double-tap reset are applied.
- **Multi-select & batch actions**: long-press enters selection mode with haptic feedback; single-finger drag brushes selection or erasure (starting on an unselected item selects, starting on a selected item deselects); two-finger drag scrolls; Select all/Deselect all applies to the current filter; dragging to top/bottom edges auto-scrolls. Batch download and delete (`DeleteObject 0x100B`) require an active connection. The photo info dialog shows filename, format, size, resolution, ISO, shutter, aperture, focal length, lens, camera and capture time.
- **Download**: objects ≥8 MiB prefer `GetPartialObjectHighSpeed (0x9400)` after `ChangeApplicationMode (0x9435)` ON, streaming sequential 4 MiB chunks to disk, terminating on cancel, then leaving application mode; unsupported or failed transfers fall back to streamed `GetObject`. Progress covers completed files plus current bytes and is cancellable. Files are saved to the shared Download folder with JPG/NEF/HEIC names. Temp files from failed, cancelled or preview downloads are deleted automatically.

### 4.7 Photo Watermark

- **Layouts**: Classic uses a bottom bar with four-corner composition (deduplicated brand + model, lens with `Unknown Lens` fallback, focal length/aperture/shutter/ISO, capture time, brand logo on the right). Artistic uses a blurred background, rounded shadowed main image and camera/shooting parameters at the bottom. Each element can be toggled independently and is shared by both layouts.
- **Rendering**: independently rewritten in native Kotlin + Android `Canvas` (`WatermarkRenderer`, `WatermarkLayout`, `WatermarkLogo`), inspired by photix-mark-web without importing upstream source code, templates or runtime dependencies and without a WebView. Geometry, rounding rules and processing order are matched to upstream for consistent output. Brand logos come from photix-mark-web's `public/logos/`.
- **Input & output**: the picker accepts JPG/NEF. `BitmapFactory` cannot decode NEF, so `EmbeddedJpeg` extracts the largest embedded JPEG preview and decodes that. EXIF is parsed from the file or embedded preview (`WatermarkExif`). Results are saved to an app-private folder with a one-tap shortcut.

### 4.8 Other Tools

- **ND Long Exposure**: converts shutter speed for ND filter stops.
- **Depth of Field / Hyperfocal**: calculates DOF range, hyperfocal distance and near/far limits.
- **Equivalent Focal Length / FOV**: DX ↔ FX equivalence and horizontal/vertical/diagonal angles of view.
- **Storage & Battery Estimator**: estimates shots, recordable duration and battery use by format and capacity.
- **Bulb / Long Exposure Timer**: reads camera mode, shutter and remaining exposure (`0xD0BE`), provides preset/custom countdown and exposure history, and optional remote Bulb control that restores camera settings.
- **Level**: live roll, pitch and portrait yaw gauges from camera level-sensor properties (`0xD067`, `0xD07D`, `0xD07E`).

### 4.9 Settings & Updates

- **Preferences**: `AppSettingsStore` persists theme (System/Light/Dark, applied instantly), frame rate (Power saver/Balanced/Smooth), default landscape, keep screen on, gallery columns and background keep-alive (on by default). In-app language (System/中文/English) uses `AppCompatDelegate.setApplicationLocales`; the settings drawer opens from the NiConn title or the connection-page gear icon.
- **Background keep-alive**: when enabled and connected, `ConnectionKeepAliveService` runs as a `specialUse` foreground service with an ongoing notification, `PARTIAL_WAKE_LOCK` and `WIFI_MODE_FULL_HIGH_PERF` Wi-Fi lock. `PtpIpSession` sends a PTP/IP type 13 Ping on the event channel and expects type 14 Pong every 10 s.
- **Diagnostics**: `AppLog` keeps a 2000-entry in-memory ring buffer and mirrors to Logcat (`NiConn`). Settings can export logs as a text file under `cacheDir/logs` (shared via `FileProvider`) or clear them.
- **Updates**: `UpdateChecker` reads GitHub Releases web endpoints of `https://github.com/Debugzzz/NiConn` — primarily `/releases/latest` (follows the redirect to `/releases/tag/<tag>`), falling back to `/tags.atom` (using the entry link/id, not the title, because annotated tags put a description there). This avoids the unauthenticated GitHub API limit (60 requests/hour per IP). Versions are compared semantically with `BuildConfig.VERSION_NAME`; the dialog links to the release page (no in-app APK download).

## 5. Compatibility, Known Limitations & Caveats

- **Verified baseline**: Nikon Z50II (firmware V1.04) with Xiaomi 15 (HyperOS 3). EXPEED 7 models are theoretically compatible but not individually verified.
- **Camera built-in interval parameters**: the app cannot open or modify camera menu interval settings; it only reads the current plan and starts/stops shooting. Configure the menu before connecting (some menus are unavailable while connected to the phone). Some camera menus and parameters are locked by firmware during shooting.
- **App-controlled interval mode**: stills only — clip duration/fps are planning estimates, no video is encoded on the phone, and photos are not downloaded automatically.
- **Electronic shutter caveats**: implemented via camera `SilentMode (0x0001D011)`; it does not change exposure settings, may affect flash and other settings while active, and the camera may reject it in some shooting modes or flash-sync situations (logged and ignored). The original value is restored after shooting, but if the app is force-killed or the connection drops unexpectedly, camera silent mode may stay on — check and restore it on the camera. Camera built-in interval mode cannot restore on disconnect because the connection is gone.
- **Auto Bracketing**: native properties follow the Z50II MTP spec; real-camera read/write, triggering and restore behavior still need on-device confirmation. WB bracketing requires non-RAW output; ADL bracketing requires SDR tone; 7/9 shots conflict with ≥2.0 EV step; M-mode change factor applies only in M (including U modes mapped to M); the running page requires the app in the foreground.
- **Parameter Settings**: mode is read-only and cannot be switched in the app; mode constraints, camera read-only (`GetSet=0`), disconnect and Bulb/Time shutters grey out items; write failures re-read camera state.
- **Picture Control**: depends on camera PTP command support. Scene mode rejects `ActivePicCtrlItem`; read-only camera, HLG tone and unsupported commands grey out the card. Available items/order/registration names follow real-time camera responses (no guessed static list; current item kept; failed queries retain data for retry). Built-in/Creative names and fields follow the App language; custom/cloud/other items show the camera registration name when non-empty regardless of language, otherwise a localized fallback. Flexible Color / Cloud Creative (`base=0`) items cannot be fine-tuned when the camera returns no capability bits; Z50II firmware does not expose Cloud slots 301–309 over PTP — save them as Custom Picture Controls in-camera and Re-query. Fields/auto options follow capability bits; slider ranges use conservative spec bounds whose actual acceptance depends on the camera. RAW files are unaffected.
- **Gallery**: download/delete requires an active connection; interrupted downloads clean up temp files automatically. Very large NEF previews may fall back to streaming the full object to a temp file if the embedded preview range cannot be located.
- **Watermark**: NEF output renders from the embedded JPEG preview rather than demosaicing RAW data; output is limited by preview resolution.
- **Foreground services**: screen-off guard and background keep-alive both use `specialUse` foreground services declared in `AndroidManifest.xml`. If publishing to an app store, declare their purposes in Play Console and keep the manifest subtype descriptions accurate.
- **Signing**: published release artifacts are debug-signed (built from the debug variant; `assembleRelease` is unsigned unless a signing config is added); distribution/upgrade behavior depends on matching signatures.

## 6. Tests & Verification

- **Suite**: 503 JUnit4 unit tests as of v2.2.2, all passing. Tests run on the JVM against `MockCameraServer` and codec fixtures, so no physical camera is required.
- **Coverage areas**:

| Area | Representative tests |
| --- | --- |
| Protocol | PTP/IP frames, TCP reassembly, command/data/property-group/device-value codecs, `PtpIpSession` against the mock camera server |
| Discovery & info | Info parsing, product image mapping, camera info controller, Nikon names, EXIF/NEF preview parsing |
| Services | Camera service, device properties, live view, App interval controller/plan, camera built-in interval controller, gallery controller/performance, thumbnail cache |
| Parameters & Picture Control | Lock rules, formatting, ViewModel, Picture Control codec/controller/rules/format/ViewModel |
| Auto Bracketing | Plan rules, controller snapshot/apply/capture/restore and electronic shutter, ViewModel |
| Tools & features | ND/DOF/FOV/storage calculators, Bulb controller/format/record, level angles, watermark renderer/EXIF/embedded JPEG/logo/layout/storage, update checker, diagnostics log, gallery drag-select, viewfinder geometry, zoom math, app-level formatting |
- **On-device verification status**:
  - Verified on Z50II (V1.04): discovery/pairing/session, camera info, Live View and focus, App-controlled interval shooting, camera built-in interval shooting (`InitiateOpenCaptureV` / `TerminateOpenCaptureV` / `GetOpenCaptureInfo` / `OpenCaptureComplete`), gallery and watermark workflows.
  - Pending / partial on-device confirmation: native Auto Bracketing property read/write, triggering and restore; Picture Control native commands (query/switch/edit/reset) and capability handling; electronic shutter `SilentMode` read/write/restore including rejection and abnormal-exit recovery. These are implemented to the Z50II spec and covered by unit tests, but release notes still recommend confirming actual behavior on a real camera.
  - Unit tests validate logic, framing and failure handling; they do not replace hardware verification of camera firmware behavior or Wi-Fi link quality.
  - New features should add mock-camera tests for success, rejection, busy/retry, disconnect and restore paths, and be checked against a real camera before release notes claim device verification.
