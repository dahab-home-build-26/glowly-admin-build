# Compose + Kotlin + okhttp ship their own rules; keep our entry points explicit.
-keep class com.glowly.admin.MainActivity { *; }
-keep class com.glowly.admin.CrashActivity { *; }
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
