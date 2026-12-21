# kotlinx.serialization (Supabase models)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.minicoy.connect.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
# Ktor / OkHttp optional dependencies
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**

# Keep generated serializers for every @Serializable class (models, routes, cached snapshots)
-keep,includedescriptorclasses class com.minicoy.connect.**$$serializer { *; }
-keepclassmembers class com.minicoy.connect.** {
    *** Companion;
}
-keepclasseswithmembers class com.minicoy.connect.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Supabase / Ktor
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.atomicfu.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

