# ==============================================================================
# ForgeLLM Production R8 / ProGuard Rules
# Tailored for llama.cpp JNI + Room + ForegroundService + Compose + Coroutines
# ==============================================================================

# --- Stack Trace & Retracing Attributes ---
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*,RuntimeVisibleAnnotations
-renamesourcefileattribute SourceFile

# --- Critical JNI & Native Method Protection ---
# Prevent R8 from stripping or renaming any class/method linked from llama-jni.cpp
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

-keep class com.example.engine.LlamaBridge {
    *;
}
-keep class com.example.engine.LlamaBridge$* {
    *;
}

# Callback interface invoked directly from C++ via JNI GetMethodID("onToken", "(Ljava/lang/String;Z)Z")
-keep interface com.example.engine.LlamaTokenCallback {
    public boolean onToken(java.lang.String, boolean);
}
-keep class * implements com.example.engine.LlamaTokenCallback {
    public boolean onToken(java.lang.String, boolean);
}

# Streaming events and engine classes
-keep class com.example.engine.StreamEvent { *; }
-keep class com.example.engine.StreamEvent$* { *; }
-keep class com.example.engine.GgufParser { *; }
-keep class com.example.engine.HardwareProfiler { *; }
-keep class com.example.engine.MemoryGuard { *; }
-keep class com.example.engine.ModelStorageManager { *; }
-keep class com.example.engine.ModelStorageManager$* { *; }

# --- Android Components & Dependency Container ---
-keep public class com.example.ForgeLlmApp { *; }
-keep public class com.example.AppContainer { *; }
-keep public class com.example.MainActivity { *; }
-keep public class com.example.service.InferenceService { *; }
-keep public class com.example.service.InferenceService$* { *; }

-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

# --- Room Database Entities, DAOs, and Generated Implementations ---
-keep class com.example.data.local.** { *; }
-keep class com.example.data.repository.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class **_Impl { *; }
-keep class androidx.room.** { *; }
-dontwarn androidx.room.paging.**

# --- Domain Models, GGUF Metadata, Engine Config & Enums ---
-keep class com.example.data.model.** { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Kotlin Metadata & Coroutines / Flow Internals ---
-keep class kotlin.Metadata { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# --- ViewModel & Lifecycle Safety ---
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class com.example.ui.MainViewModel { *; }
-keep class com.example.ui.MainViewModel$* { *; }
-keep class com.example.ui.EngineStatus { *; }
-keep class com.example.ui.BannerMessage { *; }

# --- Strip Verbose & Debug Logs in Release Builds (Keep I/W/E for diagnostics) ---
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# --- Suppress Harmless Third-Party Warnings ---
-dontwarn java.lang.instrument.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
