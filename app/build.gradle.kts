import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.room)
}

// Las claves y la firma se leen de local.properties (o de variables de entorno).
val localProperties = Properties().apply {
    val fichero = rootProject.file("local.properties")
    if (fichero.exists()) fichero.inputStream().use(::load)
}

fun propiedad(clave: String, porDefecto: String = ""): String =
    System.getenv(clave) ?: localProperties.getProperty(clave, porDefecto)

fun cadenaBuildConfig(valor: String): String =
    "\"" + valor.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n") + "\""

// Lista de orígenes configurable al compilar (origenes.local.txt, opcional), para Origenes de :cerebro.
val origenesLocales: String = rootProject.file("origenes.local.txt").takeIf { it.exists() }?.readText(Charsets.UTF_8) ?: ""

// Dónde mira el actualizador si hay versión nueva: la última publicación del repositorio de la app (un solo sitio).
// Para probarlo con un servidor falso: -PbalootvActualizacionesUrl=http://10.0.2.2:8765/latest.json (solo la debug
// acepta http).
val urlActualizaciones: String = providers.gradleProperty("balootvActualizacionesUrl").orNull?.trim()?.takeIf { it.isNotEmpty() }
    ?: "https://api.github.com/repos/balootvapp/balootv-movil/releases/latest"

// Recursos que no viven en Git (iconos y banner grandes), si existen en el ordenador.
val assetsExternos = File(System.getProperty("user.home"), ".balootv/assets")

android {
    namespace = "app.balootv.movil"
    compileSdk = 36

    defaultConfig {
        // La app pública: un id sin nombres propios. El paquete del código sigue siendo app.balootv.movil.
        applicationId = "app.balootv.movil"
        minSdk = 26
        targetSdk = 36
        versionCode = 39
        versionName = "1.4.0"

        androidResources.localeFilters += listOf("es")

        buildConfigField("String", "TMDB_API_KEY", cadenaBuildConfig(propiedad("TMDB_API_KEY")))
        buildConfigField("String", "TRAKT_CLIENT_ID", cadenaBuildConfig(propiedad("TRAKT_CLIENT_ID")))
        buildConfigField("String", "TRAKT_REDIRECT_URI", cadenaBuildConfig(propiedad("TRAKT_REDIRECT_URI", "http://localhost")))
        // La app de SIMKL (AUTH V2, sin secreto). Vacío: SIMKL sale como no disponible.
        buildConfigField("String", "SIMKL_CLIENT_ID", cadenaBuildConfig(propiedad("SIMKL_CLIENT_ID")))
        // TorBox no va aquí: cada uno escribe su clave en la app.
        buildConfigField("String", "ACTUALIZACIONES_URL", cadenaBuildConfig(urlActualizaciones))
        buildConfigField("String", "ORIGENES", cadenaBuildConfig(origenesLocales))
    }

    signingConfigs {
        create("release") {
            val almacen = propiedad("BALOOTV_MOVIL_RELEASE_STORE_FILE")
            if (almacen.isNotEmpty()) storeFile = file(almacen)
            storePassword = propiedad("BALOOTV_MOVIL_RELEASE_STORE_PASSWORD")
            keyAlias = propiedad("BALOOTV_MOVIL_RELEASE_KEY_ALIAS", "balootvmovil")
            keyPassword = propiedad("BALOOTV_MOVIL_RELEASE_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            // Convive en el mismo aparato con la firmada.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Una sola APK para los ARM de 64 y de 32 bits (móviles y tablets viejos); el emulador (x86_64) usa la debug.
            ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    sourceSets["main"].apply {
        if (assetsExternos.isDirectory) assets.srcDir(assetsExternos)
    }
    // La carpeta compartida trae las fuentes de la tele: aquí se dejan fuera, la letra del móvil es Google Sans Flex (Cristal).
    androidResources.ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~:!<dir>fuentes"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

// El motor de reproducción son los AAR de la tele (Media3 1.8.0 de Nuvio, app/libs): fuera los mismos módulos de Maven,
// como en la app de Android TV.
configurations.all {
    exclude(group = "androidx.media3", module = "media3-exoplayer")
    exclude(group = "androidx.media3", module = "media3-common")
    exclude(group = "androidx.media3", module = "media3-datasource")
    exclude(group = "androidx.media3", module = "media3-datasource-okhttp")
    exclude(group = "androidx.media3", module = "media3-exoplayer-hls")
    exclude(group = "androidx.media3", module = "media3-extractor")
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.haze)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    // La tarea única de subida a Trakt, con sus dependencias inyectadas por Hilt.
    implementation(libs.work.runtime.ktx)
    implementation(libs.hilt.work)
    ksp(libs.hilt.androidx.compiler)

    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)
    implementation(libs.okhttp)

    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.androidx.browser)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":cerebro"))

    // Reproductor: los AAR del motor de la tele (con el decodificador ffmpeg para DTS, E-AC-3 y TrueHD) y lo demás
    // de Media3 de Maven. Guava, media3-database y annotation-experimental los piden los AAR y no los traen.
    implementation(files(
        "libs/lib-common-release.aar",
        "libs/lib-datasource-release.aar",
        "libs/lib-datasource-okhttp-release.aar",
        "libs/lib-exoplayer-release.aar",
        "libs/lib-exoplayer-hls-release.aar",
        "libs/lib-extractor-release.aar",
        "libs/lib-decoder-ffmpeg-release.aar",
    ))
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.decoder)
    implementation(libs.media3.container)
    implementation(libs.media3.database)
    implementation(libs.guava)
    implementation(libs.androidx.annotation.experimental)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.sqlite.jdbc)
}
