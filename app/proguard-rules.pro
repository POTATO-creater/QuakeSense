# ============================================================================
# R8 / ProGuard 规则
# v0.0.1 的 release 未开启 minify，此文件先留好位置。
# 打开 isMinifyEnabled 前务必确认这里覆盖了 kotlinx.serialization。
# ============================================================================

# --- kotlinx.serialization ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 保留所有 @Serializable 类的序列化器
-keep,includedescriptorclasses class com.zhenzhi.quakesense.**$$serializer { *; }
-keepclassmembers class com.zhenzhi.quakesense.** {
    *** Companion;
}
-keepclasseswithmembers class com.zhenzhi.quakesense.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- OkHttp / Retrofit ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions

# --- Room ---
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# --- 数据模型不要混淆（反射取字段）---
-keep class com.zhenzhi.quakesense.core.network.model.** { *; }
