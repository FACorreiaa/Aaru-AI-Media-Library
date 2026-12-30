plugins {
    id("aaru.android.library")
    id("aaru.android.compose")
    id("aaru.hilt")
}

android {
    namespace = "app.aaru.shelf"
}

dependencies {
    api(project(":core:data"))
    api(project(":core:design"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(project(":core:testing"))
}
