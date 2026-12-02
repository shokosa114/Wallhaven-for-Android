# ============================================================
# kotlinx.serialization
# ============================================================
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# 顶层数据类的 serializer
-keepclassmembers class dev.wallhaven.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class dev.wallhaven.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.wallhaven.app.data.**$$serializer { *; }

# 嵌套 @Serializable 类（如 UpdateChecker$Release）
# 上面的 data.** 只匹配包内顶层类，不覆盖嵌套类。
# 字段被 R8 改名后，kotlinx.serialization 靠 @SerialName 找不到属性，
# 反序列化会抛 SerializationException（表现为"未知错误"）。
-keep,includedescriptorclasses class dev.wallhaven.app.data.**$* {
    *;
}
-keepclassmembers class dev.wallhaven.app.data.**$* {
    *** Companion;
}

# ============================================================
# OkHttp / Okio
# ============================================================
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ============================================================
# Jsoup
# ============================================================
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# ============================================================
# Coil
# ============================================================
-dontwarn coil.**

# ============================================================
# 协程
# ============================================================
-dontwarn kotlinx.coroutines.**
