# Shrinking only: unused code and resources are removed, nothing is optimized or renamed.
# 0.16.0 used full R8 (with optimization) and stopped working on phones, so this stays the
# safest form of R8: what remains runs exactly as written, under its real names.
-dontoptimize
-dontobfuscate

# gplayapi ships protobuf-lite models and kotlinx-serialization classes.
-keep class com.aurora.gplayapi.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, SourceFile, LineNumberTable

# Our @Serializable models (saved to disk and the offline cache).
-keepclassmembers class com.apkorbit.store.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.apkorbit.store.**$$serializer { *; }

# Background work is created by class name.
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
# WorkManager's database is created by Room through reflection (Class.forName + no-arg
# constructor). Without this, 0.17.0-test1/2 crashed at start: NoSuchMethodException
# WorkDatabase_Impl.<init>. Input mergers are created by class name too.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }

# Found through META-INF/services: keep the services and their implementations, so the files
# stay in the APK and are read the normal way (Dispatchers.Main; Coil's network image loader).
-keep class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep class coil3.util.FetcherServiceLoaderTarget { *; }
-keep class * implements coil3.util.FetcherServiceLoaderTarget { *; }
-keep class coil3.util.DecoderServiceLoaderTarget { *; }
-keep class * implements coil3.util.DecoderServiceLoaderTarget { *; }

# Foldable support talks to the phone maker's window library by reflection.
-keep class androidx.window.** { *; }
-dontwarn androidx.window.**

# OkHttp and its optional TLS providers.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
