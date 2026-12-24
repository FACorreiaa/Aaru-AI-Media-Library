// Screenshot tests on the JVM (Roborazzi over Robolectric), for a Compose module. The pictures in
// src/test/screenshots are committed: record them after a change you meant, verify in CI.
import com.android.build.api.dsl.CommonExtension

plugins {
    id("io.github.takahirom.roborazzi")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

extensions.configure<CommonExtension>("android") {
    testOptions.unitTests.isIncludeAndroidResources = true
}

roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
}

dependencies {
    "testImplementation"(libs.findLibrary("junit").get())
    "testImplementation"(libs.findLibrary("robolectric").get())
    "testImplementation"(libs.findLibrary("roborazzi").get())
    "testImplementation"(libs.findLibrary("roborazzi-compose").get())
    "testImplementation"(platform(libs.findLibrary("compose-bom").get()))
    "testImplementation"(libs.findLibrary("compose-ui-test-junit4").get())
    "debugImplementation"(libs.findLibrary("compose-ui-test-manifest").get())
}
