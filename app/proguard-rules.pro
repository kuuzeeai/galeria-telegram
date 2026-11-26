# --- Modo seguro: se quita código que no se usa, pero NO se renombra ni se reescribe ---
# (renombrar/optimizar rompe TDLib, que el código nativo busca por nombre)
-dontobfuscate
-dontoptimize

# --- TDLib: el código nativo (JNI) crea y lee estas clases por su nombre ---
-keep class org.drinkless.** { *; }
-keep class dev.g000sha256.** { *; }
-keepclassmembers class dev.g000sha256.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn org.drinkless.**
-dontwarn dev.g000sha256.**

# --- Kotlin / corrutinas ---
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

# --- Componentes que Android crea por nombre ---
-keep class com.kuzeai.galeriatelegram.** extends android.app.Service { *; }
-keep class com.kuzeai.galeriatelegram.** extends android.content.BroadcastReceiver { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# --- Generales ---
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, SourceFile, LineNumberTable
-dontwarn java.lang.invoke.StringConcatFactory

# ML Kit y Media3 traen sus propias reglas dentro de sus librerías.
