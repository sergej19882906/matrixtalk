# Keep the Coil image pipeline and its ServiceLoader-registered network fetcher:
# packaged (ProGuard) builds lost okhttp3/coil3.network classes and the
# META-INF/services entry, breaking all avatar/attachment loads on Desktop.
-keep class coil3.** { *; }
-keepclassmembers class coil3.** { *; }
-keepclasseswithmembers class * implements coil3.util.FetcherServiceLoaderTarget { *; }
-keep class okhttp3.** { *; }
-keepclassmembers class okhttp3.** { *; }
-keep class okio.** { *; }
-keepclassmembers class okio.** { *; }
-dontwarn coil3.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Trixnity 5, vodozemac/lognity and Room are used through serializers, Koin,
# generated database implementations and JNI. Package smoke tests do not exercise
# all of those paths, so keep the SDK and its generated/runtime classes intact.
-keep class de.connect2x.** { *; }
-keepclassmembers class de.connect2x.** { *; }
-keep class androidx.room3.** { *; }
-keepclassmembers class androidx.room3.** { *; }
-keep class androidx.sqlite.** { *; }
-keepclassmembers class androidx.sqlite.** { *; }
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class kotlinx.serialization.** { *; }
# Ktor engines/server providers, WebRTC callbacks/native methods and JNA interfaces
# are also loaded reflectively or from native code.
-keep class io.ktor.** { *; }
-keepclassmembers class io.ktor.** { *; }
-keep class dev.onvoid.webrtc.** { *; }
-keepclassmembers class dev.onvoid.webrtc.** { *; }
-keepclasseswithmembernames class dev.onvoid.webrtc.** { native <methods>; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** { *; }
-keep interface com.sun.jna.** { *; }
