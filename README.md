# PrismForge

A 100% offline, privacy-first Android photo enhancement app designed to replicate Google Photos' auto-enhance pipeline—without cloud uploads, telemetry, or arbitrary safety filters.

Built for local execution on modern Android hardware (target: Pixel 10 Pro Fold / Tensor G5).

## Core Architecture
* **UI:** Kotlin + Jetpack Compose (Material 3, Obsidian Dark `#0D0E12` with `#7C3AED` accents)
* **Image Pipeline:**
  1. **Color & Dynamic Range:** OpenCV `CIELAB` (`LAB`) adaptive contrast (CLAHE on `L` channel) + Zero-DCE / MIRNet via [ONNX Runtime](https://onnxruntime.ai/) or [LiteRT](https://ai.google.dev/edge/litert)
  2. **Denoise & Detail:** NAFNet / Real-ESRGAN Fast (ONNX/LiteRT) with tiling to prevent GPU OOM crashes
  3. **Skin-Safe Grading:** Controlled `A`/`B` channel warmth and vibrance without over-saturating skin tones
* **Optional Prompt Brain:** Connects to [PocketPal AI](https://github.com/a-ghorbani/pocketpal-ai) local OpenAI-compatible HTTP server (`http://127.0.0.1:8080/v1`) running an uncensored GGUF model (e.g., Dolphin Llama 3.2 3B / Qwen 2.5 3B) to translate plain-language prompts into JSON slider adjustments.

## Privacy Guarantees
* Zero cloud API calls (`INTERNET` permission restricted to loopback `127.0.0.1` only for PocketPal).
* Automatic EXIF stripping (GPS, camera serial, timestamps) enabled by default on export.
* All raw pixel tensors processed strictly in on-device RAM/NPU/GPU.