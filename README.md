# PrismForge

[![Android](https://img.shields.io/badge/Platform-Android%209%2B%20(API%2028%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-JVM%2017-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20M3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Offline First](https://img.shields.io/badge/Processing-100%25%20Offline-7C3AED)](#privacy--security)
[![Release](https://img.shields.io/github/v/release/defiqantcoder/PrismForge?include_prereleases&label=Release)](https://github.com/defiqantcoder/PrismForge/releases)

A 100% offline, privacy-first Android photo enhancement app designed to deliver punchy, non-destructive editing—without cloud uploads, telemetry, or content filters.

Built for local execution on modern Android hardware (target: Pixel 10 Pro Fold / Tensor G5).

---

## Table of Contents

- [Features](#features)
- [Architecture](#architecture)
- [Privacy & Security](#privacy--security)
- [Tech Stack](#tech-stack)
- [Getting Started](#getting-started)
  - [Prerequisites](#prerequisites)
  - [Build & Test](#build--test)
  - [Release Build](#release-build)
- [Optional On-Device Models](#optional-on-device-models)
- [Installation](#installation)
- [Contributing](#contributing)

---

## Features

- **Non-Destructive Photo Editing:** Real-time before/after split comparison, live RGB/luminance histogram, undo/redo stack, and persistent edit snapshots (`filesDir/history/`).
- **Auto Enhance (75% Startup Default):** Launches with the Auto Enhance slider calibrated at **75%** for an immediate balanced baseline, with quick toggles for Shadow Recovery, Dehaze, Color Pop, and Denoise.
- **Batch Edit & Export:** Select multiple photos from the gallery picker (`PickMultipleVisualMedia`) and apply **Auto Enhance** (default 75%), **Current Edits**, or a **Saved Recipe** (including `.cube` LUTs). Processes sequentially with memory-safe bitmap recycling, live progress, cancellation, format/quality controls, and EXIF stripping.
- **Adaptive Foldable UI:** Obsidian Dark Material 3 theme (`#0D0E12` background, `#171921` cards, `#14161F` sheets, `#7C3AED` accents) with an expanded two-pane workspace powered by `WindowSizeClass`.
- **Stage Isolation (A/B Bypass):** Switch between `Raw Sliders Only` (ColorMatrix) and `Full Pipeline` (CIELAB / Zero-DCE / NAFNet) directly inside Auto Enhance.
- **Deterministic Recipes & 3D `.cube` LUTs:** Save and reuse `EditParams` presets with before/after thumbnails (`filesDir/recipes/`), and import desktop `.cube` 3D LUTs with trilinear interpolation and `0–100%` intensity blending.
- **Built-In AI Prompt Assistant (Offline):** Powered by Google's **LiteRT-LM Kotlin API** (`litertlm-android:0.20.1`) running `.litertlm` models strictly on-device, with an instant text-only heuristic fallback when no model is installed.
- **Memory-Safe Tiled Upscaling:** Optional 2x/4x super-resolution via ONNX Runtime using `512×512` overlapping tiles, with automatic pure-Kotlin unsharp-mask fallback.
- **AI Model Library:** Built-in Hugging Face Hub browser in Settings with format filters (`All`, `LLM (.litertlm)`, `ONNX`, `TFLite`), SHA-256 verification, and inline download progress.

---

## Architecture

1. **Color & Dynamic Range:** Pure-Kotlin `CIELAB` (`LAB`) adaptive contrast (restrained CLAHE on `L*` with black-point anchor and S-curve) + optional **Zero-DCE** (`zero_dce.tflite`) via [LiteRT](https://ai.google.dev/edge/litert) (`CompiledModel` GPU with CPU fallback).
2. **Denoise & Detail:** Optional **NAFNet** / **SwinIR** denoise and **Real-ESRGAN** / **Swin2SR** 2x/4x super-resolution via [ONNX Runtime](https://onnxruntime.ai/) with `512×512` overlapping tiling.
3. **Skin-Safe Grading & Effects:** Controlled `A`/`B` channel warmth and vibrance, sharpen, deterministic luminance film grain, and vignette.
4. **Embedded Prompt Brain:** Single-thread LiteRT-LM executor (GPU with CPU fallback). Only text prompts are sent to the local LLM—image bytes never leave the pipeline.

---

## Privacy & Security

- **Zero cloud photo processing:** All pixel tensors, recipes, LUTs, edit history, and LLM inference stay strictly on-device.
- **Strict network policy:** `network_security_config.xml` sets `cleartextTrafficPermitted="false"` globally. External HTTPS is used *only* when you explicitly tap **Verify Token**, **Browse HF**, or **Download** in Settings, restricted to Hugging Face allowlisted hosts.
- **Encrypted BYOK token storage:** Optional Hugging Face access tokens (only needed for gated repos) are encrypted at rest via Android Keystore (`AES/GCM/NoPadding`).
- **EXIF stripping by default:** GPS, camera serial numbers, and timestamps are stripped automatically on JPEG/WebP export (configurable in Export and Batch Edit).
- **`allowBackup="false"`:** App-private models, recipes, history, and keys are never backed up to the cloud.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin (JVM 17) |
| UI | Jetpack Compose, Material 3, Navigation Compose, WindowSizeClass |
| State & Storage | ViewModel, StateFlow, Jetpack DataStore Preferences |
| Imaging | Android `ImageDecoder`, `ExifInterface`, Coil, Pure-Kotlin CIELAB / CLAHE / `.cube` LUT |
| ML Runtimes | ONNX Runtime Android (`1.22.0`), LiteRT (`2.4.1`), LiteRT-LM (`0.20.1`) |
| Networking | OkHttp (opt-in Hugging Face model downloads only) |

Native runtimes are **16 KB ELF page-aligned**.

---

## Getting Started

### Prerequisites

- **Android Studio** (with bundled JDK 17+)
- **Android SDK** (`minSdk = 28`, `targetSdk = 35`)

### Build & Test

**Windows (PowerShell):**
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

**macOS / Linux:**
```bash
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

### Release Build

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleRelease --no-daemon
```

Outputs are generated under `app/build/outputs/apk/release/`.

To produce a signed release locally or in CI, provide:
- `KEYSTORE_PATH`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

---

## Optional On-Device Models

No models are required to use PrismForge. From **Settings → AI Model Library**, you can optionally download ungated models directly from Hugging Face:

- **Prompt LLM (`.litertlm`):** Qwen3 0.6B INT4, Qwen2.5 1.5B Instruct Q8
- **Low-Light Enhancement (`.tflite`):** Zero-DCE
- **Denoise / Super-Resolution (`.onnx`):** NAFNet, SwinIR, Real-ESRGAN, Swin2SR

---

## Installation

1. Download the latest APK from the [Releases](https://github.com/defiqantcoder/PrismForge/releases) page.
2. Enable **Install from unknown sources** for your browser or file manager if prompted.
3. Open the downloaded `.apk` on your Android 9+ device to install.

---

## Contributing

Contributions are welcome! Please open an issue to discuss major changes before submitting a pull request, and ensure unit tests and debug compilation pass:

```bash
./gradlew testDebugUnitTest compileDebugKotlin --no-daemon
```
