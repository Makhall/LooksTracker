# Keep MapLibre native bindings and annotations used by Firebase.
-keepattributes Signature
-keepattributes *Annotation*
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.**
