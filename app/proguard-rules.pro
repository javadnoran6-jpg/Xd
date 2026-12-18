# Paria VPN 2.0 ProGuard / R8 Keep Rules

# Preserve WireGuard GoBackend, JNI entrypoints, Config & Crypto classes
-keep class com.wireguard.** { *; }
-keepclassmembers class com.wireguard.** { *; }
-dontwarn com.wireguard.**

# Preserve VPN services & BuildConfig reflection
-keep class com.example.BuildConfig { *; }
-keep class com.example.vpn.KillSwitchVpnService { *; }
-keep class com.example.vpn.PariaMonitorService { *; }

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Kotlin Coroutines & DataStore
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

-keepattributes SourceFile,LineNumberTable
