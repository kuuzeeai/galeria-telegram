# --- TDLib: el código nativo (JNI) crea y lee estas clases por su nombre; no se pueden renombrar ni quitar ---
-keep class org.drinkless.** { *; }
-keep class dev.g000sha256.tdl.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn org.drinkless.**
-dontwarn dev.g000sha256.**

# --- Generales ---
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations
-dontwarn java.lang.invoke.StringConcatFactory

# ML Kit y Media3 traen sus propias reglas dentro de sus librerías.
