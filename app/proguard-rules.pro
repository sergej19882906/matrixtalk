# Add project specific ProGuard rules here.
-keep class org.matrix.** { *; }
-keep class org.matrix.android.sdk.** { *; }
-keepclassmembers class org.matrix.android.sdk.** { *; }

# Kotlin
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
