# Keep Kotlinx Serialization generated classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class eu.w0x7ce.serein.model.**$$serializer { *; }
-keepclassmembers class eu.w0x7ce.serein.model.** {
    *** Companion;
}
-keepclasseswithmembers class eu.w0x7ce.serein.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep optional Go mobile bridge (libcore.aar) reflection entrypoints
-keep class eu.w0x7ce.serein.core.bridge.** { *; }
-keep class mobile.** { *; }
-keep class sereincore.** { *; }
-keep class go.** { *; }
