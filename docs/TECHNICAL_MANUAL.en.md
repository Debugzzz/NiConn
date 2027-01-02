# NiConn Technical Manual

This manual applies to **NiConn v2.2.6** (versionCode 35, updated 2027-01-03). NiConn is an independently implemented third-party compatibility tool for Nikon cameras; it is not affiliated with, authorized by or endorsed by Nikon Corporation.

The manual is split into two parts:

- **Main body (Usage Guide)** — what each feature is for and how to use it: entry points, screens, controls, defaults, enabled/disabled states and user-facing limitations. It intentionally contains no protocol, command, property-ID, class or architecture details.
- **Appendices (Technical Implementation & Development)** — tech stack, project structure, build/test/release workflow, core protocol and implementation notes, and unit-test/on-device verification status.

## Version information

| Item | Value |
| --- | --- |
| App version | **v2.2.6** (versionCode **35**) |
| Updated | **2027-01-03** |
| System requirements | Android 8.0+ (minSdk 26 / targetSdk 36 / compileSdk 36) |
| Package name | `com.niconn.app` |
| Tested on | Nikon Z50II (firmware V1.04) + Xiaomi 15 (HyperOS 3) |
| Unit tests | **549 tests**, all passing (see Appendix D) |
| Release package | `release/NiConn-v2.2.6.apk` — 21,964,876 bytes, SHA-256 `33715df082d6317b36c6062dc88b1fc36edbb3cf9b1d869ffa03ce034e04460b`, debug-signed, 2027-01-03 |

> **v2.2.6 verification note:** on-device **read-only** probing on Z50II firmware V1.04 confirmed descriptors, current values and enum/range options for the 24 second- and third-batch settings plus Tone Mode, Auto ISO, HDR, Shutter Type and Color Space. Actual **write** behavior still depends on the camera's current mode/state and firmware, and is listed as pending confirmation in Appendix D.

### Release highlights (v2.2.3–v2.2.6)

- **v2.2.3**: Parameter Settings adds the persistent **Shooting Options → Use Electronic Shutter** switch (directly toggles camera silent mode); 4 new unit tests.
- **v2.2.4**: the electronic-shutter card adds the current shutter-state subtitle (`Current: Electronic shutter` / `Current: Mechanical shutter` / `Current: --`); 1 new unit test.
- **v2.2.5**: Parameter Settings opens directly while disconnected and clears stale cache; connection-page lens detection reloads on every connection, adds focal/aperture spec fallback and more third-party Z-lens mappings; 5 new unit tests.
- **v2.2.6**: Parameter Settings expands from 8 to **41 parameters** across **8 groups** (adds Auto ISO trio, Shutter type, Active D-Lighting, Color space, Tone mode, HDR, exposure aids, quality, lens correction, AF subject detection/priority/lock-on/wide-area sizes, flash); available options follow the camera's live state with fallback lists; 36 new unit tests (549 total).

Related documents:

- Illustrated Chinese user manual: [USER_MANUAL.md](USER_MANUAL.md)
- PTP/IP protocol reference (frames, opcodes, datasets): [PROTOCOL.en.md](PROTOCOL.en.md)
- Release notes and changelog: [docs/releases/](releases/) and [CHANGELOG.md](../CHANGELOG.md)

---

# Part I — Usage Guide

## 1. Connection, Camera Info & Quick Reconnect

**What it's for / when to use it:** Connect NiConn to a Nikon camera over the phone's Wi-Fi hotspot so the app can control shooting, read camera/lens/storage status, and browse the card. Use the saved-camera card for fast reconnects after the first pairing.

### 1.1 Before connecting

- Turn on the phone's mobile hotspot and keep the phone on the NiConn connection page.
- On the camera (Z50II example): open **Network menu → Connect to Smart Device → Wi-Fi connection (STA mode)**, create a profile, join the phone hotspot and stay on the pairing screen.
- Use a hotspot SSID made of Latin letters/digits/symbols (avoid Chinese SSIDs), and disable hotspot "device isolation" if discovery does not find the camera.
- The camera connects as a client of the phone hotspot. Only one camera can be connected at a time.

### 1.2 First connection and pairing

1. Open the **Connect** tab. The standby card shows **READY** and **Start Discovery**.
2. Tap **Start Discovery**; the card switches to **SCANNING** and shows the number of cameras found. Each result shows the camera's network name (e.g. `Z50_2_8095684`) and identifier, with a **Connect** action.
3. Tap the camera. The app shows **Connecting to …** and connects to the camera.
4. On first pairing, the app shows **Pairing Complete** together with a pairing code. Confirm the prompt with **OK** on the camera, wait until the camera displays "Connecting", then tap **Reconnect**. **Cancel** abandons the attempt.
5. After the connected page appears, the app remembers the camera under **Previously Connected**. Future sessions can tap **Connect** on that card to reconnect directly without discovery or the pairing code. Tap **Remove** to delete the saved record (needed if the hotspot or camera address changed).

### 1.3 Connected page & camera info

The connected page shows the camera artwork (built-in official front images for nine EXPEED 7 models — Z9, Z8, Zf, Z6III, Z5II, Z5IIC, Z50II, Z70, ZR — or a generic placeholder), model name, firmware version, Wi-Fi/hotspot connection status and a **Disconnect** action. The following fields load in the background and never block connection:

| Field | Display / fallback |
| --- | --- |
| Camera Model | Marketing name (e.g. Nikon Z50II); `Reading…` while loading |
| Firmware | `Ver. x.xx` |
| Lens | Lens name; "No lens attached" when no lens is mounted; if a mounted lens is not in the name table, a focal-length/aperture spec label (e.g. `35mm f/1.7`, `16-50mm f/3.5-6.3`) or "Lens not recognized" when no spec can be read |
| Shutter Count | Read from the latest photo; shows `—` with a hint when no photo is available |
| Battery | Percentage and battery icon; `—` on failure |
| SD Card | Used / total capacity with progress bar, photo count and per-card labels; "No memory card" or "Read-only" when applicable; card icon warns at high usage |

Each field degrades independently: a missing card, failed query or unavailable value shows `—`/a hint instead of blocking the page. Switching away and back or reconnecting cancels old background reads.

### 1.4 Lens detection (updated in v2.2.5)

- Lens information is re-read on **every new connection**, so swapping lenses and reconnecting shows the current lens without restarting the app.
- When the camera reports that a lens is mounted, the app trusts that reading and **does not fall back to an older lens model from a previously taken photo's EXIF** (which would otherwise show the old lens after a swap). A photo's EXIF lens is only used when the camera cannot report lens information at all.
- If the mounted lens is not in the built-in name table (new or third-party lenses), the app reads the lens's focal length and maximum aperture and displays a spec label such as `35mm f/1.7` or `16-50mm f/3.5-6.3`. If no usable spec is available it shows "Lens not recognized"; if no lens is mounted it shows "No lens attached".
- Named third-party Z-mount lenses added in v2.2.5: Viltrox AF 16mm F1.8 Z, Viltrox AF 20mm F2.8 Z, Viltrox AF 25mm F1.7 Z, Viltrox AF 35mm F1.7 Z, Sigma 56mm F1.4 DC DN | C, Tamron 35-150mm F/2-2.8 Di III VXD and Tamron 28-75mm F/2.8 Di III VXD G2.
- Nikon lenses added in v2.2.5: NIKKOR Z DX 16-50mm f/2.8 VR and NIKKOR Z DX MC 35mm f/1.7.
- The diagnostic log records the detected lens ID alongside the displayed lens name to help identify unknown lenses.

### 1.5 Disconnect, keep-alive & background behavior

- **Disconnect** ends the connection and returns to the standby guide; the saved camera record remains.

**Background keep-alive — what it's for / when to use it:** When you want the camera link to stay alive while the phone screen is locked or you switch to another app (for example during a long interval sequence or while handling the camera), enable this option. It keeps the shared Wi-Fi hotspot link and the camera session active and shows an ongoing notification; it is not needed for short foreground sessions.

- **Background keep-alive** (Settings → Connection, **On by default**): while connected, NiConn keeps the connection and Wi-Fi alive with an ongoing notification when the screen is locked or the app is in the background. Turn it off to stop the notification and background keep-alive. Disconnecting or turning the switch off stops it automatically.
- Long-running background survival still depends on the phone's battery optimization. Allow notifications and set NiConn to "No restrictions" / allow autostart if needed.
- If the connection is lost, the app reports the disconnection and asks you to reconnect; the saved camera can be used for a quick retry.

---

## 2. Live View

**What it's for / when to use it:** Use Live View whenever you want to compose and focus from the phone, adjust exposure parameters quickly, or trigger a still without touching the camera. The preview is a reference for framing and focus; the camera takes the full-resolution photo and saves it to its memory card.

### 2.1 Entering Live View and screen layout

Connect a camera and open the **Live View** tab. Live View starts automatically (if not, tap **Start Live View**). The screen contains:

- **Viewfinder** — live preview with a translucent white rule-of-thirds composition grid, corner framing marks, a **LIVE** readout (preview size) and a **STANDBY** state when idle.
- **Top bar** — connection/standby status capsule on the left and a rotate button (portrait/landscape) on the right.
- **Control area** — five parameter tiles: **Exposure** (exposure compensation), **WB**, **ISO**, **Shutter**, **Aperture**; below them a shutter row with the **Focus** mode capsule (e.g. `Focus AF-S`), the central shutter button, and the **Electronic shutter** capsule.
- **Bottom navigation** — hidden in landscape to maximize the viewfinder; restored in portrait or when leaving the tab.

Preview is a low-resolution reference for composition and focus; final photo detail is determined by the camera and shooting settings.

### 2.2 Tap-to-focus

**What it's for / when to use it:** Tap the exact part of the scene you want in focus when the camera is on a tripod or out of reach; useful for macro, still life and off-center subjects.

- Tap a point in the viewfinder to focus there using single-point autofocus. The app converts the tap to full-frame coordinates and asks the camera to focus.
- The amber AF box reflects the camera's reported focus position/area, not simply the finger position; on Z50II single-point AF snaps to the nearest AF point grid, so the box may be slightly offset.
- Tap-to-focus does not work in MF or when the lens AF switch is off. Out-of-focus and other transient notices auto-dismiss after about 3 seconds.

### 2.3 Focus mode capsule

**What it's for / when to use it:** Switch the camera's focus behaviour from the phone: **AF-S** for stationary subjects, **AF-C** for moving subjects, **AF-A** to let the camera choose, or **MF** when focusing manually on the lens.

The **Focus** capsule left of the shutter cycles **AF-S → AF-C → AF-A → MF**. It reads and writes the camera's focus mode; the setting stays in sync with the camera (about every 0.8 s). A write failure shows a notice, and if the lens physical switch is set to MF the camera may override the selected mode.

### 2.4 Electronic shutter (Live View)

**What it's for / when to use it:** Use the per-shot toggle when you want a silent, vibration-free capture just for the next shots without permanently changing the camera's silent-mode setting. It is a temporary, per-shot override; to change the camera's silent mode persistently, use **Parameters → Shooting Options → Use electronic shutter** (see section 5.6).

The **Electronic shutter** capsule right of the shutter is a per-shot toggle. When on, each still capture:

1. Checks the camera's silent-shooting setting.
2. Temporarily enables silent shooting (electronic shutter) if it is not already on.
3. Restores the original setting after the photo completes, fails or is cancelled; if it was already on, it is not written again.

Enabling silent mode may affect flash and other settings tied to the mechanical shutter; the camera may reject it in some modes. Read/write/restore problems are only logged and never block the photo. This switch is independent from the interval-shooting and auto-bracketing electronic-shutter switches, and from the persistent **Shooting Options** switch in Parameter Settings.

### 2.5 Five-parameter inline wheel

**What it's for / when to use it:** Make quick exposure changes (exposure compensation, white balance, ISO, shutter speed, aperture) while watching the live preview, without opening the full Parameter Settings page. Available choices and read-only states follow the camera and the current shooting mode.

Tapping any of the five parameter tiles highlights it and expands a horizontal wheel **above** the tiles (no dark overlay; usable in landscape). Drag or flick to preview values, then release to commit the centered value. The current value, available choices and writability sync with the camera about every 0.8 s; changes made on the camera body appear automatically. Tiles that are read-only or auto-controlled in the current shooting mode are greyed out and cannot be opened (an open wheel closes if the parameter becomes locked).

### 2.6 Landscape, grid & frame rate

**What it's for / when to use it:** Use landscape mode for a larger, uncluttered preview (for example when the phone is mounted on a cage or tripod); adjust grid and frame-rate options to balance composition guidance against battery use and link speed.

- **Landscape**: tap the rotate button, or enable **Default Landscape** in settings. The viewfinder fills the available area; controls rotate 90° in place and remain usable (including the inline wheel and both capsules). Landscape hides the bottom navigation.
- **Grid**: always-on rule-of-thirds lines, clipped to the actual visible image for both portrait fit and landscape rotated/cropped display.
- **Frame rate** (Settings → Live View): **Power Saver** (~5 fps), **Balanced** (~12 fps), **Smooth** (up to ~60 fps; default). Actual speed depends on camera response and Wi-Fi link quality.

---

## 3. Settings & Updates

**What it's for / when to use it:** Change app appearance, language, Live View behaviour, background keep-alive, gallery layout, diagnostics and update checks. Settings apply immediately and are kept on the device; no camera connection is needed to change them.

Open the settings drawer from the **Connect** tab by tapping the **NiConn** title or the gear icon. Close it with the close button, the dimmed backdrop or the system back gesture.

| Group | Setting | Options / default | Effect |
| --- | --- | --- | --- |
| Theme | Theme | System / Light / Dark (default **Dark**) | Applies immediately across all screens, viewer, dialogs and drawer |
| Language | Language | System / 中文 / English | In-app language switch, applied immediately; built-in/Creative Picture Control names and labels follow it |
| Live View | Frame Rate | Power Saver / Balanced / Smooth (default **Smooth**) | Controls live preview refresh; affects battery/network use only, not capture settings |
| Live View | Landscape by Default | Off (default) / On | Enter Live View in landscape |
| Live View | Keep Screen On | On (default) / Off | Keeps the Live View page awake |
| Connection | Background Keep-alive | On (default) / Off | Keeps Wi-Fi and the camera connection alive while connected or locked, with an ongoing notification |
| Gallery | Thumbnail Columns | 3 (default) / 4 / 5 | Grid density, applied immediately |
| Diagnostics | Export Logs | Action | Writes the in-app log to a text file and opens the share sheet |
| Diagnostics | Clear Logs | Action | Clears the in-memory log (up to 2000 entries) |
| About | Version | Read-only (`2.2.6`) | Current app version |
| About | Check for Updates | Action | Checks the latest GitHub release; see below |
| About | GitHub Repository / License / Device Support | Read-only links/values | Project repository, PolyForm NC 1.0.0, verified device note |

**Check for Updates**: shows **Checking…**, then either **Up to date**, **Check failed**, or a dialog offering to open the release page (**Download**) or **Later**. The app never downloads or installs an APK silently; the release page opens in the browser. Update checks work without a GitHub account.

**Diagnostics**: logs include connection events, frame/debug counts, parameter queries, gallery refresh stats, interval progress, watermark/EXIF summaries and update results. Exported logs may contain camera IP, camera network name, filenames and EXIF summaries — review before sharing.

---

## 4. Tools Hub

**What it's for / when to use it:** The Tools tab is the starting point for the shooting and reference workflows: Parameter Settings, Interval Shooting and Auto Bracketing at the top with live summaries, plus offline calculators and shooting aids below.

