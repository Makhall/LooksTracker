# Looks app ProGuard/R8 rules

-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses

# Kotlin serialization DTOs used by the Worker client.
-keepclassmembers class com.looks.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.looks.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# MapLibre and Firebase ship consumer rules; silence optional platform classes.
-dontwarn org.maplibre.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
