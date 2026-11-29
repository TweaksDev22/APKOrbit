# gplayapi ships protobuf-lite models and kotlinx-serialization classes.
-keep class com.aurora.gplayapi.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.apkorbit.store.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