The **Tools** tab shows:

- **Connection pill** (top right): camera name when connected, "Camera not connected" otherwise; tap to go to Connect. Active/connected states use a green breathing dot; inactive/warning states stay static.
- **Three live summary cards**, sharing the same design and height:
  1. **Camera Settings** — current mode with description, aperture / shutter / ISO / exposure-compensation readouts, and WB / Focus / Metering pills; tap to open the full parameter page. The card always opens Parameter Settings, even while disconnected (the page then shows its disconnected state and "Connect a camera first").
  2. **Interval Shooting** — "Dual mode", App-controlled / In-camera, summary and three pills; light and dark visual variants.
  3. **Auto Bracketing** — mode, original bracketing state, HDR and EV step plus Exposure / WB / ADL pills; tap to open the bracket setup.
- **Calculators** (offline): ND Long Exposure, Depth of Field, Focal & FOV, Storage & Battery.
- **Shooting Aids**: Bulb / Long Exposure, Level.

Summary cards and the connection pill refresh automatically; the full controls live in each subpage.

---

## 5. Parameter Settings & Picture Control

**What it's for / when to use it:** Open Parameter Settings when you want to see the camera's current shooting mode and adjust camera settings from the phone without walking through the camera menus — exposure and Auto ISO, exposure aids, colour/metering/HDR, JPEG/RAW quality, lens corrections, autofocus behaviour, flash, and Picture Control styles. Values update automatically as you change them on the camera, and items the camera cannot currently change are shown greyed with the reason.

Entry: Tools → **Camera Settings** summary card or the Parameter Settings page. There is no manual refresh button; synchronization is automatic (about every 0.8 s).

**Reachable while disconnected (v2.2.5).** Tapping the summary card / Parameter Settings while no camera is connected no longer redirects to the Connect page: the page opens normally and shows its disconnected state — the mode card and every parameter group are greyed, the footnote shows **Connect a camera first**, and the Picture Control card reads **Camera not connected**. Any cached camera values from the previous connection are cleared on disconnect, so stale readings never remain on screen. Connect a camera to make the page active again.

### 5.1 Page layout & current mode (read-only)

The page is ordered top to bottom as: **current mode card → Exposure → Exposure aid → Color & metering → Picture Control (full-width card) → Quality → Lens correction → HDR → Focus → Flash → Shooting options (Use electronic shutter) → footnote**.

The top card shows the camera's current mode with a short description. The mode is **read-only** — the app never switches P / A / S / M / AUTO / SCN or U1–U3; change modes on the camera. When the camera is in **U1 / U2 / U3**, the app resolves the actual mode behind the user setting and displays both, e.g. `User Setting U1 · Aperture Priority A`; the effective mode decides which parameters are locked. The sync capsule shows a green breathing dot + **Auto sync** (single line), or **Offline** when disconnected; parameter values refresh about every 0.8 s.

### 5.2 41 parameters across 8 groups

| Group | Count | What the group is for |
| --- | ---: | --- |
| Exposure | 8 | Primary exposure controls plus Auto ISO and shutter type |
| Exposure aid | 5 | Step sizes, self-timer-like exposure delay and flicker control |
| Color & metering | 5 | White balance, metering, Active D-Lighting, colour space and tone mode |
| Picture Control | — | Choose and fine-tune the image style (full-width card; section 5.7) |
| Quality | 5 | Image size/quality, RAW compression and noise reduction |
| Lens correction | 4 | Vignetting, distortion, diffraction and vibration reduction |
| HDR | 2 | HDR mode and strength |
| Focus | 8 | Autofocus mode/area, subject detection, priority, lock-on and custom AF boxes |
| Flash | 4 | Built-in flash mode, flash compensation and sync-speed limits |

Each group header shows how many items are adjustable: `N adjustable` when all are editable, or `N adjustable · M locked` when some are locked. Adjustable tiles show the current value and **Tap to adjust** with an amber dot. Locked tiles are greyed, show a lock icon and the reason, but still display the live camera reading; tapping them does nothing. Option lists and ranges come from the camera's live state, so available choices can change with mode, lens or camera state.

### 5.3 Parameter reference by group

#### Exposure (8)

**What it's for:** Day-to-day exposure control: the four main values, automatic ISO behaviour and the shutter mechanism.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| Aperture | Lens opening (f-number); controls depth of field and light | Camera-provided aperture values, e.g. `f/1.7` … `f/16` | Locked in P/S (`P mode auto-match` / `S mode auto-match`); locked in AUTO/SCN |
| Shutter | Exposure time; shows `Bulb`/`Time` when selected | Camera-provided shutter speeds; `Bulb` / `Time` labels | Locked in P/A (`P mode auto-match` / `A mode auto-match`); locked in AUTO/SCN; locked when the current shutter is Bulb/Time in M/S (`Bulb/Time locked`) |
| ISO | Sensor sensitivity | Camera ISO values (e.g. 100–51200) | Locked in AUTO/SCN |
| Exposure comp. | Brighten or darken relative to the camera's metered exposure | EV values in the current EV step, e.g. `+0.0`, `-0.3` | Only read-only if the camera reports it (not mode-locked) |
| Auto ISO | Let the camera raise ISO automatically as light changes | Off / On | Locked in AUTO/SCN |
| Auto ISO limit (Auto ISO upper limit) | Upper ISO cap for Auto ISO, to limit noise | Camera ISO values, e.g. 200–204800 | Locked when Auto ISO is off (`Auto ISO is off`); locked in AUTO/SCN |
| Min. shutter (minimum shutter speed) | Slowest shutter speed Auto ISO may use before raising ISO | `Auto` or a shutter value | Locked when Auto ISO is off (`Auto ISO is off`); locked in AUTO/SCN |
| Shutter type | Choose mechanical, electronic front-curtain or automatic shutter | Mechanical / Front-curtain / Auto | Locked in AUTO/SCN; locked while silent mode (electronic shutter) is on (`Silent mode is on`) |

#### Exposure aid (5)

**What it's for:** Configure how finely exposure is adjusted, add a release delay to reduce hand shake, and avoid flicker banding.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| Exposure EV step | Size of exposure adjustments for exposure compensation and bracketing | 1/3 EV / 1/2 EV / 1 EV | Only read-only if the camera reports it |
| ISO step | Size of ISO adjustments | 1/3 EV / 1 EV | Only read-only if the camera reports it |
| Exposure delay | Delay after pressing the shutter to reduce hand/button shake | Off / 0.2 s / 0.5 s / 1 s / 2 s / 3 s | Only read-only if the camera reports it |
| Flicker reduction | Reduce flicker banding in still photos under artificial light | Off / On | Locked while silent mode is on (`Silent mode is on`) and while HDR is on (`HDR is on`) |
| Flicker frequency | Match the AC mains frequency to reduce flicker | 50 Hz / 60 Hz / Auto | Only read-only if the camera reports it |

#### Color & metering (5)

**What it's for:** Control colour rendering and how the camera measures brightness, including dynamic range and HDR/output format choices.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| White balance | Correct colour casts from the light source | Auto / Daylight / Fluorescent / Incandescent / Flash / Cloudy / Shade / Choose color temp / Preset manual / Natural light auto (camera options) | Locked in AUTO/SCN |
| Metering | Choose how the camera measures scene brightness | Center-weighted / Matrix / Spot / Highlight-weighted | Locked in AUTO/SCN |
| Active D-Lighting | Preserve highlights and lift shadows in JPEG/HEIF output | Off / Low / Normal / High / Extra high / Auto | Locked in AUTO/SCN; locked under HLG tone (`HLG tone locked`) |
| Color space | Output colour gamut for JPEG/HEIF | sRGB / Adobe RGB / BT.2100 | Locked under HLG tone (`HLG tone locked`); under HLG the output is BT.2100 |
| Tone mode | Choose standard SDR or wide-dynamic-range HLG output | SDR / HLG | Locked in Scene mode; choosing HLG locks Picture Control, Active D-Lighting, HDR mode/strength and Color space |

#### Quality (5)

**What it's for:** Choose the file format/size and noise-reduction behaviour of the photos written to the camera card.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| Image size | Pixel dimensions of the image; options are text returned by the camera (e.g. Large/Medium/Small or pixel dimensions such as `5568x3712`) | Camera-provided text options | Locked when Image quality is RAW-only (`Not adjustable in RAW`) |
| Image quality | File format and JPEG quality | JPEG Basic / JPEG Normal / JPEG Fine / RAW / RAW+JPEG Basic / RAW+JPEG Normal / RAW+JPEG Fine | Only read-only if the camera reports it |
| RAW compression | RAW compression method to save card space | Lossless compressed / High efficiency★ / High efficiency | Only read-only if the camera reports it |
| Long exposure NR | Reduce noise on long exposures | Off / On | Locked while silent mode is on (`Silent mode is on`) |
| High ISO NR | Reduce noise at high ISO | Off / Low / Normal / High | Only read-only if the camera reports it |

#### Lens correction (4)

**What it's for:** Lens-specific optical corrections and image stabilisation.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| Vignette control | Correct corner darkening at wide apertures | Off / Low / Normal / High | Only read-only if the camera reports it |
| Auto distortion control | Correct barrel/pincushion distortion | Off / On | Only read-only if the camera reports it |
| Diffraction compensation | Recover sharpness at small apertures | Off / On | Only read-only if the camera reports it |
| Vibration reduction | Lens stabilisation mode | Off / Normal / Sports | May be read-only depending on the lens/state (e.g. some Viltrox lenses report it read-only); shown as `Camera read-only` |

#### HDR (2)

**What it's for:** Combine multiple exposures into one HDR image with preserved highlights and shadows. HDR conflicts with Auto Bracketing and some other settings.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| HDR mode | Turn HDR off, on for one photo, or on continuously | Off / On (single photo) / On (continuous) | Locked in AUTO/SCN; locked under HLG tone (`HLG tone locked`); turning HDR on locks Flicker reduction (`HDR is on`); camera HDR on conflicts with Auto Bracketing |
| HDR strength | Strength of the HDR effect | Low / Normal / High / Extra high / Auto | Only adjustable when HDR mode is on (`HDR is off` otherwise); locked in AUTO/SCN and under HLG tone |

#### Focus (8)

**What it's for:** Autofocus behaviour for different subjects: focus mode and AF-area pattern, subject detection, shutter-release priority, tracking stickiness and the size of the two custom wide-area boxes.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| Focus mode | Choose how the camera focuses | AF-S / AF-C / AF-A / MF | Not mode-locked; read-only if the camera reports it |
| AF-area mode | Choose which focus area pattern is used | Options vary with focus mode: single-point, auto-area, wide-area S/L/C1/C2, pinpoint, dynamic S/M/L, 3D-tracking where supported; in MF fixed to single-point | In MF fixed to single-point and locked (`Fixed single-point in MF`); invalid choices fall back when focus mode changes |
| Subject detection | Detect people, animals, vehicles, birds or airplanes | Off / Auto / People / Animal / Vehicle / Birds / Airplanes | Locked in Scene mode |
| AF-C priority | Prioritise shutter release or focus accuracy in AF-C | Release / Focus + release / Focus | Only read-only if the camera reports it |
| AF-S priority | Prioritise shutter release or focus accuracy in AF-S | Release / Focus | Only read-only if the camera reports it |
| Focus lock-on | How strongly focus sticks to a subject that moves or is briefly blocked | High / Slightly high / Normal / Slightly low / Low | Only read-only if the camera reports it |
| Wide-area AF C1 | Size of the first custom wide-area AF box, shown as `W × H` (e.g. `3 × 3`) | Width 1–19 step 2; height 1–11 step 2 | Locked in MF (`Not available in MF`) |
| Wide-area AF C2 | Size of the second custom wide-area AF box, shown as `W × H` | Width 1–19 step 2; height 1–11 step 2 | Locked in MF (`Not available in MF`) |

#### Flash (4)

**What it's for:** Control the built-in flash and flash exposure limits. Some fields are read-only depending on the camera's flash state or specification.

| Parameter | What it's for | Options / range | Lock / link rules |
| --- | --- | --- | --- |
| Built-in flash mode | Choose TTL automatic or manual flash output | TTL flash / Manual flash | Locked in AUTO/SCN |
| Flash compensation | Adjust flash output relative to automatic flash exposure | 1/6 EV steps (e.g. `-3.0` … `+3.0 EV`) | On Z50II firmware this field is read-only by specification in all modes (`Camera read-only`), so the current value is displayed but cannot be written here; may also be read-only without a compatible external flash |
| Flash sync speed | Fastest shutter speed that syncs with flash; may show an `auto FP` marker | Camera shutter-speed values, e.g. `1/250s` or `1/250s (auto FP)` | Locked in AUTO/SCN |
| Slow flash speed limit | Slowest shutter speed allowed in slow-sync flash | Camera shutter-speed values | Locked in AUTO/SCN |

### 5.4 Lock / link rules summary

The grey-out state is recalculated from the camera's live values. The reasons shown in the UI are in the "Reason" column.

| Condition | Locked items | Reason shown |
| --- | --- | --- |
| Camera disconnected | All parameters, Picture Control, and the Shooting Options switch | `Camera not connected` (footnote: `Connect a camera first`) |
| Camera reports an item read-only in the current state | That item | `Camera read-only` |
| P mode | Aperture, Shutter | `P mode auto-match` |
| A mode | Shutter | `A mode auto-match` |
| S mode | Aperture | `S mode auto-match` |
| AUTO mode | Aperture, Shutter, ISO, White balance, Metering, Auto ISO, Auto ISO limit, Min. shutter, Shutter type, Active D-Lighting, HDR mode, HDR strength, Flash mode, Flash sync speed, Slow flash speed limit | `AUTO mode locked` |
| Scene (SCN) mode | Same as AUTO mode, **plus** Tone mode and Subject detection | `Scene mode locked` |
| Auto ISO off | Auto ISO limit, Min. shutter | `Auto ISO is off` |
| Silent mode (electronic shutter) on | Shutter type, Long exposure NR, Flicker reduction | `Silent mode is on` |
| HDR off | HDR strength | `HDR is off` |
| HDR on | Flicker reduction | `HDR is on` |
| HLG tone | Picture Control, Active D-Lighting, HDR mode, HDR strength, Color space | `HLG tone locked` (Picture Control card: `HLG tone locked`) |
| MF focus mode | AF-area mode (fixed to single-point); Wide-area AF C1 / C2 | `Fixed single-point in MF`; `Not available in MF` |
| RAW-only Image quality (RAW) | Image size | `Not adjustable in RAW` |
| Bulb / Time shutter in M or S | Shutter | `Bulb/Time locked` |
| Lens / camera state | May make individual items read-only, e.g. Vibration reduction with some Viltrox lenses, Flash compensation without a compatible external flash or on Z50II specification | `Camera read-only` |
| Value unavailable | Item | `Unavailable` |

Notes:
- The camera may report a different set of read-only fields as its mode, lens or state changes; the app follows each live update rather than a fixed snapshot.
- When focus mode changes, an out-of-list AF-area choice falls back to a valid option.
- The Picture Control card has its own lock states — see section 5.7.

### 5.5 Bottom picker sheet

Tap an adjustable tile to open the bottom picker (`ADJUST · <parameter>`):

