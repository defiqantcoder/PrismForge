pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PrismForge"
include(":app")

// Phase 4 placeholders:
// include(":opencv")     // OpenCV for Android SDK (CIELAB CLAHE, white balance, sharpening)
// include(":inference")  // ONNX Runtime / LiteRT tiled inference (Zero-DCE, NAFNet, Real-ESRGAN)
