# 保留 kotlinx.serialization 生成的 serializer
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class dev.wallhaven.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class dev.wallhaven.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.wallhaven.app.data.**$$serializer { *; }

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# Coil
-dontwarn coil.**

# 协程
-dontwarn kotlinx.coroutines.**
