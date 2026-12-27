plugins {
    kotlin("multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

abstract class GenerateBuildVersion : DefaultTask() {
    @get:Input
    abstract val releaseVersion: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val version = releaseVersion.get()
        require(Regex("[0-9]+\\.[0-9]+\\.[0-9]+").matches(version)) { "Invalid releaseVersion" }
        val source = outputDirectory.file("com/matrix/messenger/build/BuildVersion.kt").get().asFile
        source.parentFile.mkdirs()
        source.writeText("package com.matrix.messenger.build\n\nobject BuildVersion {\n    const val NAME = \"$version\"\n}\n")
    }
}

val generateBuildVersion = tasks.register<GenerateBuildVersion>("generateBuildVersion") {
    releaseVersion.set(providers.gradleProperty("releaseVersion"))
    outputDirectory.set(layout.buildDirectory.dir("generated/buildVersion/commonMain"))
}

kotlin {
    compilerOptions {
        // Trixnity 5 store APIs use Kotlin context parameters for write transactions.
        freeCompilerArgs.add("-Xcontext-parameters")
    }

    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    jvm("desktop")

    sourceSets {
        commonMain {
            kotlin.srcDir(generateBuildVersion.map { it.outputDirectory })
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.components.resources)
            implementation(compose.ui)

            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.9.1")

            // Navigation Compose (KMP)
            implementation("org.jetbrains.androidx.navigation:navigation-compose:2.9.2")

            // Lifecycle ViewModel Compose (KMP)
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.6")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.6")

            // Koin
            implementation("io.insert-koin:koin-core:4.2.2")
            implementation("io.insert-koin:koin-compose:4.2.2")
            implementation("io.insert-koin:koin-compose-viewmodel:4.2.2")
            implementation("io.insert-koin:koin-compose-viewmodel-navigation:4.2.2")

            // The local Matrix API of the bot: the program of the bot talks to the client.
            implementation("io.ktor:ktor-server-core:3.5.2")
            implementation("io.ktor:ktor-server-cio:3.5.2")

            // Trixnity Matrix SDK
            val trixnityVersion = "5.13.1-SNAPSHOT.CI-20261218.135945"
            implementation("de.connect2x.trixnity:trixnity-client:$trixnityVersion")
            implementation("de.connect2x.trixnity:trixnity-core:$trixnityVersion")
            implementation("de.connect2x.trixnity:trixnity-client-repository-room:$trixnityVersion")
            implementation("de.connect2x.trixnity:trixnity-client-cryptodriver-vodozemac:$trixnityVersion")

            // Room 3 storage backend (used by trixnity-client-repository-room)
            implementation("androidx.room3:room3-runtime:3.0.3")
            implementation("androidx.sqlite:sqlite-bundled:2.7.1")

            // Ktor (required by Trixnity)
            implementation("io.ktor:ktor-client-core:3.6.3")
            implementation("io.ktor:ktor-client-okhttp:3.5.2")
            // @Resource endpoint annotations for custom Matrix endpoints (user reports)
            implementation("io.ktor:ktor-resources:3.5.2")

            // Coil 3 (KMP image loading)
            implementation("io.coil-kt.coil3:coil-compose:3.4.0")
            implementation("io.coil-kt.coil3:coil-network-okhttp:3.4.0")

            // DataStore Preferences (KMP)
            implementation("androidx.datastore:datastore-preferences:1.1.1")

            // Logging (Trixnity 5 logs through lognity)
            implementation("de.connect2x.lognity:lognity-api:2.2.0")
            implementation("de.connect2x.lognity:lognity-core:2.2.0")
        }

        androidMain.dependencies {
            implementation("io.insert-koin:koin-android:4.2.2")
            implementation("io.insert-koin:koin-androidx-compose:4.2.2")
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.work:work-runtime-ktx:2.12.0")
            implementation("com.github.UnifiedPush:android-connector:2.4.0")

            // WebRTC engine (webrtc-sdk build of Google WebRTC) for VoIP calls.
            // The build carries LiveKit's frame cryptor, which encrypts the media
            // of a call the way Element Call does (MSC4195).
            implementation("io.github.webrtc-sdk:android:150.7871.10")
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)

                // Voice playback on desktop: Ogg/Opus demux + pure-Java Opus decoder
                implementation("org.gagravarr:vorbis-java-core:0.8")
                implementation("io.github.jaredmdobson:concentus:1.0.2")

                // Dispatchers.Main provider on JVM (viewModelScope, UI events)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")

                // WebRTC engine (VoIP calls on Desktop): JNI bindings + per-platform natives
                implementation("dev.onvoid.webrtc:webrtc-java:1.0.2")
                implementation("dev.onvoid.webrtc:webrtc-java:1.0.2:windows-x86_64@jar")
                implementation("dev.onvoid.webrtc:webrtc-java:1.0.2:linux-x86_64@jar")
                implementation("dev.onvoid.webrtc:webrtc-java:1.0.2:macos-x86_64@jar")
                implementation("dev.onvoid.webrtc:webrtc-java:1.0.2:macos-aarch64@jar")
            }
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
            // The mock engine answers the HTTP requests of the local API without
            // a server: the answers of the homeserver can be tested as they are.
            implementation("io.ktor:ktor-client-mock:3.5.2")
        }
    }
}

android {
    namespace = "com.matrix.messenger.shared"
    compileSdk = 37
    buildToolsVersion = "36.0.0"
    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<Test>().configureEach {
    // LiveKitLocalServerTest needs a livekit-server binary and is skipped without it:
    //   gradle ... -Dmatrixtalk.livekitServer=<path to livekit-server>
    System.getProperty("matrixtalk.livekitServer")?.let { systemProperty("matrixtalk.livekitServer", it) }
}
