# FirstPlay R8 / ProGuard Rules for Fast, Reliable Release APK & AAB Builds

# Keep annotations, signatures, and inner classes for Compose, Room, and Serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Kotlinx Serialization & Type-Safe Navigation Routes
-keep,includedescriptorclasses class com.example.**Route { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class **$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class **$$serializer {
    *;
}
-keep class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**

# EncryptedSharedPreferences & Google Tink Crypto (prevents Release APK startup crashes)
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**

# SQLCipher native JNI bindings
-keep class net.zetetic.** { *; }
-keep class net.sqlcipher.** { *; }
-dontwarn net.zetetic.**

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class com.example.data.** { *; }
-dontwarn androidx.room.paging.**

# Media3 ExoPlayer keep rules
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ZXing, CameraX & ML Kit Barcode
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class androidx.camera.** { *; }

# WebView JS interfaces if invoked
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
