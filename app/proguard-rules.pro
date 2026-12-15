# Keep Kotlinx Serialization generated classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.pixivradar.app.**$$serializer { *; }
-keepclassmembers class com.pixivradar.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.pixivradar.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
