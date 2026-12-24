# PrismForge

A 100% offline, privacy-first Android photo enhancement app designed to deliver punchy, non-destructive editing—without cloud uploads, telemetry, or content filters.

Built for local execution on modern Android hardware (target: Pixel 10 Pro Fold / Tensor G5).

## Core Architecture
* **UI:** Kotlin + Jetpack Compose (Material 3, Obsidian Dark `#0D0E12`, `#171921` cards, `#14161F` sheets, `#7C3AED` accents), with adaptive two-pane unfolded foldable layout (`WindowSizeClass`).
* **Image Pipeline:**
  1. **Color & Dynamic Range:** Pure-Kotlin `CIELAB` (`LAB`) adaptive contrast (restrained CLAHE on `L*` with black-point anchor and S-curve) + optional **Zero-DCE** (`zero_dce.tflite`) via [LiteRT](https://ai.google.dev/edge/litert) (`CompiledModel` GPU with CPU `Interpreter` fallback).
  2. **Denoise & Detail:** Optional **NAFNet** / **SwinIR** denoise and **Real-ESRGAN** / **Swin2SR** 2x/4x super-resolution via [ONNX Runtime](https://onnxruntime.ai/) with memory-safe `512×512` overlapping tiling (and automatic pure-Kotlin bilateral / unsharp-mask fallbacks).
  3. **Skin-Safe Grading & Effects:** Controlled `A`/`B` channel warmth and vibrance, working `Sharpen`, deterministic luminance `Film Grain`, and vignette.
  4. **Stage Isolation (A/B Bypass):** Toggle between `Full Pipeline` and `Raw Sliders Only` directly inside Auto Enhance to isolate CIELAB/Zero-DCE/NAFNet effects.
* **Embedded Prompt Brain (Zero External Servers):** Powered by Google's **LiteRT-LM Kotlin API** (`litertlm-android:0.20.1`) running `.litertlm` models strictly on-device on a dedicated single-thread executor (GPU with CPU fallback). Includes instant text-only `LocalPromptHeuristics` fallback before a model is downloaded, plus restrained text-only few-shot JSON examples (image bytes are never sent to the LLM).
* **Deterministic Recipes & 3D LUTs (`.cube`):** Save and reuse `EditParams` recipes with before/after thumbnails in app-private `filesDir/recipes/`, and import desktop `.cube` 3D LUTs with trilinear interpolation and `0..100%` intensity blending—zero LLM involvement.
* **AI Model Library:** Built-in Hugging Face Hub browser in Settings with format filter chips (`All`, `LLM (.litertlm)`, `ONNX`, `TFLite`), ungated ready-to-download presets (**Qwen3 0.6B INT4**, **Qwen2.5 1.5B Instruct Q8**, **Zero-DCE**, **NAFNet**, **Real-ESRGAN**, **SwinIR**, **Swin2SR**), SHA-256 verification, and inline progress tracking.

## Privacy Guarantees
* **Zero cloud photo processing:** All pixel tensors, recipes, LUTs, edit history (`filesDir/history/`), and embedded LLM inference stay strictly on-device.
* **Strict network policy:** `network_security_config.xml` sets `cleartextTrafficPermitted="false"` globally (no loopback HTTP server required). External HTTPS is used *only* when the user explicitly taps **Verify Token**, **Browse HF**, or **Download** in Settings, restricted to Hugging Face allowlisted hosts.
* **Encrypted BYOK token storage:** Optional Hugging Face access tokens (only needed for gated repos) are encrypted at rest via Android Keystore (`AES/GCM/NoPadding`).
* **EXIF stripping by default:** GPS, camera serial numbers, and timestamps are stripped automatically on JPEG/WebP export (toggleable in Export).
* **`allowBackup="false"`:** App-private models, recipes, history, and keys are never backed up to the cloud.

## Build & Verify
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```
* Native runtimes are 16 KB ELF page-aligned (`onnxruntime-android:1.22.0`, `litert:2.4.1`, `litertlm-android:0.20.1`).
