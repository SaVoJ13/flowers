# ProGuard / R8 rules for Flowers (P0-4)

# Preserve generic signatures, annotations, and inner classes for Gson, Room, and Retrofit/Firebase
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Gson TypeToken and @SerializedName fields
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Backup & Recovery JSON models (serialized/deserialized via Gson without @SerializedName)
-keep class com.flowers.app.data.backup.** { *; }

# Room entities, DAOs, migrations, and database
-keep class com.flowers.app.data.local.** { *; }

# Gemini AI DTOs, SymptomTree models, and Firestore AiReport models
-keep class com.flowers.app.data.model.** { *; }
-keep class com.flowers.app.data.remote.** { *; }
-keep class com.flowers.app.data.report.** { *; }
-keep class com.flowers.app.domain.** { *; }

# WorkManager Workers instantiated via reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Play Integrity App Check provider factory class name (also verified by CI release safeguards)
-keep class com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory { *; }

# Firebase AI / Ktor / Coroutines optional platform warnings
-dontwarn java.lang.instrument.**
-dontwarn sun.misc.Unsafe
-dontwarn org.slf4j.**
