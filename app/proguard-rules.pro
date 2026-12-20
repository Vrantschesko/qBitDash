# OkHttp & Kotlin Coroutines rules
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations

# Keep Android service & broadcast receiver entry points
-keep class com.qbitdash.app.service.** { *; }