- Shows a large preview value and **Current** value, with a close (`×`) button and **Done** at the bottom.
- **Drag or flick** the wheel to preview choices; the value is written to the camera once when released and snaps to the nearest option. **Tap** a visible value to select and write it immediately.
- Close with **Done**, `×`, the backdrop or back; changes already written are kept.
- Writes are queued and serialized; a write failure shows a toast for about 3 seconds, re-reads the real camera value (so the tile shows what the camera actually accepted), and stays editable afterwards; timeouts restore operability and show a timeout notice.

### 5.6 Shooting options → Use electronic shutter (v2.2.3 / v2.2.4)

**What it's for / when to use it:** Use this card when you want to **persistently** switch the camera between electronic (silent) and mechanical shutter from the phone, for example for quiet venues or to avoid shutter shock for a whole session.

The card is placed after the Focus group (in the 41-parameter layout it sits below the final Flash group) and before the footnote. It shows:

- Title: **Use Electronic Shutter**
- Subtitle showing the current shutter state: **Current: Electronic shutter** / **Current: Mechanical shutter** / **Current: --**
- A switch reflecting the camera's silent-mode state.

Behavior:

- The app reads the camera's silent-mode state and keeps the card in sync with the parameter polling (about every 0.8 s). Toggling the switch writes the setting directly to the camera and immediately reads it back; the subtitle updates to the real state.
- This is a **persistent setting**: it changes the camera's silent mode directly and is not restored when you leave the page. Enabling silent mode locks Shutter type, Long exposure NR and Flicker reduction in the parameter groups (reason `Silent mode is on`).
- The switch is disabled when no camera is connected or the camera state could not be read (subtitle `Current: --`).
- If the camera refuses the change (for example in some shooting modes or with flash sync), the app shows a toast: **“Set failed: the camera rejected the electronic shutter setting (possibly not allowed in this mode or with flash sync)”** and keeps the camera's real state (read back).
- If the app is force-killed or the connection drops unexpectedly, check the camera's silent mode on the camera body and turn it off there if needed.
- **Not the same as the temporary per-shot switches:** Live View (section 2.4), Auto Bracketing (section 6.5) and Interval Shooting (section 7) each have their own **Use Electronic Shutter** option that turns silent mode on only for that capture/run and restores the original state afterwards. This card is the permanent camera setting.

### 5.7 Picture Control (new in v2.1.x, refined through v2.2.1)

**What it's for / when to use it:** Choose the camera's colour/style rendering — built-in, Creative or Custom Picture Control styles — and fine-tune its parameters (sharpening, clarity, contrast, brightness, saturation, hue, monochrome filters and toning) for JPEG/HEIF output and the live preview. Use it when you want a ready-made look or want to adjust a registered Custom style without using the camera menus.

**Placement & card.** Parameter Settings adds a **Picture Control** group with a full-width card placed **after "Color & Metering" and before "Quality"** (previously before "Focus"; the 41-parameter layout puts the style card between colour/metering and image quality). The card shows the current Picture Control name and either `Effect level <value> · Tap to adjust`, `Tap to adjust`, or `Tap to switch style` when no field is adjustable. Reading states show `Reading…`; an active query shows `Querying camera…`.

**Card states / lock reasons.** The card is greyed with a reason when:

- **Camera not connected**
- **Scene mode locked** (scene mode does not allow Picture Control changes)
- **HLG tone locked** (HLG tone is not adjustable)
- **Camera read-only**
- **Not supported by camera** (the camera does not support this feature)

**Real-time query when opening.** Opening the Picture Control card/sheet queries the camera immediately for the available Picture Control items **and their order**; no static guessed items are added. While querying, the style chips are disabled and the sheet shows **Querying camera…** (a loading placeholder if no data yet). Afterward a **Re-query** action is available; failed queries keep previous data and allow retry without reporting the camera as unsupported. Selecting a style re-queries that style's current data, defaults and capabilities, refreshing fields, ranges and defaults. The current item is always kept in the list.

**Available items (as returned by the camera):**

| Range | Family | Names (English) |
| --- | --- | --- |
| 1–11 | Built-in | Standard, Neutral, Vivid, Monochrome, Portrait, Landscape, Flat, Auto, Flat Monochrome, Deep Tone Monochrome, Rich Tone Portrait |
| 101–120 | Creative | Dream, Morning, Pop, Sunday, Somber, Drama, Silence, Bleach, Melancholic, Pure, Denim, Toy, Sepia, Blue, Red, Pink, Charcoal, Graphite, Binary, Carbon |
| 201–209 | Custom | Custom 1–Custom 9 (camera registration name when non-empty; otherwise `Custom N`) |
| Other/unknown | Camera-returned | Camera registration name when non-empty; otherwise `Picture Control N` |

**Naming / language rules:** Built-in 1–11 and Creative 101–120 always use localized names in the current app language (Chinese or English), regardless of the camera's registration name. Custom 201–209 and other camera-returned items display the camera's non-empty registration name (trimmed) **regardless of the app language**; when blank, 201–209 fall back to `Custom N` (Chinese: `自定义 N`) and other items to `Picture Control N` (Chinese: `优化校准 N`). The older v2.1.2 rule that only used a custom name when it matched the app language was **superseded in v2.2.1** by this registration-name rule. All field labels and value labels follow the app language.

**Style chips.** Horizontal chips select the active Picture Control; tapping a different style writes it to the camera and refreshes that style's data/defaults/capabilities. Chips are disabled while querying or writing.

**Adjustable fields** (shown/hidden according to camera capability; values are fine-tuned in the sheet):

| Field | Range / values | Notes |
| --- | --- | --- |
| Effect level | 0–100, step 10; plus **Auto** when supported | Camera capability decides whether Auto is offered |
| Quick sharpening | On / Off | When On, the camera ignores Sharpening / Mid-range sharpening / Clarity; those fields are greyed with a note |
| Quick sharp level | −2 … +2; plus **Auto** when supported and Quick sharpening is On | Auto is not offered when Quick sharpening is Off |
| Sharpening | 1/4-stop display (e.g. `+1.0`, `+0.25`); plus **Auto** when supported | |
| Mid-range sharpening | 1/4-stop display; plus Auto when supported | |
| Clarity | 1/4-stop display; plus Auto when supported | |
| Contrast | 1/4-stop display; plus Auto when supported | |
| Brightness | 1/4-stop display; plus Auto when supported | |
| Saturation | 1/4-stop display; plus Auto when supported | |
| Hue | 1/4-stop display; plus Auto when supported | |
| Filter effects (monochrome) | Off / Yellow / Orange / Red / Green | Shown for monochrome-base Picture Controls |
| Toning (monochrome) | B&W / Sepia / Cyanotype / Red / Yellow / Green / Blue Green / Blue / Purple Blue / Red Purple | Shown for monochrome-base Picture Controls |
| Toning density (monochrome) | 0–28 integer steps | Greyed/ignored when Toning is B&W |

**Interaction:** Sliders preview locally while dragging and write once on release. **Auto** chips, switches and enum chips write immediately. **Reset to default** writes the current style's default data back to the camera. **Done** closes the panel. A failed write re-reads the camera's actual value and shows a toast for about 3 seconds. Writes show `Writing to camera…` while busy.

**Flexible Color / Cloud Creative & other limits:**

- Flexible Color / Cloud Creative custom Picture Controls (created with base 0) with **no capability bits returned** do not show adjustment fields; the sheet shows "This Picture Control was created via Flexible Color / Cloud Creative and can't be adjusted in the app" plus "You can still switch styles above". If the camera does return capability bits, fields are shown according to those capabilities.
- Any Picture Control with no adjustable fields shows "This Picture Control can't be adjusted here" and a switch-style hint.
- On Z50II firmware, Cloud Picture Control slots (e.g. 301–309) are not exposed over the connection. Save them on the camera via **Manage Picture Control → Save/edit** as a Custom Picture Control (e.g. C4–C9), then tap **Re-query** to select them in the app.
- Picture Control affects JPEG/HEIF output and the live preview only; **RAW files are unaffected**.
- Scene mode, camera read-only, HLG tone and unsupported cameras disable the card as listed above.
- Custom curve editing is not provided; existing custom curve data in a Picture Control is preserved when fields are edited.

---

## 6. Auto Bracketing

**What it's for / when to use it:** Shoot a sequence of frames with differing exposure, white balance or Active D-Lighting so you can pick the best result later (exposure/HDR blending, colour temperature variants, shadow/highlight variants) without changing settings between shots. The app uses the camera's native bracketing and restores your original settings when the run finishes.

Entry: Tools → **Auto Bracketing** (or the hub summary card). Requires a connected camera.

### 6.1 Types and camera status

- **Exposure (AE only)** — native exposure bracket around the base exposure.
- **White balance (WB)** — shifts cooler/warmer per shot; requires JPEG or another non-RAW format (the camera rejects RAW / RAW+JPEG).
- **Active D-Lighting (ADL)** — progressively lifts shadows/preserves highlights; requires SDR tone (the camera rejects HLG).

The mode/status card shows the current mode, original bracketing state, HDR and EV step; the sync capsule is a single line showing **Auto sync** with a green breathing dot on active states, or **Offline** when disconnected (also "Reading"/"Mode unsupported" while loading or blocked). Switching type or parameters immediately updates the sequence preview and parameter availability.

### 6.2 Prerequisites and blocking

| Condition | UI behavior | Action |
| --- | --- | --- |
| Camera disconnected | "Camera not connected" guard; Start unavailable | Connect first |
| Reading camera status | "Reading camera status…" | Wait |
| Mode not P / A / S / M | Guard "Auto bracketing is unavailable in <mode> mode"; Start blocked | Switch the camera to P / A / S / M |
| U1 / U2 / U3 | Resolved to the actual mode: mapped to P / A / S / M allows bracketing (mapped to M also unlocks M-mode variables); mapped to AUTO / SCN or unreadable blocks | Adjust the U-mode's exposure mode on the camera |
| Camera HDR on | "Camera HDR is on and conflicts with auto bracketing"; Start blocked | Turn off HDR in the camera menu |
| Original camera state unavailable | Unavailable state | Reconnect and retry |

### 6.3 Parameters and rules

| Type | Shots | Step / strength | Order / sequence | Special rules |
| --- | --- | --- | --- | --- |
| Exposure (AE only) | 3 / 5 / 7 / 9 | Camera EV-step dependent: 1/3-stop EVs 0.3–3.0, 1/2-stop 0.5–3.0, 1-stop 1.0 / 2.0 / 3.0 | Order: `0 → - → +` or `- → 0 → +`; M-mode variables: Flash/Speed, Flash/Speed/Aperture, Flash/Aperture, Flash, Flash/ISO | 7 / 9 shots are incompatible with a step ≥ 2.0 EV (disabled; may fall back to 5 shots); M-mode variables apply only in M (including U modes mapped to M) |
| White balance | 3 / 5 / 7 / 9 | WB step 1 / 2 / 3 stops | Base 0; cooler / warmer per shot | Requires non-RAW format; rejected for RAW / RAW+JPEG |
| Active D-Lighting | 2 / 3 / 4 / 5 | ADL strength: Auto / Low / Normal / High / Extra High (**only selectable for 2 shots**) | Fixed "Off → Enhanced" for more than 2 shots | Requires SDR tone; rejected under HLG |

The **sequence preview** card visualizes each frame horizontally for the selected type ("under ← → over", "cooler ← → warmer", "subtle ← → strong") with base, step, order/count summary. The **bracket settings** card shows each parameter with its value and **Tap to adjust**; locked items are greyed with a reason (`M mode only`, `Only for 2 shots`, `Not supported in this mode`, `Conflicts with HDR`, `Unavailable now`). Tapping an adjustable parameter opens a bottom picker; the value applies and syncs to the camera when selected; **Done** closes it. The footer explains the selected type's format/tone requirement and "original settings restored when finished or cancelled"; the Start button shows `N shots · about N sec`.

### 6.4 Running page, restore & controls

- Before starting, the app snapshots the camera's original bracketing settings, writes the selected bracket settings and triggers shots one by one.
- The running hero shows the actual camera model (fallback Z50II), type, shots and step summary and a phase pill (Preparing / Bracketing / Restoring / Completed / Stopped / Error).
- The progress card shows a progress ring, `Shot N of M`, current exposure/step, progress bar, start/estimated end and elapsed/remaining/taken metrics. The sequence filmstrip marks completed/current/pending frames and notes the next frame; after completion it notes photos are on the camera card.
- The **Auto-restore original settings** card shows the snapshot and status (**Snapshotted** while running, **Restored** after completion, **Check** / "Could not confirm restore" on failure, **Unchanged** if nothing was written).
- **Stop Shooting** asks for confirmation ("Stop Auto Bracketing?" — ending the bracket restores original camera settings; taken photos stay on the card): **Stop & Restore** / **Keep Shooting**.
- After completion or stop: **Shoot Again** or **Done**. On error: **Retry**; if restore failed, also **Retry Restore** and **Exit Anyway** (with a warning to check the camera menu).
- The running page keeps the screen on and requires the app to stay in the foreground and connected. Photos remain on the camera card. If restore cannot be confirmed, check Auto Bracketing / HDR in the camera menu.

### 6.5 Shooting Options — Use Electronic Shutter (temporary, v2.2.2)

**What it's for / when to use it:** Use this option when you want the whole bracket run to be silent/vibration-free without permanently changing the camera's silent-mode setting. It is **temporary**: it enables silent mode before the run and restores the previous state afterwards. It is separate from the persistent **Parameters → Shooting Options → Use Electronic Shutter** switch (section 5.6), which changes the camera setting directly and leaves it changed.

The setup page includes a **Shooting Options** card with a **Use Electronic Shutter** switch (default **Off**). Its subtitle explains that it turns on camera Silent mode (electronic shutter) before shooting and restores it afterwards.

- The switch is disabled while the camera is disconnected, while camera status is being read, or when bracketing is blocked by mode or HDR.
- When On, before bracketing starts the app reads the camera's silent-mode state and temporarily enables it if it is not already on.
- After completion, stop, cancellation or error the original state is restored. If silent mode was already on, it is not written again.
- A read or write failure is only logged and does not block bracketing or original-setting restore.
- A failure to restore the electronic-shutter state is only logged and does not affect the bracketing restore state or final state.
- If the app is force-killed or the connection drops unexpectedly, check whether camera Silent mode is still on and restore it on the camera.

---

## 7. Interval Shooting

**What it's for / when to use it:** Capture a series of stills at a fixed interval for time-lapse, star trails or long-term observation — either with the app driving every shot (**App Control**) or by starting/stopping the camera's own interval timer (**Camera Built-in**). Both modes only trigger stills on the camera; the photos stay on the card and no video is encoded on the phone.

Entry: Tools → **Interval Shooting** (summary card). The setup page top has a mode selector: **App Control** (default) and **Camera Built-in**.

Both modes only trigger photos on the camera: photos stay on the camera card, are never auto-downloaded to the phone, and no time-lapse video is encoded on the phone.

### 7.1 App Control mode

**Shooting plan**

- **Interval**: horizontal wheel with 1 s / 2 s / 3 s / 5 s (default) / 10 s / 15 s / 30 s / 1 min / 2 min / 5 min / 10 min.
- **Shots / Duration linked**: tap either value to open a wheel. Editing shots updates duration (`shots × interval`); editing duration recalculates shots. Shot presets range from 10 to 5000 (default **720**), custom range 1–99,999; duration presets from 10 minutes to 24 hours.
- Summary stats show shots, shooting duration and estimated end time. Clip duration = shots ÷ fps; choose **24 / 30 / 60 fps** (default 30). This is an estimate only — no video is produced.
- Footer estimates end time and approximate storage use (~30 MB per shot RAW+JPG).

