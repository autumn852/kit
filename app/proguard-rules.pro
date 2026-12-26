# The Anthropic Java SDK reads and writes JSON with Jackson, which finds constructors, fields and
# (de)serializers by reflection, and uses kotlin-reflect through jackson-module-kotlin.
-keepattributes Signature,InnerClasses,EnclosingMethod,AnnotationDefault
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations
-keep class kotlin.Metadata { *; }
-keep class kotlin.reflect.jvm.internal.** { *; }
-keep class com.fasterxml.jackson.annotation.** { *; }
-keep class com.fasterxml.jackson.module.kotlin.** { *; }
-keep class com.fasterxml.jackson.datatype.** { *; }
-keep class com.fasterxml.jackson.databind.ext.** { *; }
-keepclassmembers class com.anthropic.** {
    @com.fasterxml.jackson.annotation.* <fields>;
    @com.fasterxml.jackson.annotation.* <methods>;
    @com.fasterxml.jackson.annotation.* <init>(...);
    @com.fasterxml.jackson.databind.annotation.* <fields>;
    @com.fasterxml.jackson.databind.annotation.* <methods>;
}
-keep @com.fasterxml.jackson.databind.annotation.JsonDeserialize class com.anthropic.** { *; }
-keep @com.fasterxml.jackson.databind.annotation.JsonSerialize class com.anthropic.** { *; }
-keep class com.anthropic.** extends com.fasterxml.jackson.databind.JsonDeserializer { *; }
-keep class com.anthropic.** extends com.fasterxml.jackson.databind.JsonSerializer { *; }
-keep class com.anthropic.** extends com.fasterxml.jackson.databind.deser.std.StdDeserializer { *; }
-keep class com.anthropic.** extends com.fasterxml.jackson.databind.ser.std.StdSerializer { *; }

# Optional or desktop-only classes the SDK and its libraries can reference but never use on Android.
-dontwarn java.beans.**
-dontwarn javax.**
-dontwarn org.slf4j.**
-dontwarn io.opentelemetry.**
-dontwarn com.github.victools.**
-dontwarn io.swagger.**
-dontwarn org.jspecify.**
-dontwarn com.google.errorprone.**
-dontwarn com.standardwebhooks.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.fasterxml.classmate.**
-dontwarn kotlin.reflect.jvm.internal.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.**

# Kotlin reflection finds the standard library's built-in types (kotlin.Unit and friends) by their real
# names, and matches every class against its Kotlin metadata by name. Renamed classes break photo
# estimates with KotlinReflectionInternalError / NoClassDefFoundError, so keep all names as they are.
# Shrinking still removes unused code. tools/r8-probe.sh checks this on every build.
-dontobfuscate
