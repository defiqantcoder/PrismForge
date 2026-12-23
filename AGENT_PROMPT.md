# Agent Instructions: PrismForge (Android)

You are building **PrismForge**, an offline-first Android photo enhancer in Kotlin + Jetpack Compose.

## Strict Constraints
1. **100% Offline & Uncensored:** Never integrate cloud vision APIs, Firebase, analytics, or NSFW content filters. Only allow HTTP requests to `http://127.0.0.1:8080/v1` (PocketPal AI local server).
2. **Design System:** Strict Google Material 3 dark mode.
   - Background: `#0D0E12` (Obsidian)
   - Surface Cards: `#171921` / Bottom Sheets: `#14161F`
   - Accent: `#7C3AED` (Deep Violet)
   - No neon glows, floating star clusters, or sci-fi fluff. Keep it looking like a pro photography tool.
3. **Enhancement Pipeline First:** Prioritize auto-enhancing (lighting, shadow recovery, dehaze, skin-safe color grading) over heavy 4x upscaling.
4. **Memory Safety:** Process large images (e.g., 4000x3000+) using downscaled preview bitmaps in the UI and tiled inference when running ONNX/LiteRT models to avoid Vulkan/GPU out-of-memory crashes.

## Target Screens
1. **Home / Gallery Picker:** Minimalist gallery launch, "Offline Mode" pill, recent edits carousel.
2. **Main Editor Workspace:** 4:5 canvas with vertical BEFORE/AFTER split slider, RGB histogram overlay, segmented tabs (`Auto Enhance`, `Adjust`, `AI Prompt`, `Upscale`, `History`), bottom prompt pill.
3. **AI Prompt Drawer:** Bottom sheet connecting to PocketPal local API; maps natural language -> strict JSON `{ exposure, highlights, shadows, contrast, clarity, warmth, denoise }`.
4. **Manual Adjust Panel:** Precision sliders (`Light`, `Color`, `Detail`, `Effects`, `Optics`) with midpoint ticks and exact numeric values.
5. **Upscale / Detail Selector:** 100% crop preview, radio cards for OpenCV Fast / Real-ESRGAN 2x / Real-ESRGAN 4x.
6. **Export Drawer:** Format (`JPEG`, `PNG`, `WebP`), quality slider with size estimate, `Remove EXIF Data` toggle (ON by default).