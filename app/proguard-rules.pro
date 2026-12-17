# The Anthropic SDK ships its own R8 rules (META-INF/proguard/anthropic-java-core.pro) for Jackson and
# Kotlin reflection, so the whole SDK no longer has to be kept.
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn java.beans.**
# Only the SDK's JSON-schema helper (structured outputs, unused here) needs these desktop-Java classes.
-dontwarn java.lang.reflect.AnnotatedType
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn com.github.victools.jsonschema.**
# Room entities
-keep class com.deezi.revdex.data.** { *; }