**Shooting Options**

| Option | Default | Behavior |
| --- | --- | --- |
| Autofocus First Shot | On | Performs one pre-focus before the first shot; failure is logged and does not stop shooting |
| Screen-off Guard | On | Keeps shooting while locked with an ongoing notification (may request notification permission on first use); shows a hint when off |
| Shutter Beep | On | Plays a soft beep after each shot |
| Use Electronic Shutter | Off | Temporarily enables camera Silent mode before shooting and restores the original state after completion/stop/error; camera rejection is logged and shooting continues. This is a temporary per-run option, distinct from the persistent Parameters → Shooting Options switch (section 5.6) |

**Running page**

- Shows back, phase labels (Preparing / Waiting / Capturing / Paused / Completed / Stopped / Interrupted), camera name, progress (`Shot N of M`, percentage, bar, start / estimated end, elapsed / remaining / taken) and a countdown ring for the next shot with interval label.
- **Pause / Resume** freezes and resumes timers and countdown; **Retry Shot** appears when a single shot fails; **End** asks for confirmation ("End Interval Shooting?" with taken count and note that taken photos stay on the card).
- After completion: **Shoot Again** / **Done**. Connection loss automatically stops the plan, returns to setup and reports how many shots were taken (`Camera disconnected; interval shooting stopped (N shots captured)`).
- If Screen-off Guard is on, shooting continues while locked with an ongoing notification; keep the camera connected. Timing is start-to-start; slow card writes can make the actual interval longer than selected.

### 7.2 Camera Built-in mode

**Before you start:** configure interval shooting in the **camera menu** first (interval, shot count, exposure smoothing, time-lapse video, etc.). The app **cannot open or modify** these menu settings. After connecting, camera menus may be unavailable while the phone is connected — set the camera menu first, then connect.

**Setup page:**

- Three-step "How It Works" guide and **Current Camera Settings** card showing camera shot count, total duration and estimated interval (e.g. `About 1 shot every N s (camera menu is authoritative)`); `Reload` refreshes it. It can show active progress if the camera is already interval shooting, or an error/unset hint.
- **Shooting Options** card with **Use Electronic Shutter** (new in **v2.2.2**, default **Off**, temporary for the run): when On, the app reads and enables camera Silent mode before starting and keeps it for the whole run, restoring the original state after completion, stop, timeout or error. It does not write again if already on; read/write failure is only logged and does not block start. On disconnect no restore is attempted — check Silent mode on the camera. This is separate from the persistent Parameters → Shooting Options switch (section 5.6), which changes the camera setting directly. The card does not allow editing interval / shots / exposure smoothing or other camera menu items.
- **Start Interval Shooting** is enabled when connected (otherwise a Connect hint is shown).

**Running page:**

- Shows phase (Starting / Shooting / Stopping / Completed / Stopped / Interrupted), progress (taken / total shots, percentage, bar, start / estimated end, elapsed / remaining / camera duration) and remaining shots/time from the camera.
- **Stop Shooting** asks for confirmation, then stops the camera interval shooting; photos taken stay on the card. **Shoot Again** / **Done** after completion or stop.
- **Disconnect protection**: the camera keeps shooting independently if the phone disconnects. The app keeps the page and shows "Camera disconnected; it may still be interval shooting" instead of reporting it as stopped; reconnect to read the current state again.
- Screen-off monitoring uses a foreground notification; some camera menus/settings are locked by the camera firmware during shooting.
- The v2.2.2 electronic-shutter option is isolated from the bracketing/interval control logic: failure to restore does not change the shooting result. It is **temporary** (restored after the run), unlike the persistent switch in Parameters → Shooting Options.

---

## 8. Other Tools

### 8.1 Bulb / Long Exposure Timer

**What it's for / when to use it:** Time long exposures (Bulb or ≥1 s shutter) with a phone timer, log what you shot, and optionally let the app trigger and release the camera's Bulb exposure for you when the camera is mounted out of reach.

Entry: Tools → Shooting Aids → **Long Exposure**. Local timing works offline; camera sync and remote Bulb require a connection.

- **Camera card**: shows shooting mode, shutter speed and, while exposing, remaining seconds. **Sync camera** sets the target to the camera's remaining exposure or to a numeric shutter ≥ 1 s; a high-speed shutter shows "camera shutter is not a long exposure".
- **Duration**: presets 5 / 10 / 15 / 30 / 60 / 120 / 300 s, plus **−5 s / −1 s / +1 s / +5 s** adjustments; range 1–3600 s.
- **Timer**: countdown ring using a monotonic clock; Start timing / Stop / Reset; beep on completion; keeps screen on while running.
- **Exposure log**: each completed or manually stopped timing adds a record (time, actual duration, camera mode/shutter snapshot, whether remote Bulb was used); keeps the latest 30 on device with Clear (not recoverable).
- **Camera Bulb control** (optional, default Off): when on, the app briefly switches the camera to M + Bulb, triggers the exposure, releases the shutter when the timer ends or Stop is tapped, and restores the original shooting mode and shutter afterwards. Failures abort and attempt to restore; on disconnect ending the exposure on the camera is requested. Avoid HDR/bracketing conflicts.

### 8.2 Level

**What it's for / when to use it:** Check whether the camera is level (horizon/vertical alignment) while it is mounted on a tripod, slider or gimbal — especially when the camera screen is hard to see.

Entry: Tools → Shooting Aids → **Level**. Requires a connected camera; data comes from the **camera's level sensor**, not the phone.

- Displays **Roll**, **Pitch** and **Portrait Yaw** gauges/readings with status labels (Level, Vertical, Tilted left/right/up/down, Off level).
- Gauges are clamped to their scale (±30° pitch/yaw) while numeric readings remain true. Green alignment uses the camera's level rule; invalid values show `--` instead of a fake 0°.
- Live readings are polled (not pushed by the camera); movement depends on camera response and link latency.

### 8.3 ND Long Exposure

**What it's for / when to use it:** Calculate the correct shutter speed when using an ND filter, without guessing from filter stops — useful for long-exposure landscapes and water.

Entry: Tools → Calculators → **ND Long Exposure**. Offline.

- Inputs: base shutter speed without filter, ND filter preset (ND2, ND4, ND8, ND16, ND32, ND64, ND128, ND256, ND512, ND1000) or custom multiplier > 0, and custom ND automatically joins the calculation with its stop equivalent.
- Output: exposure with filter (`base shutter × multiplier`), Badge **Dial-ready** or **Bulb** (over 30 s warns to use Bulb), nearest standard dial speed, filter stops and formula. Invalid/overflow inputs show explicit errors.

### 8.4 Depth of Field / Hyperfocal

**What it's for / when to use it:** Estimate how much of the scene will be in focus (DOF) or find the hyperfocal distance for landscape/street shooting at a given sensor size, focal length, aperture and focus distance.

Entry: Tools → Calculators → **Depth of Field**. Offline.

- Inputs: sensor format (FX Full Frame c = 0.030 mm / DX 1.5× c = 0.020 mm), focal length 16–300 mm (slider + presets), aperture presets (1.4 / 2 / 2.8 / 4 / 5.6 / 8 / 11 / 16 / 22), focus distance 0.3–100 m (log slider + presets).
- Outputs: near limit, far limit (∞ when focus ≥ hyperfocal), total DOF, hyperfocal distance H and explanation; visual range bar. Focus distance ≤ focal length shows a hint. Thin-lens estimate; ignores focus breathing/aberrations.

### 8.5 Equivalent Focal Length / Angle of View

**What it's for / when to use it:** Compare DX/FX lenses or plan a composition by converting a physical focal length to its 35mm equivalent and seeing the resulting horizontal/vertical/diagonal field of view.

Entry: Tools → Calculators → **Focal & FOV**. Offline.

- Inputs: FX / DX format and physical focal length 8–600 mm (fine-tune slider, presets, ± buttons).
- Outputs: 35mm-equivalent focal length, horizontal / vertical / diagonal angles of view, horizontal diagram, lens class (Ultra-wide … Super tele). Geometric optics only; lens distortion/focus breathing not included; invalid focal length shows an error.

### 8.6 Storage / Battery Estimator

**What it's for / when to use it:** Before an interval shoot or long trip, estimate how many shots fit on the card and how long the battery will last; uses the camera's real free space/battery level when connected, or manual values offline.

Entry: Tools → Calculators → **Storage & Battery**. Optional camera connection.

- Camera data: when connected, reads SD free space and battery level; if unavailable/no card/locked/full it says so and lets you enter capacity manually. You can switch between **Use camera data** and **Manual input**.
- Inputs: image format raw+jpg (reference ~30 MB/shot) / raw (~24 MB/shot) / jpg (~9 MB/shot), size per shot 5–80 MB (steppers), available capacity 0–4096 GB, interval 1 s / 2 s / 5 s / 10 s / 30 s / 1 min.
- Outputs: estimated shots (binary 1 GB = 1024 MB, rounded down), shooting time = shots × interval, usage progress, battery estimate from battery percentage (~3 shots per 1%, rough) with a note if battery is the limiting factor.
- All results are offline estimates; real results vary with scene, compression, live view, playback, Wi-Fi transfer, temperature and battery age.

---

## 9. Gallery

**What it's for / when to use it:** Browse the photos on the camera card, inspect focus/exposure with the large viewer and EXIF info, and download or delete selected shots without removing the card from the camera.

Open the **Gallery** tab after connecting. The header shows **Photos** and item count; thumbnails load progressively with format badges (`JPEG` white, `NEF` amber).

- **Toolbar**: `ALL / JPG / NEF` filter (updates count for that format), **Refresh**, **Open downloads** (opens the system Download folder), **Select all / Deselect all** (applies to the current filter; unavailable during download), and a fast scrollbar for long lists.
- **Large viewer**: tap a thumbnail. Shows a quick preview first (large thumbnail / FHD preview), then loads the full-resolution preview on demand at zoom ≥ 1.5×. Pinch to zoom around the finger, drag within bounds, double-tap to reset; EXIF auto-rotation plus a manual 90° rotate button; buttons for **Photo Info (i)**, rotate and close. A loading spinner appears while loading; failure messages tell you to check the connection or that the thumbnail is shown. Thumbnail prefetch pauses while viewing.
- **Photo Info**: filename, format, size, resolution, ISO, shutter, aperture, focal length, lens, camera and capture time. For NEF files, details are parsed from the file header without downloading the whole RAW. Fields may briefly show `Loading…`/`—`; failure shows `—` and does not hang.
- **Multi-select gestures**: long-press a photo (haptic feedback) to enter selection mode; tap toggles; single-finger drag brushes selection (starting on an unselected item selects, starting on selected deselects) and auto-scrolls near the top/bottom edges; two-finger drag scrolls the grid; Select all / Deselect all works on the current filter; empty selection exits selection mode. Selected items get an amber border/check.
- **Batch download**: bottom bar shows selected count, **Download (N)** and **Delete**. Download shows a progress banner (file i/N, total %, current file bytes, **Cancel**). Files stream to the shared **Download** folder via the system media store with correct `.jpg` / `.nef` / `.heic` names and MIME types. Cancel stops the transfer and removes incomplete temp files; failed/cancelled downloads clean up automatically. Download/delete require an active connection.
- **Batch delete**: asks for confirmation ("Delete Selected Photos? N photos will be deleted from the camera. This cannot be undone."); confirming deletes from the camera card and removes items from the list immediately. Deletion is irreversible.
- RAW+JPG shots appear as separate items; use the format filter to view one format.

---

## 10. Photo Watermark

**What it's for / when to use it:** Add a clean camera/lens/exposure/capture-time watermark to finished photos for sharing, prints or archive records — entirely offline on the phone, including NEF previews, without modifying the original file.

Entry: **Watermark** tab. Runs entirely on the phone — no camera or network required. Pick a photo with **Pick a photo** (system file picker, accepts **JPG / NEF**; the original file is read via the document picker to preserve metadata). NEF renders from its embedded JPEG preview. Tap the preview or button again to change the photo.

### 10.1 Classic layout

A light watermark bar at the bottom with four-corner composition:

- Top-left: brand + model (brand deduplicated when the model already includes it)
- Bottom-left: lens (`Unknown Lens` when missing)
- Top-right: focal length / aperture / shutter / ISO
- Bottom-right: capture time
- Far right: brand logo image (can be toggled off)

### 10.2 Art layout

Blurred full-bleed background, rounded shadowed main image, and model + shooting parameters at the bottom. Adjustable controls: **Image margin** 4%–22% (default 12%) and **Background blur** 1%–15% (default 5%); preview re-renders on change.

### 10.3 Display toggles

Shared **Displayed Items** toggles (all on by default): Model, Lens, Focal Length, Aperture, Shutter, ISO, Time, and Classic-only "Brand logo on the right". Missing metadata falls back or is omitted without affecting other items.

### 10.4 Save & open folder

- **Save Image** renders and saves to the app-specific folder `Android/data/com.niconn.app/files/Watermark`; success shows the saved filename, failure shows the reason. No storage permission is required.
- **Open Save Folder** opens the system file browser at that folder (some devices restrict browsing `Android/data`; a path hint is shown if no app can open it).
- Files in this folder are removed when the app is uninstalled — copy important results elsewhere.
- The original photo is never modified or moved.

---

## 11. FAQ, Notes & User-Facing Limitations

### 11.1 Permissions & privacy

- No storage, location or contacts permissions are requested. Gallery downloads use the system media store (Download); watermark picking uses the system document picker.
- Notification permission is requested when foreground monitoring starts (screen-off guard, background keep-alive); the ongoing notification is required for those features.
- Exported logs may contain the camera IP, network name, filenames and EXIF summaries; review before sharing.
- The app is an independent third-party tool not affiliated with Nikon; see the in-app license and device-support notes.

### 11.2 Connection & pairing troubleshooting

| Symptom | Checks / actions |
| --- | --- |
| Scanning never finds the camera | Hotspot on; camera joined it; camera on pairing screen; non-Chinese SSID; hotspot device isolation off |
| Camera found but connect fails | Camera still on pairing screen; no other device using the camera; tap Retry |
| Pairing Complete but Reconnect fails | Press OK on camera, wait for "Connecting", wait 1–2 s then Reconnect; otherwise Cancel and re-pair |
| Saved camera fails to connect | Hotspot/camera address changed; remove the saved record and discover again |
| Info shows `Reading…` or `—` | Wait; insert card / take a photo for shutter count and lens; individual failures do not block shooting |
| Lens shows an old model after changing lenses | Reconnect (lens is re-read on every connection); when a lens is mounted the app no longer reuses the old photo's EXIF lens |
| Lens shows a spec like `35mm f/1.7` or "Lens not recognized" | The mounted lens is not in the built-in name table; `35mm f/1.7` / `16-50mm f/3.5-6.3` is the focal-length/aperture fallback, and "Lens not recognized" means no usable fallback spec was reported |
| Connection drops in background/lock | Keep Background Keep-alive on, allow notifications, disable battery restrictions / allow autostart; check camera sleep and hotspot timeout |

### 11.3 Parameter Settings troubleshooting & limits

