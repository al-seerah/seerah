-keepattributes *Annotation*
-keep @kotlinx.serialization.Serializable class app.seerah.di.** { *; }
-keepclassmembers class app.seerah.di.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class app.seerah.navigation.** { *; }
-keepclassmembers class app.seerah.navigation.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
