-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.qriskuu.**$$serializer { *; }
-keepclassmembers class com.qriskuu.** { *** Companion; }
-keepclasseswithmembers class com.qriskuu.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
# Tink (dipakai security-crypto) mereferensikan anotasi errorprone yang tidak ada saat runtime
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
