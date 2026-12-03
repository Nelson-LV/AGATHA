import com.google.firebase.appdistribution.gradle.firebaseAppDistribution
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
    // Reads app/google-services.json (not committed), which must list both
    // com.hivend.agatha and com.hivend.agatha.debug.
    alias(libs.plugins.google.services)
    // Sube el APK de release a los testers: ./gradlew assembleRelease appDistributionUploadRelease
    alias(libs.plugins.firebase.appdistribution)
}

// Local, machine-specific secrets (never committed — see .gitignore). Falls back to an
// empty key so a fresh checkout still builds; the Mapa de Nodos screen only needs a real
// key once it switches from the current static mock-up to the live Maps SDK composable.
val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}
val mapsApiKey: String = localProperties.getProperty("MAPS_API_KEY", "")
// API de tablero del backend (solo lectura, sin autenticación). Se puede cambiar por máquina
// con AGATHA_API_BASE_URL en local.properties; termina en "/" como pide Retrofit.
val agathaApiBaseUrl: String =
    localProperties.getProperty("AGATHA_API_BASE_URL", "https://129.213.118.230/")

// Firma de release: el keystore vive FUERA del repositorio. Se lee de local.properties en
// cada máquina o de variables de entorno en el CI. Sin estos valores el release queda sin
// firmar (el debug sigue igual). Todas las versiones distribuidas deben usar el mismo
// keystore: con otra firma el celular rechaza la actualización y obliga a desinstalar,
// lo que borraría los registros offline aún no sincronizados.
fun releaseSecret(name: String): String? =
    localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }
val releaseStoreFile: String? = releaseSecret("RELEASE_STORE_FILE")

// Key de la app para el backend (encabezado X-API-Key, docs/MOBILE_AUTH_GUIDE.md). Es
// fija por build y NUNCA va en el repositorio: AGATHA_API_KEY en local.properties o en una
// variable de entorno (el CI la toma de los secrets AGATHA_API_KEY_QA / AGATHA_API_KEY_PROD).
// Sin ella la app compila y sale sin el encabezado: el backend lo acepta mientras la key no sea
// obligatoria; después responderá 401 y la app pedirá actualizarla.
val agathaApiKey: String = releaseSecret("AGATHA_API_KEY") ?: ""
if (agathaApiKey.isNotEmpty() && !Regex("[A-Za-z0-9_-]{43}").matches(agathaApiKey)) {
    throw GradleException(
        "AGATHA_API_KEY no tiene el formato de la key del backend (43 caracteres: letras, " +
            "números, - y _, sin comillas ni prefijo). Revisa local.properties o la variable de entorno.",
    )
}
val releaseSigningSecrets =
    listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")

// Un APK/AAB de release o QA sin la llave de release no sirve: Google Play lo rechaza y en el
// celular no actualiza la versión instalada. Si se pide uno sin la firma configurada, el build
// falla de entrada en vez de entregar un artefacto sin firmar. lint/test de release no lo piden.
val signedVariantTask = Regex("""(^|:)(assemble|bundle|appDistributionUpload)(Release|Qa)$""")
val missingSigningSecrets = releaseSigningSecrets.filter { releaseSecret(it) == null }
if (missingSigningSecrets.isNotEmpty() && gradle.startParameter.taskNames.any { signedVariantTask.containsMatchIn(it) }) {
    throw GradleException(
        "Falta la firma de release (${missingSigningSecrets.joinToString()}). Configúrala en " +
            "local.properties o en variables de entorno: ver docs/PUBLICACION_GOOGLE_PLAY.md.",
    )
}
if (agathaApiKey.isEmpty() && gradle.startParameter.taskNames.any { signedVariantTask.containsMatchIn(it) }) {
    logger.warn(
        "AGATHA_API_KEY no está configurada: esta build saldrá sin la key del backend y recibirá " +
            "401 cuando la key sea obligatoria. Ver docs/MOBILE_AUTH_GUIDE.md.",
    )
}

// versionCode = número de commits de la rama: crece solo en cada versión y permite que el
// celular acepte la nueva como actualización. En el CI el checkout debe traer el historial
// completo (fetch-depth: 0); si git no está disponible se usa 1.
val gitCommitCount: Int = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrDefault(1)

