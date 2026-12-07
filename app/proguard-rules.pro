# OkHttp & Kotlin Coroutines rules
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations

# Keep models and service entry points safe
-keep class com.qbitdash.app.model.** { *; }
-keep class com.qbitdash.app.service.** { *; }
