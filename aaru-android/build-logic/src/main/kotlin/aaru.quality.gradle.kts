// Format (ktlint through Spotless), static analysis (detekt) and locked dependency versions, the
// same for every module. Generated sources are checked for staleness, never for style.
import io.gitlab.arturbosch.detekt.Detekt
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    id("com.diffplug.spotless")
    id("io.gitlab.arturbosch.detekt")
}

// What each classpath resolved to is in the module's gradle.lockfile, transitive packages included.
// After changing a version, see "Changing a dependency" in README.md.
configurations.matching { it.name.endsWith("Classpath") }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

spotless {
    kotlin {
        target("src/**/*.kt")
        targetExclude("src/generated/**", "**/*.gen.kt")
        ktlint(libs.findVersion("ktlint").get().requiredVersion)
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint(libs.findVersion("ktlint").get().requiredVersion)
    }
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    parallel = true
    config.setFrom(rootProject.file("config/detekt.yml"))
    source.setFrom("src/main/kotlin", "src/test/kotlin", "src/androidTest/kotlin")
}

dependencies {
    "detektPlugins"(libs.findLibrary("detekt-compose-rules").get())
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = "17"
    exclude("**/generated/**", "**/*.gen.kt")
}

// A failure says why in the log too. What it leaves out is in the test results CI keeps.
tasks.withType<Test>().configureEach {
    testLogging.exceptionFormat = TestExceptionFormat.FULL
}
