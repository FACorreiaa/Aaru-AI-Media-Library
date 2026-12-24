plugins {
    id("aaru.android.library")
    id("aaru.android.compose")
}

android {
    namespace = "app.aaru.design"
}

dependencies {
    // The words and art of each kind and status, which every feature shows.
    api(project(":core:rules"))
    implementation(libs.coil.compose)
}