| Symptom | Cause / action |
| --- | --- |
| Parameter page opens with everything greyed while disconnected | Expected since v2.2.5: the page no longer redirects to Connect; it shows the disconnected state and `Connect a camera first`. Connect a camera to read and adjust. Previous values are cleared on disconnect. |
| Many items greyed in AUTO or Scene mode | Mode lock rules: exposure, Auto ISO, shutter type, Active D-Lighting, HDR and flash items (plus Tone mode/Subject detection in Scene) are camera-controlled. Switch to P/A/S/M on the camera. |
| Item shows `Camera read-only` | The camera reports that item as not writable in the current state. Examples: Flash compensation is read-only by Z50II specification (value shown, cannot be changed from the app); Vibration reduction may be read-only with some Viltrox lenses; flash fields may be read-only without a compatible external flash. Change the camera state/menu or use the camera body. |
| Shutter type / Long exposure NR / Flicker reduction locked | Silent mode (electronic shutter) is on (`Silent mode is on`). Turn off **Shooting Options → Use Electronic Shutter** or disable silent mode on the camera. |
| Flicker reduction locked while HDR is on | HDR locks Flicker reduction while enabled (`HDR is on`); turn HDR mode off first. |
| HDR strength greyed out | HDR mode is off (`HDR is off`), or the mode is AUTO/SCN, or tone is HLG. |
| Auto ISO limit / Min. shutter greyed out | Auto ISO is off (`Auto ISO is off`) or the mode is AUTO/SCN. |
| Wide-area AF C1/C2 greyed out; AF-area mode fixed to single-point in MF | Expected MF behaviour (`Not available in MF` / `Fixed single-point in MF`). Switch to an AF focus mode. |
| Flash items greyed out | Built-in flash mode, Flash sync speed and Slow flash speed limit are locked in AUTO/Scene mode. |
| Image size greyed out | Image quality is RAW-only (`Not adjustable in RAW`); choose RAW+JPEG or JPEG. |
| Color space / Active D-Lighting / HDR / Picture Control locked with HLG | Tone mode HLG locks these (color space is BT.2100). Switch Tone mode to SDR on the camera. |
| Value snaps back after a change | The camera rejected the write; the app shows a toast for about 3 seconds and reads back the camera's real value. Check camera mode/state. |
| Some v2.2.6 options not available or read-only | Options and read-only flags come from the camera's live state and firmware. Read-only probing on Z50II V1.04 confirmed descriptors/current values/enum ranges for the 24 second/third-batch items plus Tone Mode, Auto ISO, HDR, Shutter Type and Color Space; **write** acceptance still depends on camera state/firmware and needs confirmation. |
| Electronic shutter switch disabled, subtitle `Current: --` | Camera is disconnected or its silent-mode state could not be read. Reconnect and wait for a sync cycle. |

### 11.4 Electronic shutter recovery

Electronic shutter is implemented through the camera's silent mode. It may be rejected in some shooting modes / flash-sync situations.

- **Temporary switches** (Live View per shot, Auto Bracketing, Interval Shooting): failures are logged and capture continues normally. The original state is restored after each shot, bracket run or interval run completes/stops. If the app is force-killed or the connection drops unexpectedly, the camera may remain in silent mode — check and turn it off on the camera. For in-camera interval shooting, a disconnect attempts no restore by design.
- **Persistent switch** (Parameters → Shooting Options → Use Electronic Shutter, v2.2.3+): this directly changes the camera's silent mode and is **not** restored when leaving the page or after a shoot. If the app is force-killed or the connection drops, check the camera's silent mode on the camera body. On rejection a toast appears (about 3 s) and the switch reads back the real camera state.

### 11.5 In-camera interval menu limits

The app cannot open or change the camera menu's interval, shot count, exposure smoothing, time-lapse video or other settings; it only reads the plan and starts/stops. Configure the camera menu before connecting (some menus are unavailable while the phone is connected). The camera keeps shooting if the phone disconnects; the app warns that shooting may still be in progress.

### 11.6 Picture Control limits

- Scene mode, camera read-only, HLG tone and unsupported cameras disable the card with a reason.
- Available items, order and registration names come from real-time camera queries; no guessed items are added. Query failure keeps previous data and allows Re-query.
- Fields and Auto options depend on camera capability bits; missing capability uses conservative default ranges and the camera may accept different limits.
- Flexible Color / Cloud Creative (base 0) without capability bits cannot be adjusted in the app. On Z50II, save cloud styles as Custom Picture Controls in the camera, then Re-query.
- RAW files are unaffected. Custom curve editing is not offered; existing curves are preserved.
- Native Picture Control reading/writing still requires on-device confirmation on Z50II (see Appendix D).

### 11.7 RAW / format limits

- WB bracketing requires non-RAW output; ADL bracketing requires SDR tone.
- RAW-only Image quality locks Image size; HLG tone locks Color space (BT.2100), Active D-Lighting, HDR mode/strength and Picture Control.
- Picture Control affects JPEG/HEIF output and live preview only; RAW is unaffected.
- Gallery downloads preserve the actual extension (`.jpg` / `.nef` / `.heic`); RAW+JPG appears as separate entries; NEF viewer/info/watermark use the embedded JPEG preview.
- App-controlled interval mode captures stills only and never encodes a video; clip duration/fps is an estimate.
- Auto Bracketing, interval shooting and camera capture photos stay on the camera card; download them from Gallery.

### 11.8 Other notes

- **Auto Bracketing**: native camera bracketing reads/writes still benefit from on-device confirmation; run the page in the foreground with the screen on; if restore cannot be confirmed, check the camera menu.
- **Parameter Settings**: the 8 original parameters were verified previously; the 33 new v2.2.6 settings and electronic-shutter switch have on-device read-only descriptor/value/option confirmation on Z50II V1.04, while write behavior across modes/lenses remains firmware/state dependent (Appendix D). Flash compensation is read-only by Z50II specification; VR may be read-only with some Viltrox lenses.
- **Lens detection**: lens info is re-read on every connection; if a mounted lens has no name mapping, the app shows a focal/aperture spec fallback instead of reusing an old EXIF lens.
- **Background keep-alive / screen-off guard**: both show ongoing notifications while active; OEM battery policies may still limit background life.
- **Watermark**: relies on source EXIF (third-party gallery copies/screenshots can strip it); Art layout's blurred background is CPU-rendered and may be slower on large images; output lives in the app-specific folder and is deleted on uninstall.
- **Updates**: the app only opens the release page; download/install is done in the browser. If the check fails, verify network or visit the repository releases page manually.
- **Device support**: verified on Nikon Z50II (firmware V1.04) with Xiaomi 15 (HyperOS 3); the v2.2.6 parameter probing was read-only. Other EXPEED 7 models are theoretically compatible but not individually verified.
- Requires Android 8.0 or later.

---

# Part II — Appendices (Technical Implementation & Development)

## Appendix A — Tech Stack, Architecture & Project Structure

### A.1 Tech stack

| Item | Details |
| --- | --- |
| Language / UI | Kotlin + Jetpack Compose (Material3) |
| Async / state | Kotlin Coroutines and Flow (`StateFlow` exposed from controllers/ViewModels) |
| Transport | PTP/IP over Wi-Fi — mDNS discovery (`_ptp._tcp`) and TCP port 15740 |
| Testing | JUnit4 unit tests (**549** as of v2.2.6) with a mock camera server (`protocol/MockCameraServer.kt`); JVM only, no instrumentation tests required |
| Android | minSdk 26 (Android 8.0+), targetSdk 36, compileSdk 36, JDK 17 |
| Package | `applicationId` / `namespace`: `com.niconn.app` |
| Build | Gradle Wrapper + JDK 17 |

### A.2 Layers

Code is organized under `com.niconn`:

1. **Protocol layer** (`protocol/`): PTP/IP framing, TCP reassembly, command/data/event/property-group codecs, `PtpIpSession`, dataset parsers (including numeric/INT8/string property descriptors and 4-byte extended property codes) and Nikon opcodes (`0x1014/0x1015/0x1016`, `0x943A/0x943B/0x943C`, property groups `0x943D/0x943F`).
2. **Discovery layer** (`discovery/`): mDNS/NSD camera discovery and camera info parsing.
3. **Service layer** (`service/`): `CameraService` plus controllers for camera info, device properties, Live View, gallery, interval shooting (App-controlled and camera built-in), saved camera, keep-alive, EXIF/NEF parsing and thumbnail cache.
4. **Feature / UI layer** (`app/`, `interval/`, `tools/`, `watermark/`, `update/`): Compose screens, ViewModels, feature controllers, foreground services and storage.
5. **Process-level state**: the PTP session lives at process level in `NiConnApplication`, alongside settings and saved-camera stores, so Activity recreation keeps the connection; `CameraService` exposes connection state to the UI.
6. **Data flow**: UI collects `StateFlow` from ViewModels; ViewModels call controllers (`CameraInfoController`, `DevicePropController`, `LiveViewController`, `GalleryController`, `AppIntervalController`, `IntervalShootingController`, `BracketController`, `PictureControlController`); command traffic is serialized through `PtpIpSession`. Long-running work runs on `Dispatchers.IO`/`Default` and reports progress through `StateFlow`. A separate event channel receives camera events and type-14 Pong replies; `GetEventEx` is polled where events drive progress (e.g. camera built-in interval shooting). Feature-specific parsing stays near its codec (`PtpDataCodec`, `DevicePropValueCodec`, `PictureControlCodec`, `OpenCaptureCodec`, `NikonExifReader`, `NefPreviewLocator`) so logic is testable without Android UI or hardware. Parameter rules/formatting are pure Kotlin (`ParamsRules`, `ParamsFormat`, `CameraParamsModels`), and the ViewModel (`CameraParamsViewModel`) polls 41 parameters in 8 groups plus Picture Control and `SilentMode` while serializing writes.

### A.3 Project structure

```text
app/src/main/java/com/niconn/
├── AppLog.kt             # In-memory diagnostics log (ring buffer) + logcat
├── app/                  # Connection, Live View, Gallery, Watermark entry, main shell, settings,
│                         #   BreathingDot, ViewfinderGeometry, CameraProductImages, DownloadStorage
├── discovery/            # mDNS discovery (NsdCameraDiscovery) and info parser
├── protocol/             # PTP/IP frames, commands, datasets, events, session, opcodes
├── service/              # CameraService and controllers (info, props, live view, gallery, interval,
│                         #   AppIntervalController/Plan, keep-alive, saved camera, EXIF/NEF, thumb cache)
├── interval/             # Dual-mode interval shooting UI, ViewModel, foreground service, clip estimate
├── tools/
│   ├── params/           # Parameter Settings (41 params / 8 groups; CameraParamsModels/Rules/Format/
│   │                     #   ViewModel/Screen, hub summary), PictureControl models/codec/controller/
│   │                     #   rules/format/sheet
│   ├── bracket/          # Auto Bracketing plan/controller/ViewModel/screens
│   ├── bulb/             # Bulb / long-exposure timer
│   ├── level/            # Camera level gauges
│   ├── nd/ dof/ fov/     # ND long exposure, depth of field, focal length / field of view
│   └── storage/          # Storage / battery estimator
├── watermark/            # Native Canvas watermark renderer, layout, color, EXIF, embedded JPEG, storage
├── update/               # GitHub Releases update checker
└── tools/ToolsScreen.kt  # Tools hub + summary cards
app/src/main/res/         # Chinese / English strings, themes and model artwork
app/src/test/             # JUnit4 unit tests and MockCameraServer
docs/                     # User/technical/protocol docs, releases, manual sources and assets
assets/                   # App icon and documentation images
release/                  # Prebuilt APKs (release/NiConn-v<ver>.apk)
.github/workflows/        # ci.yml and release.yml
```

---

## Appendix B — Build, Test & Release

### B.1 Local build & tests

Requirements: JDK 17+, Android SDK with compileSdk 36, and Android Studio or the Gradle wrapper.

```bash
# Unit tests + debug APK (matches CI)
./gradlew :app:testDebugUnitTest :app:assembleDebug

# Build only
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease

# Outputs
app/build/outputs/apk/debug/app-debug.apk
app/build/reports/tests/testDebugUnitTest/
```

- **Unit tests**: **549 tests** as of v2.2.6, all passing (0 failures / 0 errors / 0 skipped). Progression: 503 (v2.2.2) → 507 (v2.2.3, +4) → 508 (v2.2.4, +1) → 513 (v2.2.5, +5) → 549 (v2.2.6, +36).
- `assembleRelease` produces an **unsigned** APK unless a signing config is added. Repo release APKs and GitHub Release assets are built from the **debug** variant and are **debug-signed**.

### B.2 CI (`.github/workflows/ci.yml`)

Runs on every `push` and `pull_request`:

1. Checkout, JDK 17 (Temurin), Gradle cache.
2. `./gradlew :app:testDebugUnitTest --no-daemon`
3. `./gradlew :app:assembleDebug --no-daemon`
4. Upload the unit-test report and `app-debug.apk` artifacts.

### B.3 Release workflow (`.github/workflows/release.yml`)

Triggered by pushing a `v*` tag:

1. Run unit tests and build the debug APK as verification.
2. Prepare the release APK: if `release/NiConn-v<ver>.apk` (e.g. `release/NiConn-v2.2.6.apk`) exists it is preferred; otherwise the debug APK built by the workflow is used.
3. Asset name is always `NiConn-v<ver>.apk` (e.g. `NiConn-v2.2.6.apk`).
4. Release notes are read from `docs/releases/v<ver>.md` (e.g. `docs/releases/v2.2.6.md`).
5. Create the GitHub Release with those notes and the APK asset.

Before releasing, ensure:

- `docs/releases/v<ver>.md` exists and is complete.
- `CHANGELOG.md` has the corresponding version entry.
- If a prebuilt package should be archived in the repo, place it at `release/NiConn-v<ver>.apk`.
- Published artifacts are **debug-signed**; upgrade installs keep app data (saved cameras, settings, exposure history, gallery caches) while the signature matches. A signature mismatch requires uninstalling, which clears app data.

### B.4 Version rules

- Git tag `vX.Y.Z` corresponds to `versionName` in `app/build.gradle.kts`; bump `versionName` and `versionCode` together.
- `versionCode` must increase monotonically (v2.2.6 = **35**) so overwrite upgrades work.
- Keep the signing key consistent (currently debug signing).
- Add `docs/releases/v<ver>.md` before pushing the tag and note the source version and compatibility range in upgrade notes; history is in `CHANGELOG.md` and GitHub Releases.

### B.5 v2.2.6 release package info

| Item | Value |
| --- | --- |
| GitHub Release asset | `NiConn-v2.2.6.apk` |
| Repository package | `release/NiConn-v2.2.6.apk` |
| versionName / versionCode | `2.2.6` / `35` |
| applicationId | `com.niconn.app` |
| Signing | debug-signed |
| Build / release date | 2027-01-03 |
| File size | 21,964,876 bytes (~20.95 MiB) |
| SHA-256 | `33715df082d6317b36c6062dc88b1fc36edbb3cf9b1d869ffa03ce034e04460b` |
| Unit tests | 549 passing (0 failures / 0 errors / 0 skipped) |
| System requirement | Android 8.0+ (minSdk 26 / targetSdk 36 / compileSdk 36) |

Install command:

```bash
adb install -r NiConn-v2.2.6.apk
```

---

## Appendix C — Core Implementation

### C.1 Connection & camera info

