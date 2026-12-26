plugins {
    id("com.android.application") version "8.11.2" apply false
    id("com.android.library") version "8.11.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.21" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.21" apply false
    id("org.jetbrains.compose") version "1.7.3" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
    // Code-style gate (ktlint). Version pinned deliberately: bumping it lands
    // new rules as a separate, reviewable cleanup commit instead of silently
    // breaking CI. Tasks run only on demand / in the Lint workflow.
    id("org.jlleitschuh.gradle.ktlint") version "15.0.1" apply false
}

// Wire ktlint into every module that owns Kotlin sources.
//
// The plugin is opt-in (`-Pktlint`, used by the Lint workflow): it drags a
// newer Kotlin compiler into the buildscript classpath, and the Android lint
// of AGP 8.7 is built against the older analysis API, so the release build
// must not see it.
subprojects {
    if (name == "shared" || name == "app" || name == "desktop-app") {
        if (providers.gradleProperty("ktlint").isPresent) {
            apply(plugin = "org.jlleitschuh.gradle.ktlint")
            // Compose generates resource accessors under build/generated: they are
            // machine-written (Font0, Res, ActualResourceCollectors) and would fail
            // the naming rules, so they must stay out of the style gate.
            extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension>("ktlint") {
                filter {
                    exclude { it.file.path.replace('\\', '/').contains("/build/generated/") }
                }
                // Advisory mode: the codebase predates ktlint and is not formatted
                // yet, so style findings are reported (and uploaded as artifacts)
                // but must not block CI. Making the gate strict is a separate,
                // dedicated cleanup: run `gradlew ktlintFormat -Pktlint` and commit it.
                ignoreFailures = true
            }
        }
    }
}

val verifyReleaseMetadata = tasks.register<Exec>("verifyReleaseMetadata") {
    group = "verification"
    description = "Verify the shared release version, Android code, notes and optional release tag"
    val releaseTag = providers.gradleProperty("releaseTag")
    inputs.file(layout.projectDirectory.file("gradle.properties"))
    inputs.file(layout.projectDirectory.file("RELEASE_NOTES.md"))
    inputs.file(layout.projectDirectory.file("scripts/release_metadata.py"))
    inputs.property("releaseTag", releaseTag.orElse(""))
    val defaultPython = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "python" else "python3"
    val python = providers.environmentVariable("PYTHON").orElse(defaultPython)
    commandLine(python.get(), "-I", "scripts/release_metadata.py", "check", "--root", layout.projectDirectory.asFile.absolutePath)
    if (releaseTag.isPresent) args("--tag", releaseTag.get())
}

subprojects {
    tasks.matching {
        it.name.startsWith("assemble") || it.name.startsWith("package") ||
            it.name == "createDistributable" || it.name == "createReleaseDistributable"
    }.configureEach {
        dependsOn(verifyReleaseMetadata)
    }
}

tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}
