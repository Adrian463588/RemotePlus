# Keep native methods called via JNI in Rust ir-jni
-keepclasseswithmembernames,includedescriptorclasses class com.remoteplus.core.nativebridge.NativeBridge {
    native <methods>;
}

# Preserve LiteRT-LM OpenApiTool interface & JNI bindings
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
-keepclassmembers class * implements com.google.ai.edge.litertlm.OpenApiTool {
    <methods>;
}

# Offline QR barcode scanning (ZXing Core)
-dontwarn com.google.zxing.**
-keep class com.google.zxing.MultiFormatReader { *; }
-keep class com.google.zxing.PlanarYUVLuminanceSource { *; }
-keep class com.google.zxing.common.HybridBinarizer { *; }

# Kotlinx Serialization runtime metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.remoteplus.**$$serializer { *; }
-keepclassmembers class com.remoteplus.** {
    *** Companion;
}

# Preserve WorkManager CoroutineWorker and automation receivers
-keep class com.remoteplus.core.iot.automation.** { *; }

# Strip verbose debug/verbose logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
