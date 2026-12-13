# JNI 入口：类名与方法名参与 C 侧符号查找，不能被混淆
-keepclasseswithmembers class com.gitstudio.editor.core.NativeGit {
    native <methods>;
}
-keep class com.gitstudio.editor.core.NativeGit { *; }

# OkHttp / Okio 的可选依赖，缺失不影响运行
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# security-crypto 通过反射取类
-keep class androidx.security.crypto.** { *; }

# 数据类保留字段名，便于后续 JSON 调试（体积影响很小）
-keepclassmembers class com.gitstudio.editor.data.** { *; }

# Tink（security-crypto 的底层）大量使用反射注册原语
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.errorprone.annotations.**
# Tink 的可选远程密钥下载器依赖，本应用不使用
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**
