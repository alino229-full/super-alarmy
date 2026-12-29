import java.util.Properties

plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

val internalBuild = providers.environmentVariable("SUPER_ALARMY_INTERNAL_BUILD").orNull == "true"
val signingProperties = Properties()
val signingFile = rootProject.file("key.properties")
if (!internalBuild && signingFile.isFile) {
    signingFile.inputStream().use { signingProperties.load(it) }
}
val releaseConfigured = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !signingProperties.getProperty(it).isNullOrBlank() }

android {
    namespace = "app.superalarmy.super_alarmy"
    compileSdk = 37
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "app.superalarmy"
        minSdk = 26
        targetSdk = 37
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseConfigured) {
            create("production") {
                storeFile = rootProject.file(signingProperties.getProperty("storeFile"))
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = when {
                internalBuild -> signingConfigs.getByName("debug")
                releaseConfigured -> signingConfigs.getByName("production")
                else -> null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    androidResources {
        noCompress += "tflite"
        noCompress += "task"
    }
}

if (!internalBuild && !releaseConfigured) {
    tasks.matching { it.name == "preReleaseBuild" }.configureEach {
        doFirst {
            throw GradleException(
                "Signature absente ou incomplète. Renseignez android/key.properties " +
                    "(storeFile, storePassword, keyAlias, keyPassword). " +
                    "Pour un essai interne uniquement, définissez SUPER_ALARMY_INTERNAL_BUILD=true.",
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    val cameraXVersion = "1.6.1"
    implementation("androidx.camera:camera-camera2:$cameraXVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
    implementation("androidx.camera:camera-view:$cameraXVersion")
    implementation("com.google.mediapipe:tasks-vision:0.10.35")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    // Localisation de l'objet avant recadrage : le modèle de base est embarqué dans la
    // bibliothèque, aucune connexion ni ressource supplémentaire n'est nécessaire.
    implementation("com.google.mlkit:object-detection:17.0.2")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
