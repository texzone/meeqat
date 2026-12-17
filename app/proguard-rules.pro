-keep class com.meeqat.app.data.db.** { *; }
-keep class com.batoulapps.adhan2.** { *; }
-keepattributes *Annotation*
# kotlinx-datetime references optional kotlinx-serialization annotations unused at runtime
-dontwarn kotlinx.serialization.**
