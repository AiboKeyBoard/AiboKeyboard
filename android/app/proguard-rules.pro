# kotlinx.serialization: keep generated serializers for DTOs.
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.aibokey.keyboard.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.aibokey.keyboard.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit service interfaces are accessed reflectively.
-keep,allowobfuscation,allowshrinking interface com.aibokey.keyboard.translation.TranslationApi
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep,allowobfuscation,allowshrinking class retrofit2.Response

# Play Billing and Credential Manager
-keep class com.android.billingclient.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.credentials.** { *; }
