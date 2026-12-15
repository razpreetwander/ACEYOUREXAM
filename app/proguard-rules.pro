# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Keep line numbers cleanly mapped for Crashlytics stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Secrets / BuildConfig fields cleanly
-keep class com.example.BuildConfig { *; }

# Keep Google Play Billing & Credential Manager classes
-keep class com.android.billingclient.api.** { *; }
-dontwarn com.android.billingclient.api.**
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**

# Keep Firebase Auth & Crashlytics annotations/reflection
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-dontwarn org.bouncycastle.**
-dontwarn sun.misc.Unsafe

# Keep Coil SvgDecoder and AndroidSVG classes for release builds
-keep class coil.decode.SvgDecoder** { *; }
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

