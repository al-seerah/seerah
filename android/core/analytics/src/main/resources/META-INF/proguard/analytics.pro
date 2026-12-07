-keepattributes *Annotation*
-keep @kotlinx.serialization.Serializable class app.seerah.analytics.** { *; }
-keepclassmembers class app.seerah.analytics.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
