# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class az.adiak.teammaker.mobile.data.** {
    *** Companion;
}
-keepclasseswithmembers class az.adiak.teammaker.mobile.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
