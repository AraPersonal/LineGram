# Preserve TDLib JNI bindings and reflective constructors
-keep class org.drinkless.tdlib.** { *; }
-keepclassmembers class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

# Preserve native JNI bridge class and methods
-keep class com.linegram.android.nativeaccel.NativeAccel {
    native <methods>;
    *;
}

# Strip verbose & debug logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# Keep line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
