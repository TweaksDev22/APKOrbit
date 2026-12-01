# Shrink and optimize, but keep names: stack traces in bug reports stay readable, and nothing
# that is looked up by name (manifest components, WorkManager workers, serializers) can break.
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

# OkHttp and its optional TLS providers.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
