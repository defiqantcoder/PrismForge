# PrismForge Architecture & Pipeline

## 1. Non-Destructive Edit State
Every edit is stored as an immutable `EditParams` data class rather than mutating the original bitmap:
* `exposure` (`-2.0f` to `+2.0f` EV)
* `highlights` (`-100` to `+100`)
* `shadows` (`-100` to `+100`)
* `contrast` (`-100` to `+100`)
* `clarity` (`-100` to `+100`)
* `warmth` (`-100` to `+100`)
* `dehaze` (`0` to `100`)
* `denoise` (`0` to `100`)
* `enhancementStrength` (`0` to `100`)

## 2. Google Photos-Style Auto-Enhance Pipeline
When **Auto Enhance** is tapped:
1. **Convert RGB -> CIELAB (`LAB`)** via [OpenCV for Android](https://opencv.org/android/).
2. **L-Channel (Lightness):** Apply gentle **CLAHE** (Contrast Limited Adaptive Histogram Equalization) to lift shadows and recover highlights without blowing out skin tones.
3. **Tone & Denoise (Optional ONNX/LiteRT Pass):** Run **Zero-DCE** (low-light) or **NAFNet** (denoise) on a tiled buffer.
4. **A/B Channels (Color):** Apply subtle white-balance normalization and vibrance scaling only where saturation is low.
5. **Convert `LAB` -> RGB** and blend with original based on `enhancementStrength`.

## 3. PocketPal AI Local LLM Bridge
* **Endpoint:** `POST http://127.0.0.1:8080/v1/chat/completions`
* **Recommended Local Model:** Uncensored quantized GGUF (e.g., `Dolphin-Llama-3.2-3B-Q4_K_M.gguf` or `Dolphin-Qwen-2.5-3B-Q4_K_M.gguf`).
* **Contract:** System prompt forces the LLM to return **only raw JSON** matching `EditParams`. On timeout or connection error, gracefully fall back to manual sliders and the offline OpenCV preset.