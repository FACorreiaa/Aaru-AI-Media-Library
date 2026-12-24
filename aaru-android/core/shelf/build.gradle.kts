plugins {
    id("aaru.android.library")
    id("aaru.android.compose")
}

android {
    namespace = "app.aaru.shelf"
}

dependencies {
    api(project(":core:data"))
    api(project(":core:design"))
    // For @Inject on what a screen's view model is given.
    implementation(libs.javax.inject)
}
