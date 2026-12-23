# Local On-Device Model Weights (Phase 4)

PrismForge runs **100% offline**. Drop quantized model weights into either:
- `app/src/main/assets/models/` (bundled into the APK), **or**
- App-private runtime storage: `Android/data/com.prismforge.app/files/models/`

Expected filenames checked by `LocalModelRegistry`:

| Feature | Filename | Runtime |
| --- | --- | --- |
| Low-light curve recovery | `zero_dce.tflite` | LiteRT |
| Denoise | `nafnet_denoise.onnx` | ONNX Runtime Mobile |
| Upscale 2x (balanced) | `realesrgan_fast_x2.onnx` | ONNX Runtime Mobile |
| Upscale 4x (max detail) | `realesrgan_x4.onnx` | ONNX Runtime Mobile |

### Enabling Native Runtimes
1. Uncomment `onnxruntime-android` and/or `google-litert` in `gradle/libs.versions.toml` and `app/build.gradle.kts`.
2. Implement `TiledUpscaler` with `OrtSession` (passing tiles from `TileProcessor.processTiled(...)`).
3. Until weights are installed, PrismForge automatically runs its built-in pure-Kotlin **CIELAB + CLAHE** enhancer and **tiled unsharp-mask** fallback with zero network access.
