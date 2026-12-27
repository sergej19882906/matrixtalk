import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties()
val localPropsFile = rootProject.file("local.properties")
if (localPropsFile.exists()) {
    localPropsFile.inputStream().use { stream -> localProps.load(stream) }
}

android {
    namespace = "com.matrix.messenger"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    signingConfigs {
        create("release") {
            val keystoreFileName = localProps.getProperty("keystore.file")
            if (keystoreFileName != null) {
                storeFile = rootProject.file(keystoreFileName)
                storePassword = localProps.getProperty("keystore.password")
                keyAlias = localProps.getProperty("keystore.alias")
                keyPassword = localProps.getProperty("key.password")
            }
        }
    }

    defaultConfig {
        applicationId = "com.matrix.messenger"
        manifestPlaceholders["ntfyBaseUrl"] = providers.gradleProperty("ntfyBaseUrl").getOrElse("")
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("androidVersionCode").get().toInt()
        versionName = providers.gradleProperty("releaseVersion").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))

    implementation("androidx.core:core-ktx:1.15.0")

    // UnifiedPush: instant push without Google services (configured ntfy distributor only)
    implementation("com.github.UnifiedPush:android-connector:2.4.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.6")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose (needed for Activities that use setContent)
    // Matches CMP 1.13.0: Android runtime/ui 1.13.0 and material3 1.5.0.
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.navigation:navigation-compose:2.9.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.6")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // WorkManager (Configuration.Provider in MatrixMessengerApp; default initializer is disabled in the manifest)
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // Koin for Android
    implementation("io.insert-koin:koin-android:4.2.2")
    implementation("io.insert-koin:koin-androidx-compose:4.2.2")

    // Accompanist Permissions (for CallActivity)
    implementation("com.google.accompanist:accompanist-permissions:0.37.3")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
