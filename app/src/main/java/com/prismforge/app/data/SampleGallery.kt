package com.prismforge.app.data

import com.prismforge.app.R
import com.prismforge.app.model.GalleryPhoto
import com.prismforge.app.model.LocalModelInfo

object SampleGallery {
    val items: List<GalleryPhoto> = listOf(
        GalleryPhoto(
            id = "sample_coast",
            fileName = "IMG_20261108_1422.RAW",
            formatBadge = "RAW",
            resolutionLabel = "12.2MP",
            relativeDate = "Today",
            megapixels = 12.2f,
            sortOrder = 0,
            width = 4032,
            height = 5040,
            exifSummary = "24mm • f/1.8 • ISO 80",
            sampleDrawableRes = R.drawable.sample_coast,
            contentDescription = "Coastal cliffs at sunset"
        ),
        GalleryPhoto(
            id = "sample_alpine",
            fileName = "IMG_2026_1102.RAW",
            formatBadge = "RAW",
            resolutionLabel = "4K",
            relativeDate = "2d ago",
            megapixels = 16.0f,
            sortOrder = 1,
            width = 3840,
            height = 2880,
            exifSummary = "35mm • f/4.0 • ISO 100",
            sampleDrawableRes = R.drawable.sample_alpine,
            contentDescription = "Alpine mountain peaks"
        ),
        GalleryPhoto(
            id = "sample_portrait",
            fileName = "DSC_0849.DNG",
            formatBadge = "DNG",
            resolutionLabel = "24MP",
            relativeDate = "4d ago",
            megapixels = 24.0f,
            sortOrder = 2,
            width = 4000,
            height = 6000,
            exifSummary = "50mm • f/2.0 • ISO 200",
            sampleDrawableRes = R.drawable.sample_portrait,
            contentDescription = "Natural light portrait"
        ),
        GalleryPhoto(
            id = "sample_street",
            fileName = "PXL_2026_0914.WEBP",
            formatBadge = "WEBP",
            resolutionLabel = "12MP",
            relativeDate = "1w ago",
            megapixels = 12.0f,
            sortOrder = 3,
            width = 3024,
            height = 4032,
            exifSummary = "28mm • f/1.7 • ISO 1600",
            sampleDrawableRes = R.drawable.sample_street,
            contentDescription = "Night street scene"
        ),
        GalleryPhoto(
            id = "sample_arch",
            fileName = "ARW_4410.RAW",
            formatBadge = "RAW",
            resolutionLabel = "42MP",
            relativeDate = "2w ago",
            megapixels = 42.0f,
            sortOrder = 4,
            width = 5304,
            height = 7952,
            exifSummary = "24mm • f/5.6 • ISO 125",
            sampleDrawableRes = R.drawable.sample_arch,
            contentDescription = "Concrete architecture at dusk"
        ),
        GalleryPhoto(
            id = "sample_macro",
            fileName = "MACRO_0218.DNG",
            formatBadge = "DNG",
            resolutionLabel = "48MP",
            relativeDate = "3w ago",
            megapixels = 48.0f,
            sortOrder = 5,
            width = 6000,
            height = 8000,
            exifSummary = "90mm • f/8.0 • ISO 64",
            sampleDrawableRes = R.drawable.sample_macro,
            contentDescription = "Coastal rock macro texture"
        )
    )

    val defaultLocalModels: List<LocalModelInfo> = listOf(
        LocalModelInfo(
            id = "prompt_llm",
            name = "Built-In Prompt AI (LLM)",
            metaLine = "~328 MB • LiteRT-LM • prompt_llm.litertlm",
            statusLabel = "Fallback active • Not downloaded",
            isReady = false
        ),
        LocalModelInfo(
            id = "zero_dce",
            name = "Zero-DCE (Low-Light)",
            metaLine = "12.4 MB • LiteRT • zero_dce.tflite",
            statusLabel = "Fallback active • Not downloaded",
            isReady = false
        ),
        LocalModelInfo(
            id = "nafnet",
            name = "NAFNet (Denoise)",
            metaLine = "28.1 MB • ONNX • nafnet_denoise.onnx",
            statusLabel = "Fallback active • Not downloaded",
            isReady = false
        ),
        LocalModelInfo(
            id = "realesrgan_fast",
            name = "Real-ESRGAN Fast (2x)",
            metaLine = "16.8 MB • ONNX • realesrgan_fast_x2.onnx",
            statusLabel = "Fallback active • Not downloaded",
            isReady = false
        )
    )

    val defaultPromptSuggestions: List<String> = listOf(
        "Lift shadows & warm sunset",
        "De-noise and sharpen portrait",
        "Recover overcast sky",
        "Natural golden hour glow"
    )
}
