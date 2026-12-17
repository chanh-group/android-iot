# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.chanhgroup.granaryiot.data.model.**$$serializer { *; }
-keepclassmembers class com.chanhgroup.granaryiot.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.chanhgroup.granaryiot.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp & Tink (EncryptedSharedPreferences)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-keepclassmembers class * extends androidx.security.crypto.EncryptedSharedPreferences { *; }
