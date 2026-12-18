# kotlinx.serialization: conserva los serializadores generados de las clases del dominio.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.ramirogordon.appdelauto.domain.** {
    *** Companion;
    *** $serializer;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ramirogordon.appdelauto.domain.**$$serializer { *; }
