-keepattributes *Annotation*
-keep @kotlinx.serialization.Serializable class app.seerah.settings.** { *; }
-keepclassmembers class app.seerah.settings.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
