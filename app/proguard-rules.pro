# NT Recap Release ProGuard / R8 Rules
# Note: isMinifyEnabled is currently false in app/build.gradle.kts; these rules
# ensure safe shrinking/obfuscation if R8 minification is enabled for Release APK.

# Preserve stack trace line numbers (obfuscated filenames) for crash debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,AnnotationDefault,*Annotation*

# Room Database entities and DAOs
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep NT Recap local data models & JSON-serialized structures
-keep class com.example.data.RecapJobEntity { *; }
-keep class com.example.model.** { *; }

# OkHttp (used by RecapApiClient)
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# AndroidX / Kotlin Coroutines
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keepclassmembers class kotlinx.coroutines.CoroutineExceptionHandler { *; }

# Suppress harmless warnings from unused optional annotations
-dontwarn org.jetbrains.annotations.**
