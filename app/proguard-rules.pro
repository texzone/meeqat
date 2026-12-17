# Keep Room database, DAOs, and entities intact under R8
-keep class com.meeqat.app.data.db.** { *; }

# Keep Batoul Apps Adhan calculation classes
-keep class com.batoulapps.adhan2.** { *; }

# Keep WorkManager CoroutineWorker subclasses & constructors
-keep class com.meeqat.app.data.updater.UpdateCheckWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.meeqat.app.platform.alarm.RescheduleWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# CRITICAL: Jetpack DataStore Preferences 1.1.x protobuf-lite (MessageSchema) accesses
# generated message fields (value_, valueCase_, preferences_, strings_) via reflection.
# R8 full mode obfuscates these fields without explicit keep rules, crashing every DataStore write.
-keep class androidx.datastore.preferences.PreferencesProto** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
    <methods>;
}

# Reinforce Jetpack Glance protobuf-lite keep rules under R8 full mode
-keep class androidx.glance.appwidget.proto.** { *; }
-keepclassmembers class * extends androidx.glance.appwidget.protobuf.GeneratedMessageLite {
    <fields>;
    <methods>;
}

-keepattributes *Annotation*

# kotlinx-datetime references optional kotlinx-serialization annotations unused at runtime
-dontwarn kotlinx.serialization.**
