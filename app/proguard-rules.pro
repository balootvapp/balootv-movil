# Reglas de ProGuard/R8 de BalooTV móvil.

# ── Retrofit ───────────────────────────────────────────────────────────────────
# Copiado de balootv/app/proguard-rules.pro (la tele).
# Conserva las firmas genéricas de los métodos de los servicios de Retrofit.
-keepattributes Signature
# Conserva las interfaces de Retrofit (los tipos de retorno genéricos tienen que sobrevivir).
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
# Las interfaces de las API del proyecto (trakt/ y tmdb/).
-keep interface app.balootv.movil.trakt.** { *; }
-keep interface app.balootv.movil.tmdb.** { *; }

# ── Moshi (codegen) ────────────────────────────────────────────────────────────
# Moshi trae sus reglas de consumidor; esto asegura los adaptadores generados por KSP.
-keep class **JsonAdapter { *; }
-keepclasseswithmembers class * {
    @com.squareup.moshi.JsonClass <init>(...);
}
-keepclassmembers class ** {
    @com.squareup.moshi.Json <fields>;
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# ── kotlinx-serialization ──────────────────────────────────────────────────────
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    static ** Companion;
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ── OkHttp ─────────────────────────────────────────────────────────────────────
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ── Media3 (AAR del motor de la tele) ──────────────────────────────────────────
# Copiado de balootv-tele/app/proguard-rules.pro (67ccf83): el decodificador ffmpeg se carga por JNI y por reflexión.
-dontwarn androidx.media3.**
-keep class androidx.media3.decoder.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.common.** { *; }
