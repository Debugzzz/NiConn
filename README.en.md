<p align="center">
  <img src="assets/icon.png" width="128" alt="NiConn" />
</p>

<h1 align="center">NiConn</h1>

<p align="center"><strong>Wireless control for Nikon cameras · Connect / Live View / Shooting / Tools / Gallery / Watermark</strong></p>

<p align="center">
  <a href="https://github.com/Debugzzz/NiConn/releases"><img src="https://img.shields.io/github/v/release/Debugzzz/NiConn?display_name=tag&sort=semver" alt="Release" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20NC%201.0.0%20%2B%20Anthropic%20Exclusion-blue" alt="License" /></a>
</p>

<p align="center"><a href="README.md">中文</a> | <strong>English</strong></p>

<p align="center">
  📖 <a href="docs/USER_MANUAL.md">NiConn User Manual (Chinese, illustrated)</a> · <a href="docs/NiConn_User_Manual_v2.2.6.pdf">Download PDF</a>
</p>

---

**NiConn** is an Android wireless control app for Nikon cameras. It brings live view, parameter controls, interval shooting, auto bracketing, photography tools, gallery management and photo watermarks together in one workflow.

> Current release: **v2.2.6**. NiConn is an independent third-party tool, not affiliated with or endorsed by Nikon Corporation.

## 🎬 Intro Video

https://github.com/user-attachments/assets/1205307a-0a52-43c4-bb64-d446d7152490

## Features

### Connection & Camera Info

- Discover and connect to a camera; saved cameras reconnect quickly without discovery
- Read model, firmware, lens, shutter count, battery, photo count and storage usage
- Built-in official artwork for nine EXPEED 7 camera models, with a generic fallback

### Live View

- Portrait / landscape live view with three frame-rate modes and a composition grid
- Tap-to-focus and AF-S / AF-C / AF-A / MF focus modes
- Aperture, shutter speed, ISO, exposure compensation and white balance synced with the camera
- Electronic shutter capture

### Interval Shooting

- **App-controlled**: interval, shots or duration, fps and estimated clip length; pause / resume, autofocus on the first shot and electronic shutter
- **Camera built-in**: read the configured plan, start / stop from the app, live progress, disconnect protection and electronic shutter

### Parameter Settings

- Current shooting mode shown read-only
- 41 camera parameters (exposure, Auto ISO, white balance, metering, focus, HDR, tone mode, color space, image quality, lens correction, exposure aids, flash and more) synced automatically; choices come from live camera descriptors and locked items are greyed out with a reason
- Picture Control selection, fine-tuning and reset to defaults
- Shooting Options → Use Electronic Shutter (toggles camera silent mode directly; shows a notice if rejected)

### Auto Bracketing

- Native AE, WB and Active D-Lighting bracketing
- Adjustable shots, step, order and M-mode variable
- Live progress and automatic restore of the camera's original settings; electronic shutter

### Tools

- ND long exposure, depth of field / hyperfocal and equivalent focal length / field of view calculators
- Storage and battery estimator, bulb / long-exposure timer and level

### Gallery

- Thumbnail grid with JPG / NEF filters
- Full-screen viewer with zoom and EXIF details
- Swipe multi-select plus batch download and delete

### Photo Watermark

- Classic and Artistic layouts
- Per-item toggles for model, lens, exposure details, capture time and more
- Supports JPG and NEF photos

### Settings & Updates

- Theme, in-app language, live-view frame rate and background keep-alive
- Diagnostics log export / clear and check for updates

## Download & Docs

- Latest APK: [Releases](https://github.com/Debugzzz/NiConn/releases)
- Changelog: [CHANGELOG.md](CHANGELOG.md)
- User manual: [illustrated Chinese](docs/USER_MANUAL.md) · [PDF](docs/NiConn_User_Manual_v2.2.6.pdf)
- Technical manual: [usage guide + implementation & build appendices](docs/TECHNICAL_MANUAL.en.md)
- Requires Android 8.0+; verified on Nikon Z50II (firmware V1.04)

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
