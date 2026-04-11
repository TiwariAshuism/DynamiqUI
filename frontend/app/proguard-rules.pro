# ProGuard / R8 rules for SDUI (release minification)

# SDUI data models (@Serializable)
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static ** Companion;
    static ** $serializer;
    private static final ** $$serializer;
    public synthetic <init>(...);
}

-keepattributes RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations
-keepattributes InnerClasses, EnclosingMethod

-keep class com.example.frontend.models.** { *; }

# Retrofit / OkHttp
-keep,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keepattributes Signature
-keepattributes Exceptions

-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

-keep class okhttp3.sse.** { *; }
-keep class * extends okhttp3.sse.EventSourceListener { *; }

# Hilt
-keep class dagger.hilt.** { *; }
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.InstallIn class * { *; }
-dontwarn dagger.hilt.**

-keep @dagger.hilt.android.lifecycle.HiltViewModel class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Compose
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}

-keep @androidx.compose.runtime.Stable class * { *; }
-keep @androidx.compose.runtime.Immutable class * { *; }

# DataStore (if used later)
-keep class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# WorkManager
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Coil
-dontwarn coil.**
-keep class coil.** { *; }

# Kotlin
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

-dontwarn kotlin.**
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlin.Metadata {
    public <methods>;
}

-keepattributes *Annotation*
-keep class kotlin.reflect.** { *; }

# Debugging / crash reports
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

-keepnames class * extends java.lang.Exception

# Strip verbose logging in release
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    static void checkParameterIsNotNull(...);
    static void checkNotNullParameter(...);
    static void checkExpressionValueIsNotNull(...);
}
