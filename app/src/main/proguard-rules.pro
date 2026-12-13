# 保留 JNI 入口方法名，避免混淆后 native 找不到符号
-keepclasseswithmembernames class com.gitstudio.editor.core.NativeGit {
    native <methods>;
}
-keep class com.gitstudio.editor.core.NativeGit { *; }