- **Discovery**: `NsdCameraDiscovery` browses mDNS service `_ptp._tcp.local` via Android NSD. Instances are named `<model>_<serial>` (e.g. `Z50_2_8095684`) with SRV port 15740 and TXT records (`guid`, `vid`, `pid`, `apps`).
- **Session & pairing**: `PtpIpSession` opens a command channel with a type-1 Init Command Request (persisted client UUID from `ClientIdentityStore`, device name, 64 KiB buffer) and receives a type-2 ACK; a second TCP connection carries the event channel (type 3/4 Init Event). It then sends `GetDeviceInfo (0x1001)` and `OpenSession (0x1002, 2)`. First-time pairing calls `GetPtpipPairingCode (0x952B)` to display the code, then `CompletePairing (0x935A, [0x2001])`; the camera may then end the session, requiring reconnect to establish the regular session. Paired clients skip the pairing-code flow on reconnect.
- **Saved camera**: `SavedCameraStore` persists the last successfully connected instance name and host address, enabling reconnect without discovery and deletion of the record. `CameraService` owns the session and sub-controllers; disconnect/reconnect cancels old background tasks so stale reads cannot write back.
- **Camera info**: model/firmware/serial come from `GetDeviceInfo`, with model codes mapped to display names (e.g. `Z50_2 → Nikon Z50II`). Battery via `GetDevicePropValue 0x5001` (quantized 0–100 mapped to the camera's four-bar display levels). Storage via `GetVendorStorageIDs (0x9209)` (fallback `0x1004`), `GetStorageInfo (0x1005)` and `GetNumObjects (0x1006)` (JPEG/NEF/HEIF handle-count fallback). Shutter count reads the first 256 KiB of the latest JPEG/NEF (`GetPartialObjectEx 0x9431`, fallback `0x101B`) and parses Nikon MakerNote tag `0x00A7` (fallback `0x0037`). Each field degrades independently when a card is absent or a query fails; storage IDs `0` and `0x00010000` are treated as no card.
- **Lens detection (v2.2.5)**: `CameraInfoController.readLens()` reads `LensSort (0xD0E1)` and `LensID (0xD0E0)`; `mounted` is true when `LensSort != 0` (or `LensID != 0` if sort is unavailable). It is called on every new connection in `CameraService.loadCameraDetails()`. Name lookup uses `NikonNames.lensName(LensID)` (Z-mount table aligned with ExifTool's Nikon Z lens IDs plus third-party IDs). For a mounted lens whose ID is not mapped, it reads focal/aperture spec properties via `DevicePropController`: `LensFocalMin (0xD0E3)`, `LensFocalMax (0xD0E4)` (×100 mm), `LensApertureMin (0xD0E5)`, `LensApertureMax (0xD0E6)` (×100), formatted by `LensSpecFormat.format` as e.g. `35mm f/1.7` or `16-50mm f/3.5-6.3`. The displayed lens priority in `CameraService` is: camera reports no lens → none; mapped name → name; unmapped with spec → spec label; mounted but no name/spec → null ("Lens not recognized"); only if the camera did not report lens data at all (`lens == null`) does it fall back to the latest photo's EXIF `LensModel`. This prevents showing an old lens from EXIF after a lens swap. `CameraInfoController` also logs `lensId` and `mounted`. New v2.2.5 mappings include Viltrox AF 16mm F1.8 Z / 20mm F2.8 Z / 25mm F1.7 Z / 35mm F1.7 Z (IDs 2820/2822/2825/2826), Sigma 56mm F1.4 DC DN | C (53251), Tamron 35-150mm F/2-2.8 Di III VXD (57346), Tamron 28-75mm F/2.8 Di III VXD G2 (57348), NIKKOR Z DX 16-50mm f/2.8 VR (53) and NIKKOR Z DX MC 35mm f/1.7 (55).
- **Model artwork**: `CameraProductImages` maps nine EXPEED 7 models (Z9, Z8, Zf, Z6III, Z5II, Z5IIC, Z50II, Z70, ZR) to bundled transparent WebP front images; others use a generic placeholder. The connection page also offers the three-step hotspot → camera STA pairing → discover/connect guide and automatic pairing-code confirmation.

### C.2 Live View & focus

- **Frames**: `StartLiveView (0x9201)` / `EndLiveView (0x9202)` control the stream; `GetLiveViewImageEx (0x9428)` polls frames. Each LiveViewObject is a 1024-byte big-endian header plus a 640×424 JPEG (Z50II whole size 5568×3712). `Device_Busy (0x2019)` backs off and retries; `Not_LiveView (0xA00B)` triggers a restart.
- **Frame rate**: `FrameRateMode` sets the minimum start-to-start interval: Power Saver 200 ms (~5 fps), Balanced 80 ms (~12 fps), Smooth 16 ms (up to ~60 fps, limited by camera response and Wi-Fi). Communication time counts inside the interval.
- **Grid & orientation**: the rule-of-thirds grid is computed from the actually displayed frame, drawn as translucent white (`Color.White` alpha 0.35) 1.dp dividers clipped to the visible picture, and aligned for both portrait Fit and landscape rotated/cropped views (`ViewfinderGeometry`). Empty frames fall back to container thirds.
- **Tap-to-focus**: `ChangeAfArea (0x9205)` sends full-sensor coordinates derived per frame from the LiveView header whole/image sizes; `AfDrive (0x90C1)` starts focus and `DeviceReady (0x90C8)` is polled. The AF box is drawn from camera-returned whole coordinates (axes swapped when the bitmap is rotated 90° in landscape). Out-of-focus results (`0xA002`) and other transient hints auto-dismiss after ~3 s.
- **Parameter sync**: exposure tiles (aperture, shutter, ISO, exposure compensation, white balance) refresh about every 0.8 s (`PROP_SYNC_INTERVAL_MS = 800`), using camera-supported enums and writability; shutter speeds snap to standard stops. Tiles grey out when the shooting mode makes a value AUTO/read-only. Tapping a tile expands an inline wheel picker above it (no overlay, usable in landscape); drag/flick to preview and release to commit, or tap a value, then Done to close.
- **Focus mode**: `StillFocusMode (0xD061)` is read/written by the focus-mode capsule, cycling AF-S / AF-C / AF-A / MF.
- **Electronic shutter (Live View)**: each capture reads `SilentMode (0x0001D011)`, writes `1` only if not already on, and restores the original value after success, failure or cancellation. Read/write/restore failures are logged and never block capture. `SilentMode` does not change exposure settings and may affect flash behavior; the camera may reject it in some modes.

### C.3 Parameter Settings & Picture Control

#### Parameter models, polling & page state (v2.2.3–v2.2.6)

- **41 parameters / 8 groups**: `ParamKey` has 41 entries in `ParamGroup` order: `EXPOSURE` (8), `EXPOSURE_AID` (5), `COLOR` (5), `QUALITY` (5), `LENS` (4), `HDR` (2), `FOCUS` (8), `FLASH` (4). `CameraParamsScreen` renders the current-mode card, each group, the full-width Picture Control section inserted right after `COLOR` and before `QUALITY`, then `ShootingOptionsSection` after the last group (`FLASH`) and before the footnote. Group header counts come from `ParamsRules.isEditable` (`N adjustable` / `N adjustable · M locked`).
- **Mode**: `ExposureProgramMode (0x500E)` is read first; P/A/S/M/AUTO/SCN are recognized directly. For U1/U2/U3 (`0x8050`–`0x8052`), `UserMode (0xD0FC)` resolves the effective mode (0–18 → SCENE, 19 → P, 20 → S, 21 → A, 22 → M, 23 → AUTO). The mode card is display-only; the app never writes modes.
- **Polling (`CameraParamsViewModel`)**: every `POLL_MS = 800 ms`, `refreshNow()` reads the mode, every `ParamKey`, and `SilentMode` under a `Mutex`. For each key, descriptor first (`GetDevicePropDesc 0x1014` / `GetDevicePropDescEx 0x943A`), falling back to `GetDevicePropValue 0x1015` / `GetDevicePropValueEx 0x943B`; a descriptor supplies current value, `GetSet` writability, and (if FormFlag=2) enum options. If the descriptor has no enum values or is unavailable, the existing options are kept and `ParamsRules.options` supplies static fallback tables. Timeouts: 3 s per command, 5 s per refresh, 6 s per write; a 1.8 s budget for the Picture Control refresh phase keeps it from blocking the regular parameter commit. Writes are serialized via the mutex with `pendingWrites` busy tracking; on failure/timeout the ViewModel re-reads camera state and shows a 3 s toast (`ERROR_CLEAR_MS = 3000`).
- **Property protocol**:
  - Traditional 16-bit property codes (≤ `0xFFFF`): descriptor `GetDevicePropDesc (0x1014)`, read `GetDevicePropValue (0x1015)`, write `SetDevicePropValue (0x1016)` with raw `DevicePropValue` bytes (no type prefix).
  - 4-byte extended property codes (> `0xFFFF`): descriptor `GetDevicePropDescEx (0x943A)` (4-byte PropCode in descriptor), read `GetDevicePropValueEx (0x943B)`, write `SetDevicePropValueEx (0x943C)`. Used by `ToneMode 0x0001D01C`, `AFSubjectDetection 0x0001D005`, `WideAreaAFC1 0x0001D046`, `WideAreaAFC2 0x0001D047`, `SilentMode 0x0001D011`. `PtpDataCodec.parsePropDesc(data, extendedCode)` parses the 4-byte code when `extendedCode = true`.
  - String property `ImageSize (0x5003)` uses DataType `STR (0xFFFF)` through `0x1014/0x1015/0x1016`: a string value is 1 byte UTF-16 code-unit count + UTF-16LE bytes (e.g. `0a 35 00 35 00 36 00 38 00 78 00 33 00 37 00 31 00 32 00 00 00` for `5568x3712`). `DevicePropValueCodec.decodeString/encodeString`, `DevicePropController.readString/writeString` and `PtpDataCodec.parsePropDesc` support string default/current/enum entries; the ViewModel maps option indices to camera strings and writes the selected string label back.
  - `FlashCompensation (0xD124)` is DataType `INT8 (0x0001)`, 1 byte signed, unit 1/6 EV; `DevicePropValueCodec.decodeInt8` returns `data[0].toLong()`, encode writes one byte. Its descriptor range is -18..+18 and GetSet is 0 on Z50II spec (shown but not writable).
  - Other numeric types: UINT8/INT16/UINT16/INT32/UINT32 as listed below; multi-byte values are little-endian.

**New property IDs (33 new settings in v2.2.6; original 8 included for reference):**

| Group | ParamKey | Property | Type | Notes / encoding |
| --- | --- | --- | --- | --- |
| Exposure | `APERTURE` | `0x5007` | UINT16 | ×100 (e.g. 280 = f/2.8) |
| Exposure | `SHUTTER` | `0x500D` | UINT32 | ExposureTime ×10000; `0xFFFFFFFF` Bulb, `0xFFFFFFFD` Time |
| Exposure | `ISO` | `0x500F` | UINT16 | ISO value |
| Exposure | `EV` | `0x5010` | INT16 | Exposure compensation raw (333 = 1/3 EV steps) |
| Exposure | `ISO_AUTO` (new) | `0xD054` | UINT8 | 0 Off / 1 On (descriptor range 0..1) |
| Exposure | `ISO_AUTO_HIGH_LIMIT` (new) | `0xD183` | UINT32 | ISO upper limit (camera enum, e.g. 200–204800) |
| Exposure | `ISO_AUTO_MIN_SHUTTER` (new) | `0xD164` | UINT32 | IsoAutoShutterTime: high 16 bits numerator / low 16 bits denominator; `0xFFFFFFFF` Auto |
| Exposure | `SHUTTER_TYPE` (new) | `0xD20D` | UINT8 | 0 Mechanical / 1 Front-curtain / 2 Auto |
| Exposure aid | `EXPOSURE_EV_STEP` (new) | `0xD056` | UINT8 | 2 = 1/3 EV / 3 = 1/2 EV / 6 = 1 EV |
| Exposure aid | `ISO_STEP` (new) | `0xD055` | UINT8 | 2 = 1/3 EV / 6 = 1 EV |
| Exposure aid | `EXPOSURE_DELAY` (new) | `0xD06A` | UINT8 | 0 Off / 2 0.2 s / 5 0.5 s / 10 1 s / 20 2 s / 30 3 s |
| Exposure aid | `FLICKER_REDUCTION` (new) | `0xD0B7` | UINT8 | 0 Off / 1 On |
| Exposure aid | `FLICKER_FREQUENCY` (new) | `0xD034` | UINT8 | 0 50 Hz / 1 60 Hz / 0xFF Auto |
| Color & metering | `WB` | `0x5005` | UINT16 | White balance enum (Auto `0x0002` … Natural light auto `0x8016`) |
| Color & metering | `METERING` | `0x500B` | UINT16 | Center-weighted `0x0002` / Matrix `0x0003` / Spot `0x0004` / Highlight-weighted `0x8010` |
| Color & metering | `ACTIVE_D_LIGHTING` (new) | `0xD14E` | UINT16 | 0 Off / 2 Low / 3 Normal / 4 High / 5 Extra high / 0xFFFF Auto |
| Color & metering | `COLOR_SPACE` (new) | `0xD032` | UINT8 | 0 sRGB / 1 Adobe RGB / 100 BT.2100 (HLG) |
| Color & metering | `TONE_MODE` (new) | `0x0001D01C` | UINT8 (Ex) | 0 SDR / 2 HLG; 4-byte extended property |
| Quality | `IMAGE_SIZE` (new) | `0x5003` | STR (0xFFFF) | String enum, e.g. `5568x3712`, `4176x2784`, `2784x1856` |
| Quality | `COMPRESSION` (new) | `0x5004` | UINT8 | 0 JPEG Basic / 2 Normal / 4 Fine / 7 RAW / 8,10,12 RAW+JPEG |
| Quality | `RAW_COMPRESSION` (new) | `0xD016` | UINT8 | 0 Lossless compressed / 3 High efficiency★ / 4 High efficiency |
| Quality | `NOISE_REDUCTION` (new) | `0xD06B` | UINT8 | 0 Off / 1 On (long exposure NR) |
| Quality | `NOISE_REDUCTION_HI_ISO` (new) | `0xD070` | UINT16 | 0 Off / 2 Low / 3 Normal / 4 High |
| Lens correction | `VIGNETTE_CONTROL` (new) | `0xD0F7` | UINT16 | 0 Off / 2 Low / 3 Normal / 4 High |
| Lens correction | `AUTO_DISTORTION` (new) | `0xD0F8` | UINT8 | 0 Off / 1 On |
| Lens correction | `DIFFRACTION_COMPENSATION` (new) | `0xD0BA` | UINT8 | 0 Off / 1 On |
| Lens correction | `VIBRATION_REDUCTION` (new) | `0xD138` | UINT8 | 0 Off / 1 Normal / 2 Sports (depends on lens; read-only if descriptor GetSet=0) |
| HDR | `HDR_MODE` (new) | `0xD130` | UINT16 | 0 Off / 1 On (single photo) / 0x0101 On (continuous) |
| HDR | `HDR_STRENGTH` (new) | `0xD132` | UINT16 | 2 Low / 3 Normal / 4 High / 5 Extra high / 0xFFFF Auto |
| Focus | `FOCUS_MODE` | `0xD061` | UINT8 | 0 AF-S / 1 AF-C / 4 MF / 5 AF-A; cyclic capsule order 0,1,5,4 |
| Focus | `FOCUS_AREA` | `0xD05D` | UINT16 | 0x8010 single / 0x8011 auto-area / 0x8018/19 wide S/L / 0x801E/1F wide C1/C2 / 0x8017 pinpoint / dynamic S/M/L / 0x8012 3D |
| Focus | `AF_SUBJECT_DETECTION` (new) | `0x0001D005` | UINT8 (Ex) | 0 Off / 1 Auto / 2 People / 3 Animal / 4 Vehicle / 5 Birds / 6 Airplanes |
| Focus | `AF_C_PRIORITY` (new) | `0xD048` | UINT8 | 0 Release / 2 Focus+release / 3 Focus |
| Focus | `AF_S_PRIORITY` (new) | `0xD049` | UINT8 | 0 Release / 3 Focus |
| Focus | `AF_LOCK_ON` (new) | `0xD046` | UINT8 | 1 High / 2 Slightly high / 3 Normal / 4 Slightly low / 5 Low |
| Focus | `WIDE_AREA_AF_C1` (new) | `0x0001D046` | UINT16 (Ex) | High byte width, low byte height; width 1–19 step 2, height 1–11 step 2 (60 combos; e.g. 0x0F03 = 15 × 3) |
| Focus | `WIDE_AREA_AF_C2` (new) | `0x0001D047` | UINT16 (Ex) | Same encoding/ranges as C1 |
| Flash | `INTERNAL_FLASH_MODE` (new) | `0xD167` | UINT8 | 0 TTL / 1 Manual |
| Flash | `FLASH_COMPENSATION` (new) | `0xD124` | INT8 | -18..+18 in 1/6 EV; spec Get-only (read-only on Z50II) |
| Flash | `FLASH_SYNC_SPEED` (new) | `0xD074` | UINT32 | Shutter rational high16/low16; bit 31 = auto FP |
| Flash | `FLASH_SLOW_SPEED_LIMIT` (new) | `0xD075` | UINT32 | Shutter rational high16/low16 |

- **Descriptor options & fallback**: camera-supplied enum options always take precedence (`options` from descriptor when non-empty). When absent/unavailable, `ParamsRules` fallback lists are used (e.g. ISO auto limit 200–204800, min shutter rational list including Auto, HDR/Auto ISO/flash enums, Wide-area AF 60-size grid, etc.). Values with no known label are formatted as hex (`0x%04X`). `ParamsFormat` formats rational shutters (`1/250s`, `2s`), Auto ISO min shutter (`Auto` or rational), Flash sync auto FP (`1/250s (auto FP)`), Flash compensation (`+0.5 EV` in 1/6 EV units), Wide-area AF (`W × H`), string ImageSize labels, and bilingual enum labels.
- **Lock rules (`ParamsRules.lockReason`)**: evaluated in order: not connected → `CAMERA_READ_ONLY`; `item.readOnlyByCamera` (descriptor `GetSet=0`) → `CAMERA_READ_ONLY`; then per key: aperture/shutter P/A/S auto-match and AUTO/SCN locked; ISO/WB/metering/Auto ISO AUTO/SCN locked; Auto ISO high limit/min shutter locked when mode AUTO/SCN or `ISO_AUTO != 1`; shutter type AUTO/SCN or `electronicShutter == true`; Active D-Lighting/HDR mode AUTO/SCN or HLG; Color space HLG; Tone mode SCENE only; HDR strength AUTO/SCN, HLG, or HDR mode not 1/0x101; focus area MF fixed single; image size locked when compression == 7 (RAW); long exposure NR silent mode; flicker reduction silent mode or HDR on; subject detection SCENE; wide-area AF C1/C2 MF; flash mode/sync/slow limit AUTO/SCN; Bulb/Time shutter in M/S locked. HLG state is `TONE_MODE == 2` when loaded, else the Picture Control HLG flag. Focus-area options are filtered by focus mode and the current value is preserved; invalid choices fall back to a legal option.
- **Electronic shutter switch (v2.2.3/v2.2.4)**: `SilentMode (0x0001D011, UINT8)` is read every poll via `GetDevicePropValueEx (0x943B)` and stored in `ParamsUiState.electronicShutter` (`true`/`false`, `null` if unavailable). `setElectronicShutter` no-ops when disconnected or unchanged, writes `0`/`1` via `SetDevicePropValueEx (0x943C)` under the write mutex, skips redundant writes, and refreshes/readbacks; camera rejection shows the bilingual toast (English: `Set failed: the camera rejected the electronic shutter setting (possibly not allowed in this mode or with flash sync)`), keeps the real camera value and auto-clears after ~3 s. The switch is disabled when disconnected or `electronicShutter == null`. It is persistent (no restore on leaving the page); enabling silent mode triggers the lock rules above (`SHUTTER_TYPE`, `NOISE_REDUCTION`, `FLICKER_REDUCTION`). The subtitle is `ParamsFormat.shutterStateLabel`: `Current: Electronic shutter` / `Current: Mechanical shutter` / `Current: --`.
- **Disconnected behavior (v2.2.5)**: `ToolsScreen` always navigates to `ToolsRoute.PARAMS` (no redirect to Connect). `CameraParamsViewModel` is started only when connected on the HUB/PARAMS route; otherwise `stop()`/`markDisconnected()` resets state to `ParamsUiState(connected = false, busy = …)`, clearing items/mode/PC/electronic-shutter data; `refreshLocked()` with a null session also clears PC caches and marks disconnected. The page shows lock reason `Camera not connected`, mode description `Connect a camera to read the mode`, and footnote `Connect a camera first`.

#### Picture Control (retained implementation)

- **Placement & state**: the full-width Picture Control card is rendered after `ParamGroup.COLOR` and before `ParamGroup.QUALITY`. Lock priority in `PictureControlRules.lockReason`: disconnected → unsupported PTP commands → scene mode → HLG tone → camera read-only (`GetSet=0`). On successful refresh, the card shows effect level summary / Tap to adjust / Tap to switch style; lock messages use `params_pc_lock_*`.
- **Picture Control query**: opening the card/sheet immediately queries the camera and refreshes the catalog (`refreshPictureControlCatalog()`): `ActivePicCtrlItem (0xD200)` property-description enum values (supported items/order), `GetPicCtrlDataList (0x9443)`, `GetPicCtrlCapabilityList (0x9444)`, then on demand the active item's `GetPicCtrlData (0x90CC)` / `GetPicCtrlCapability (0x90CF)`. No static guessed items are added; the current item is always kept, and failed queries retain previous data for Re-query. Querying uses an independent `querying` state, does not occupy write `busy` or block regular parameter polling; style switching is disabled while querying/writing. Selecting a style writes `ActivePicCtrlItem (0xD200)` and re-queries that style's current data/defaults/capabilities. Query results update the catalog/name/capability caches; caches are cleared on session change/disconnect.
- **Picture Control data & editing**: `PictureControlCodec` supports both the 36-byte standard dataset and the 614-byte dataset with custom curve; `CustomCurveFlag` and the 578-byte curve payload are preserved verbatim (no curve editing). Field edits and Reset write through `SetPicCtrlData (0x90CD)` with the full dataset. Fields include Effect level (0–100 step 10; Auto `-128`), Quick sharp on/off and level (-2..+2 + Auto only when on), Sharpening, Mid-range sharpening, Clarity, Contrast, Brightness, Saturation, Hue (1/4-stop display; raw steps 1), monochrome Filter effects (0–4), Toning (0–9), Toning density (0–28). `PictureControlRules` filters fields by capability bits (selectable/auto); when capability is missing it uses conservative spec 9.9 fallback ranges (Sharpen −12..36, Mid-range/Clarity −20..20, Contrast −12..12, Brightness −6..6, Saturation/Hue −12..12, Toning density 0..28; monochrome brightness/saturation/hue fixed 0). Quick sharp on greys Sharpening/Mid-range sharpening/Clarity; B&W toning greys Toning density. Fast fields (auto chip/switch/enum) write immediately; sliders preview locally and commit on release; write failures re-read camera values and show a ~3 s toast. HLG tone is read via `GetDevicePropValueEx (0x943B)` / `ToneMode (0x0001D01C)` (also polled as a regular parameter now).
- **Localization rules** (`PictureControlFormat`): built-in 1–11 and Creative 101–120 names/fields always follow the app language and ignore camera `RegistrationName`. Custom 201–209 and other camera-returned items display the camera `RegistrationName` whenever non-empty (trimmed, regardless of app language); when blank, 201–209 fall back to `自定义 N` / `Custom N`, other items to `优化校准 N` / `Picture Control N`. Field labels and values follow the app language; quarter-stop values format as `+1.0`, `+0.25`, `-0.5`, etc. The v2.1.2 language-matched custom-name rule was superseded in v2.2.1 by the registration-name rule above.
- **Restrictions & edge cases**: Scene mode, read-only camera (`GetSet=0`), HLG tone, unsupported PTP commands or disconnect grey out the card with a reason. Flexible Color / Cloud Creative items (`base=0`) with no capability bits return no fields and show the Flexible Color hint + "switch styles" hint; any other item with no fields shows "This Picture Control can't be adjusted here" + switch-style hint; if the camera returns capability bits they are honored. Z50II firmware does not expose Cloud slots (301–309) over PTP, so the sheet shows a hint to save them as Custom Picture Controls in the camera's **Manage Picture Control → Save/edit** menu (e.g. C4–C9) and tap Re-query. RAW files are unaffected; Picture Control applies only to JPEG/HEIF output and live preview.

### C.4 Interval Shooting

#### App-controlled mode

- **Planning (`AppIntervalPlan` / `AppIntervalConfig`)**: default interval 5 s (options 1/2/3/5/10/15/30 s, 1/2/5/10 min), default 720 shots (presets 10…5000, range 1–99,999), 24/30/60 fps clip estimates (`shots ÷ fps`), storage estimate ~30 MB/shot. Duration/shots linkage uses rounding to the nearest shot with clamping. The estimate is planning only; the app captures stills and never encodes video.
- **Scheduling (`AppIntervalController`)**: 50 ms tick on a monotonic clock, start-to-start. Each next deadline is the actual capture start plus the interval, so communication/capture time does not accumulate drift. If a capture overruns the interval, the next shot starts immediately when due (catch-up without skipping shots or building burst debt), then re-anchors from that start. The running screen shows progress, countdown ring, elapsed/remaining time, and supports pause/resume, retry current shot, end confirmation and shoot again.
- **Pre-focus**: optional one-time pre-focus before the first shot sends `StartLiveView`, polls `DeviceReady` (up to 10 busy polls), sends `AfDrive`, then polls `DeviceReady` (up to 30 polls). Failures are logged and non-fatal.
- **Capture**: each shot sends `InitiateCaptureRecInMedia (0x9207)` with parameters `[-1, 0]` (`0xFFFFFFFF, 0`), with up to 5 `Device_Busy` retries, then polls `DeviceReady (0x90C8)` every 100 ms up to 10 s. Pause freezes countdown/elapsed time; resume shifts the deadline; retry resumes from the next shot preserving progress; errors stop to an error state. Photos stay on the camera card and are not downloaded.
- **Electronic shutter (v2.2.2, temporary)**: optional whole-run `SilentMode` handling — read before the first shot, set to `1` if needed, restore the original value in a `finally` block on completion/stop/error; no redundant write when already `1`; read/write/restore failures are only logged. This is independent of the persistent `SilentMode` switch in Parameter Settings (v2.2.3+, section C.3), which is a direct camera setting and is never restored by the parameters page.
- **Screen-off guard**: `IntervalShootingService` (foreground service, `specialUse`) with notification, `PARTIAL_WAKE_LOCK` and the process-level session keeps the plan running while locked. On disconnect the plan stops and returns to setup. Beep uses a soft notification sound; notification permission is requested on first use.

#### Camera built-in mode

- **Read-only configuration & progress**: `GetOpenCaptureInfo (0x9447, [1])` returns configured shots/total duration/estimated interval when idle and remaining shots/seconds while shooting. Menu parameters (interval, shot count, exposure smoothing, time-lapse video, etc.) cannot be opened or modified by the app; they must be configured in the camera menu first. If firmware lacks the query, progress falls back to event counting/time estimation.
- **Start / stop**: `InitiateOpenCaptureV (0x9445, [1])` starts (with busy retries, 800 ms apart, up to 4), `TerminateOpenCaptureV (0x9446)` stops (sent once), and `OpenCaptureComplete (0xC10F)` is consumed from `GetEventEx` event polling (`ObjectAdded` as fallback). Stop sends Terminate once and waits for completion or an 8 s timeout; cancel/disconnect sends no command.
- **Disconnect behavior**: `abortForDisconnect()` marks an error and cancels monitoring without sending Terminate; the UI keeps a notice that the camera may still be shooting. Reconnect allows reading the current state again.
- **Electronic shutter (v2.2.2, temporary)**: applied before start, held for the whole sequence, and restored after completion/stop/timeout/error; no redundant write when already `1`; read/write/restore failures are logged and never block starting; on disconnect no restore is attempted (the connection is gone — check silent mode on the camera). 20 new unit tests in v2.2.2 cover read/write/restore/failure paths for this and Auto Bracketing. This is separate from the persistent Parameter Settings switch (v2.2.3+, section C.3).

### C.5 Auto Bracketing

- **Native properties**: AE/WB/ADL bracketing uses `EnableBracketing (0xD0C0)`, `BracketingType (0xD078)`, AE step/pattern/next-count (`0xD0C1`–`0xD0C3`), WB step/pattern (`0xD0C4`/`0xD0C5`), ADL pattern/step (`0xD0C6`/`0xD0C7`), `SelectBracketChangeFactor (0xD079)`, `BracketingOrder (0xD07A)`, `ExposureEvStep (0xD056)`, `HdrMode (0xD130)` and `UserMode (0xD0FC)`. U1–U3 resolve the effective mode via `ExposureProgramMode (0x500E)` + `UserMode` mapping; P/A/S/M allow bracketing while AUTO/SCN or unreadable modes block it. HDR on blocks bracketing.
- **Flow (`BracketController` / `BracketPlan`)**: snapshots the original bracketing properties, writes `EnableBracketing=0`, type and type-specific parameters, then `EnableBracketing=1` with readback verification. Each frame is triggered with `InitiateCaptureRecInMedia (0x9207, [-1, 0])` (up to 5 busy retries), followed by `DeviceReady` polling every 100 ms up to 10 s. Completion, stop, cancellation or error settles the camera (`DeviceReady` up to 1.5 s) and restores the snapshot; if nothing was written yet, no restore is needed. Restore failure keeps an error state with retry/exit-anyway options. The setup page shows the resolved mode (e.g. `User Mode U1 · Aperture Priority A`), original bracketing state, HDR and EV step; the running page shows progress, exposure-sequence filmstrip and restore snapshot.
- **Constraints & estimate**: 3/5/7/9 shots for AE/WB, 2–5 for ADL; 7/9 shots disabled at ≥2.0 EV step; M-mode change factor applies only to M (including U modes mapped to M); WB bracketing requires non-RAW output and ADL requires SDR tone. Duration is estimated as `max(2, count × 2)` seconds. The running page keeps the screen on and requires the app in the foreground; sync status is a single-line `Auto sync` / `Offline` capsule (with Reading/Mode unsupported states) and uses the shared `BreathingDot` for active green states.
- **Electronic shutter (v2.2.2, temporary)**: optional `SilentMode (0x0001D011)` apply/restore around the run via `readSilentMode`/`writeSilentMode`/`restoreSilentMode`, with no redundant write when already `1`. The switch is disabled while disconnected/reading or blocked by mode/HDR. Failures are isolated: read/write/restore errors are only logged and never affect bracketing capture, original-setting restore or the final state (restore failure does not alter the bracket restore status). `BracketViewModel` tracks the option in the draft state and passes it to the controller. Separate from the persistent Parameter Settings switch (v2.2.3+, section C.3).

### C.6 Gallery & download protocol

- **Listing & thumbnails**: `GetObjectHandles (0x1007)` is queried unfiltered plus format-filtered (JPEG/NEF) to derive format badges; `ObjectInfo` fields are little-endian with a 52-byte fixed area. Thumbnails come from memory → disk cache (`cacheDir/camera-thumbs/<camera>`, keyed by handle) → `GetThumb`. If a refresh sees cached handles disappear (deletion can shift handles), the cache is invalidated. Failed loads are blacklisted until refresh; concurrent identical requests are de-duplicated.
- **Viewer tiers**: grid thumbnail → `GetLargeThumb (0x90C4)` transitional image → `GetFhdPicture (0x920F)` (up to 1920×1080 JPEG, cached in `camera-fhd-v1`) → when zoomed ≥1.5×, the full-resolution embedded preview loads on demand. For NEF, `NefPreviewLocator` parses the TIFF IFD and `GetPartialObjectEx (0x9431)` reads only the embedded JPEG range; if locating fails, the object streams to a temp file. Results are cached in `camera-full-v2`. EXIF auto-rotation, pinch zoom anchored at the finger, bounded pan and double-tap reset are applied; thumbnail prefetch pauses while viewing.
- **Photo info**: EXIF fields come from JPEG/NEF header parsing (first ~256 KiB via `GetPartialObjectEx`, fallback `GetPartialObject`), cached per handle, including ISO, shutter, aperture, focal length, lens, camera and capture time without downloading the full RAW.
- **Multi-select & batch actions**: long-press enters selection mode with haptic feedback; single-finger drag brushes selection or erasure (starting on an unselected item selects, starting on a selected item deselects); two-finger drag scrolls; Select all/Deselect all applies to the current filter; dragging to top/bottom edges auto-scrolls. Batch download and delete (`DeleteObject 0x100B`) require an active connection; deletion asks for confirmation and removes items locally.
- **Download**: objects ≥8 MiB prefer `GetPartialObjectHighSpeed (0x9400)` after `ChangeApplicationMode (0x9435)` ON, streaming sequential 4 MiB chunks to disk, terminating on cancel, then leaving application mode; unsupported or failed transfers fall back to streamed `GetObject (0x1009)`. Progress covers completed files plus current bytes and is cancellable. Files are saved to the shared Download folder (`MediaStore.Downloads`) with JPG/NEF/HEIC names and MIME types. Temp files from failed, cancelled or preview downloads are deleted automatically.

### C.7 Watermark

- **Layouts**: Classic uses a bottom bar with four-corner composition (deduplicated brand + model, lens with `Unknown Lens` fallback, focal length/aperture/shutter/ISO, capture time, brand logo on the right). Artistic uses a blurred background, rounded shadowed main image and camera/shooting parameters at the bottom. Each element can be toggled independently and is shared by both layouts.
- **Rendering**: independently rewritten in native Kotlin + Android `Canvas` (`WatermarkRenderer`, `WatermarkLayout`, `WatermarkLogo`, `WatermarkColor`), inspired by photix-mark-web without importing upstream source code, templates or runtime dependencies and without a WebView. Geometry, rounding rules and processing order match upstream for consistent output. Brand logos come from photix-mark-web's `public/logos/`.
- **Input & output**: the picker accepts JPG/NEF via SAF (`ACTION_OPEN_DOCUMENT`) to preserve EXIF; `BitmapFactory` cannot decode NEF, so `EmbeddedJpeg` extracts the largest embedded JPEG preview and decodes that. EXIF is parsed from the file or embedded preview (`WatermarkExif`), with brand deduplication and `Unknown Lens` fallback. Results are saved to `Android/data/com.niconn.app/files/Watermark` with a one-tap open-folder shortcut (`WatermarkStorage`); no storage permission is required.

### C.8 Other tools

- **ND Long Exposure** (`NdCalculator`): new shutter = base shutter × 2^stops = base shutter × ND multiplier; stops = log₂(multiplier); nearest dial speed, Bulb warning >30 s.
- **Depth of Field / Hyperfocal** (`DofCalculator`): H = f²/(N×c)+f; near = s(H−f)/(H+s−2f); far = s(H−f)/(H−s) (∞ when s≥H); FX c=0.030 mm, DX c=0.020 mm.
- **Equivalent Focal Length / FOV** (`FovCalculator`): equivalent = focal × crop (DX 1.5×); FOV = 2×atan(sensor/(2×focal)); FX 36×24 mm, DX 23.5×15.7 mm; horizontal/vertical/diagonal.
- **Storage & Battery Estimator** (`StorageEstimator`): uses binary units (1 GB = 1024 MB), shots = floor(free capacity / size per shot), duration = shots × interval, battery ~3 shots per 1%; optional camera SD free space and battery level; all offline estimates.
- **Bulb / Long Exposure Timer** (`BulbCameraController`, `BulbRecord`, `BulbTimerViewModel`): reads camera mode/shutter/`RemainingExposureTime (0xD0BE)`; presets/custom duration 1–3600 s; monotonic 50 ms countdown with beep; latest 30 records persisted; optional remote Bulb saves original `EXPOSURE_MODE`/`SHUTTER`/`SHUTTER_SPEED`, writes M + Bulb, triggers `InitiateCaptureRecInMedia (0x9207)`, waits for `Bulb_Release_Busy (0xA200)`, sends `TerminateCapture (0x920C)` at end/stop, and restores in order shutter → shutter speed → exposure mode; failures abort and attempt restore.
- **Level** (`LevelAngles`, `LevelViewModel`): reads camera roll `AngleLevel (0xD067)`, pitch `AngleLevelPitching (0xD07D)`, portrait yaw `AngleLevelYawing (0xD07E)`. Values are 16.16 signed fixed point (`raw / 65536.0`); `0xFFFFFFFF` is invalid (`--`); roll normalized to (−180, 180]; pitch/yaw folded around 180°; alignment rule adds +0.5 and truncates to check 0/90/180 multiples. Prefers property group `RegisterDevicePropGroup (0x943D)` + `GetDevicePropValueList (0x943F)` at ~60 Hz (16 ms) with ~40 ms smoothing, falling back to individual reads.

### C.9 Settings, keep-alive, diagnostics & updates

- **Preferences**: `AppSettingsStore` persists theme (System/Light/Dark, default Dark, applied immediately), in-app language (System/中文/English via `AppCompatDelegate.setApplicationLocales`), Live View frame rate (default Smooth), default landscape (default off), keep screen on (default on), gallery columns (default 3) and background keep-alive (default on) in `SharedPreferences`.
- **Background keep-alive**: when enabled and connected, `ConnectionKeepAliveService` runs as a `specialUse` foreground service with an ongoing notification, `PARTIAL_WAKE_LOCK` and `WIFI_MODE_FULL_HIGH_PERF` Wi-Fi lock. `PtpIpSession` sends a PTP/IP type-13 Ping on the event channel and expects a type-14 Pong every 10 s; event-channel errors/heartbeat loss mark the connection lost and notify the UI. The process-level session keeps the connection across Activity recreation.
- **Diagnostics**: `AppLog` keeps a 2000-entry in-memory ring buffer with millisecond timestamps/module tags and mirrors to Logcat (`NiConn`). Settings can export logs as a text file under `cacheDir/logs` (shared via `FileProvider`) or clear them.
- **Updates**: `UpdateChecker` reads GitHub Release web endpoints of `https://github.com/Debugzzz/NiConn` — primarily `/releases/latest` (following the redirect to `/releases/tag/<tag>`), falling back to `/tags.atom` (using the entry link/id, not the title, because annotated tags put a description there). This avoids the unauthenticated GitHub API limit (60 requests/hour per IP). Versions are compared semantically with `BuildConfig.VERSION_NAME`; the dialog links to the release page (no in-app APK download).

---

## Appendix D — Unit Test Coverage & On-Device Verification

### D.1 Suite

- **549 JUnit4 unit tests** as of v2.2.6, all passing (0 failures / 0 errors / 0 skipped). Progression: v2.2.2 = 503; v2.2.3 = 507 (+4 electronic-shutter extended-property tests); v2.2.4 = 508 (+1 shutter-state label test); v2.2.5 = 513 (+5 lens detection/spec fallback/reload tests); v2.2.6 = **549** (+36 new-parameter tests covering descriptors/string/INT8/Ex properties, camera options, lock rules and formatting).
- Tests run on the JVM against `MockCameraServer` (`protocol/MockCameraServer.kt`) and codec/EXIF fixtures; no physical camera or Android instrumentation is required.
- Commands: `./gradlew :app:testDebugUnitTest`; report under `app/build/reports/tests/testDebugUnitTest/`.

### D.2 Coverage areas

| Area | Representative tests / coverage |
| --- | --- |
| Protocol | PTP/IP frames, TCP reassembly, command/data/property-group/DevicePropValue codecs (including INT8, counted UTF-16LE string properties, 4-byte extended property descriptors/values via `0x943A`–`0x943C`), `PtpIpSession` against `MockCameraServer`, heartbeat, OpenCapture parsing |
| Discovery & connection | Info parsing, product image mapping, connection ViewModel, camera info controller (battery/storage/lens), Nikon names & third-party Z-lens mappings, lens spec fallback (`35mm f/1.7`, `16-50mm f/3.5-6.3`), each-connection lens reload and no stale-EXIF fallback, shutter formatting |
| Live View & gallery | Live View controller, focus mode, viewfinder geometry, zoom math, gallery controller/performance, thumbnail cache, NEF preview locator, EXIF parser, gallery drag-select |
| Parameters & Picture Control | 41-parameter rules/format/ViewModel (busy concurrency/timeout regression), camera descriptor options vs static fallback, all new lock/link rules (Auto ISO/HDR/silent mode/HLG/RAW/MF/mode), extended-property and string writes, `SilentMode` read/write/rejection/read-failure, disconnected state/cache clear, Picture Control codec/controller/rules/format/ViewModel, flexible-color/cloud hints, registration-name/localization rules, capability filtering |
| Interval shooting | App interval plan/controller (scheduling, pause/retry, busy/error), camera built-in interval controller (read/start/stop/events/8 s timeout/disconnect/electronic shutter), interval format |
| Auto Bracketing | Plan rules (U-mode resolution, shot/step constraints), controller snapshot/apply/capture/restore, electronic-shutter read/write/restore/failure isolation, ViewModel |
| Other tools | ND/DOF/FOV/storage calculators, Bulb controller/format/record, level angles, watermark renderer/layout/logo/color/EXIF/embedded JPEG/storage, update checker, diagnostics log, smoke tests |

### D.3 On-device verification status (Nikon Z50II firmware V1.04 + Xiaomi 15, HyperOS 3)

**Verified on device:**

- Discovery/pairing/session, saved-camera reconnect, camera info fields (model/firmware/lens/shutter count/battery/storage), model artwork.
- Live View, three frame-rate modes, grid geometry (portrait/landscape), tap-to-focus/AF box, focus-mode capsule (AF-S/AF-C/AF-A/MF), electronic shutter capture, five-parameter inline wheels, landscape layout and English layout fixes, transient hint auto-dismiss (~3 s).
- Parameter Settings: read-only current mode (including U1–U3 resolution), the original 8-parameter sync, lock rules/grey-out explanations, bottom picker, "tap to adjust" responsiveness/concurrency fix, write failure/timeout readback.
- **v2.2.6 read-only parameter probing (2027-01-03, Z50II V1.04, Viltrox AF 35mm F1.7 Z):** confirmed descriptors (`GetDevicePropDesc` / `GetDevicePropDescEx`), current values and enum/range options for all 24 second/third-batch properties (image size/quality, RAW compression, long exposure/High ISO NR, vignette/auto distortion/diffraction/VR, EV/ISO step, exposure delay, flicker reduction/frequency, subject detection, AF-C/AF-S priority, focus lock-on, wide-area AF C1/C2, flash mode/flash compensation/flash sync/slow flash limit) plus Tone Mode, Auto ISO (control/limit/min shutter), Active D-Lighting, HDR mode/strength, Shutter Type, Color Space and SilentMode. **No Set/Reset/Change/Save commands were sent**, so these results verify only read/parse/options; write behavior is still pending.
- Picture Control real-device feedback fixes: point-open live query for available items/order, registered custom names, style switch data refresh, and Chinese/English name display fixes. Full native read/write/switch/fine-tune/reset and capability handling still need dedicated device confirmation.
- App-controlled interval shooting (plan, countdown, pre-focus, pause/resume, retry, disconnect stop, screen-off guard) and camera built-in interval shooting (`InitiateOpenCaptureV` / `TerminateOpenCaptureV` / `GetOpenCaptureInfo` / `OpenCaptureComplete`), including progress/remaining time and disconnect notice.
- Gallery thumbnails, large view, download/delete, multi-select gestures, NEF photo info/EXIF; watermark Classic/Art rendering and save; ND/DOF/FOV/storage/bulb/level screens; diagnostics/export; update check.

**Pending / partial on-device confirmation (implemented to Z50II spec, covered by unit tests):**

- Parameters added in v2.2.6: **write** acceptance for all 33 new settings across camera modes/lenses/firmware states, plus final UI confirmation of the new group layout, picker interactions and lock reasons (read-only descriptor/value/options are confirmed on device; writes still depend on camera state/firmware).
- Parameter Settings electronic shutter switch (v2.2.3/v2.2.4): actual silent-mode write/readback, persistence after leaving the page, camera rejection toast, `Current: Electronic shutter` / `Current: Mechanical shutter` live update, and recovery after force-kill/disconnect — `SilentMode` read is confirmed, but no Set was issued during read-only probing.
- v2.2.5 Parameter Settings disconnected entry and cache clearing (covered by unit tests) and connection-page lens detection UI (each-connection reload, no stale EXIF fallback, focal/aperture fallback, third-party names) — mappings/fallback logic covered by unit tests; read-only probing observed LensID 2826 (Viltrox AF 35mm F1.7 Z).
- Auto Bracketing native property read/write, per-frame triggering, snapshot restore and failure/retry states.
- Picture Control native commands (query/switch/edit/reset), capability-bit handling, Flexible Color/Cloud Creative hints, cloud-slot save-and-requery workflow.
- Electronic shutter `SilentMode (0x0001D011)` read/write/restore for Auto Bracketing and camera built-in interval shooting (v2.2.2), including rejection and abnormal-exit recovery. `SilentMode` is implemented per Z50II spec and verified by unit tests; actual camera behavior and abnormal recovery still require real-device confirmation.
- Camera built-in interval shooting can only be read/started/stopped; menu parameters cannot be modified. Some camera states may reject start (HDR, bracketing, Bulb, lens retraction, etc.) — inspect displayed errors.
- Level property-group polling and Bulb remote control depend on camera responses; check the camera state on errors. Other EXPEED 7 models are theoretically compatible but not individually verified.

**Simulation boundaries:**

- Unit tests validate logic, framing, state transitions and failure handling; they do not replace hardware verification of camera firmware behavior, real PTP command acceptance or Wi-Fi link quality.
- Keep-alive heartbeat is tested with a mock session; real-world long-term background survival depends on OEM battery policies and notification permissions.
- Parameter options come from camera descriptors where available; static fallback lists (used when a descriptor returns no enum/range list or is unavailable) may differ from a particular camera/firmware's accepted values. New-property writes remain dependent on live camera mode/state (e.g. Flash compensation is read-only by Z50II spec; VR may be read-only on some Viltrox lenses).
- Auto Bracketing and Picture Control UI duration estimates/ranges are planning/fallback values; actual camera acceptance and timing may differ.
- New features should add mock-camera tests for success, rejection, busy/retry, disconnect and restore paths, and be checked on a real camera before release notes claim device verification.
