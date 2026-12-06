-keepattributes *Annotation*
-keep @kotlinx.serialization.Serializable class app.seerah.telemetry.** { *; }
-keepclassmembers class app.seerah.telemetry.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