// Notas de la versión QA (rama develop, grupo equipo-desarrollo): los títulos de los últimos
// commits. El equipo no necesita más; las notas para técnicos se escriben a mano.
val qaReleaseNotes: String = runCatching {
    providers.exec { commandLine("git", "log", "-10", "--no-merges", "--format=- %s") }
        .standardOutput.asText.get().trim()
}.getOrDefault("").ifEmpty { "Versión QA de develop." }

android {
    namespace = "com.hivend.agatha"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hivend.agatha"
        // Android 13 (API 33) is the pilot's minimum supported OS: it is also the first
        // version with the native Photo Picker, which HE-06 relies on for gallery access
        // without a runtime storage permission.
        minSdk = 33
        targetSdk = 36
        versionCode = gitCommitCount
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resValue("string", "google_maps_key", mapsApiKey)
        buildConfigField("String", "AGATHA_API_BASE_URL", "\"$agathaApiBaseUrl\"")
        buildConfigField("String", "AGATHA_API_KEY", "\"$agathaApiKey\"")
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseSecret("RELEASE_STORE_PASSWORD")
                keyAlias = releaseSecret("RELEASE_KEY_ALIAS")
                keyPassword = releaseSecret("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // Firebase App Distribution. Las notas que ven los testers salen de
            // distribution/release-notes.txt: actualízalo antes de cada subida.
            firebaseAppDistribution {
                artifactType = "APK"
                groups = "tecnicos-piloto"
                releaseNotesFile = rootProject.file("distribution/release-notes.txt").path
            }
        }
        // Igual al release (R8 y firma oficial) pero como otra app: "AGATHA QA", que convive
        // en el celular con la de los técnicos. Sale de develop para el equipo del proyecto:
        // ./gradlew assembleQa appDistributionUploadQa
        create("qa") {
            initWith(getByName("release"))
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
            matchingFallbacks += "release"
            signingConfigs.findByName("release")?.let { signingConfig = it }
            firebaseAppDistribution {
                artifactType = "APK"
                groups = "equipo-desarrollo"
                releaseNotes = qaReleaseNotes
            }
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Genera el locale_config a partir de res/values(-en): habilita el selector de idioma por
    // app de Android 13+. El idioma por defecto (res/values) es español, ver res/resources.properties.
    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    jvmToolchain(17)
}

// Room exports each schema version as JSON (committed) so migrations can be written and tested.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // Compose BOM aligns every androidx.compose.* artifact to one tested version set.
    implementation(platform(libs.compose.bom))
    androidTestImplementation(platform(libs.compose.bom))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.navigation.compose)

    // Dependency injection (see docs/ARQUITECTURA_Y_DISENO.md — patrón Singleton + Inyección de Dependencias)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Persistence for the offline-first flow (HE-07): AgathaDatabase in data/local, one
    // subpackage per feature (see docs/ARQUITECTURA_Y_DISENO.md § 1).
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Background sync of the outbound queue (HE-07): WorkManager with Hilt-injected workers.
    implementation(libs.work.runtime.ktx)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Networking against the AGATHA central API (HE-04, HE-07): NetworkModule in data/remote,
    // one subpackage per API (see docs/ARQUITECTURA_Y_DISENO.md § 1).
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization.converter)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Camera capture for field evidence (HE-06).
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)

    // Sensor node map (HE-08): com.google.maps.android:maps-compose is declared in the
    // version catalog for the future live-map integration but NOT applied yet — its current
    // release compiles against API 37 and needs AGP 9.1+ (confirmed by a failed build against
    // our AGP 8.13.2 toolchain). The Mapa de Nodos screen renders a static Canvas mock-up
    // today; see docs/ARQUITECTURA_Y_DISENO.md § "Mapa de nodos: mock-up vs. SDK real".

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.datastore.preferences)

    // Alert push notifications (HE-04) through Firebase Cloud Messaging.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.room.testing)

    //Map osmdroid
    implementation(libs.osmdroid.android)
}
