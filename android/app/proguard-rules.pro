# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.jeffersonbatista.finanzas.** {
    *** Companion;
}
-keepclasseswithmembers class com.jeffersonbatista.finanzas.** {
    kotlinx.serialization.KSerializer serializer(...);
}
