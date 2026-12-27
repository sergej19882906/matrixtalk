import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvm("desktop")

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(project(":shared"))
                implementation(compose.runtime)
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
                implementation("io.insert-koin:koin-core:4.2.2")
                implementation("io.insert-koin:koin-compose:4.2.2")
                implementation("org.jetbrains.androidx.navigation:navigation-compose:2.9.2")
                implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.6")
                implementation("io.coil-kt.coil3:coil-compose:3.4.0")
                // SLF4J binding for any JVM libraries that still log through SLF4J.
                implementation("org.slf4j:slf4j-simple:2.0.20")
            }
        }
    }
}

tasks.register<JavaExec>("loginSmokeTest") {
    group = "verification"
    description = "Temporary smoke test: desktop login path against matrix.org"
    mainClass.set("com.matrix.messenger.LoginSmokeTestKt")
    classpath = configurations["desktopRuntimeClasspath"] + files(tasks.named("desktopJar"))
}

// Trixnity 5 logs through lognity (configured in shared Logging.kt); the level
// can be overridden with -Dlognity.default.level=DEBUG or -Plognity.default.level=DEBUG.
val lognityLevel = providers.systemProperty("lognity.default.level")
    .orElse(providers.gradleProperty("lognity.default.level"))
    .orElse("INFO")

tasks.withType<JavaExec>().configureEach {
    jvmArgs("-Dlognity.default.level=${lognityLevel.get()}")
}

// These JVM args apply to the Compose Desktop run task and packaged builds.
compose.desktop.application {
    jvmArgs.addAll(listOf("-Dlognity.default.level=${lognityLevel.get()}"))
}

tasks.register<JavaExec>("engineSmokeTest") {
    group = "verification"
    description = "Temporary smoke test: desktop WebRTC engine init + local offer"
    mainClass.set("com.matrix.messenger.EngineSmokeTestKt")
    classpath = configurations["desktopRuntimeClasspath"] + files(tasks.named("desktopJar"))
}

/**
 * Runs the smoke test in a module-limited runtime (no jdk.unsupported ->
 * sun.misc.Unsafe unavailable), reproducing the desktop installer runtime
 * where DataStore's protobuf dependency used to crash session saving.
 */
tasks.register<JavaExec>("loginSmokeTestNoUnsafe") {
    group = "verification"
    description = "Smoke test against packaged ProGuard jars without jdk.unsupported (no sun.misc.Unsafe)"
    mainClass.set("com.matrix.messenger.LoginSmokeTestKt")
    dependsOn("createDistributable")
    val packagedRoot = file("$buildDir/compose/binaries/main/app")
    // Jars are discovered recursively because package layouts differ between operating systems.
    // Native libraries/resources use the known Compose directories for each supported layout.
    val packagedNativeDirs = listOf(
        packagedRoot,
        packagedRoot.resolve("MatrixTalk/app"),
        packagedRoot.resolve("MatrixTalk/lib"),
        packagedRoot.resolve("MatrixTalk/lib/app"),
        packagedRoot.resolve("MatrixTalk.app/Contents/app"),
        packagedRoot.resolve("MatrixTalk.app/Contents/MacOS"),
        packagedRoot.resolve("MatrixTalk.app/Contents/Resources"),
        packagedRoot.resolve("MatrixTalk.app/Contents/Resources/app"),
        packagedRoot.resolve("MatrixTalk.app/Contents/Frameworks"),
    )
    classpath = files(packagedNativeDirs) + fileTree(packagedRoot) { include("**/*.jar") }
    jvmArgs("-Djava.library.path=${packagedNativeDirs.joinToString(File.pathSeparator) { it.absolutePath }}")
    val currentJavaHome = org.gradle.internal.jvm.Jvm.current().javaHome
    jvmArgs(
        "--module-path", File(currentJavaHome, "jmods").absolutePath,
        "--limit-modules", "java.base,java.logging,java.net.http,jdk.crypto.ec,jdk.crypto.cryptoki"
    )
}

compose.desktop {
    application {
        mainClass = "com.matrix.messenger.MainKt"

        buildTypes.release.proguard {
            // Keep Coil's network fetcher + ServiceLoader registration,
            // okhttp/okio — without this, packaged builds lose image loading.
            configurationFiles.from(project.file("proguard-desktop.pro"))
        }

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Dmg)

            packageName = "MatrixTalk"
            packageVersion = providers.gradleProperty("releaseVersion").get()

            windows {
                menuGroup = "Matrix Talk"
                upgradeUuid = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
                dirChooser = true
                iconFile.set(project.file("icons/windows.ico"))
            }

            linux {
                debMaintainer = "MatrixTalk maintainers <sergej19882906@users.noreply.github.com>"
                menuGroup = "Network;Chat;"
                iconFile.set(project.file("icons/linux.png"))
            }

            macOS {
                packageBuildVersion = providers.gradleProperty("releaseVersion").get()
                bundleID = "com.matrix.messenger"
                dockName = "MatrixTalk"
                iconFile.set(project.file("icons/macos.icns"))
                signing {
                    sign.set(providers.environmentVariable("MATRIX_MAC_SIGN").map { it.toBooleanStrict() }.orElse(false))
                    identity.set(providers.environmentVariable("MATRIX_MAC_IDENTITY"))
                    keychain.set(providers.environmentVariable("MATRIX_MAC_KEYCHAIN"))
                }
            }
        }
    }
}
