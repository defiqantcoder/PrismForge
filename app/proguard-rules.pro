# PrismForge ProGuard / R8 Rules
# No cloud SDKs, analytics, or telemetry libraries are bundled.
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,*Annotation*,EnclosingMethod

# OkHttp (strictly loopback PocketPal AI bridge)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepclassmembers,allowobfuscation class okhttp3.internal.** { *; }

# org.json (used for PocketPal JSON parsing and local HistoryStore)
-keep class org.json.** { *; }

# ONNX Runtime Mobile (NAFNet / Real-ESRGAN native JNI bindings)
-keep class ai.onnxruntime.** { *; }
-keepclassmembers class ai.onnxruntime.** {
    native <methods>;
}

# LiteRT / TensorFlow Lite (Zero-DCE native JNI bindings)
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-keepclassmembers class org.tensorflow.lite.** {
    native <methods>;
}
-dontwarn org.tensorflow.lite.gpu.**

# AndroidX ExifInterface & DataStore Preferences
-keep class androidx.exifinterface.** { *; }
-keep class androidx.datastore.preferences.** { *; }
