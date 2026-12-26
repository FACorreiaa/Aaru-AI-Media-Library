plugins {
    id("aaru.android.library")
    id("aaru.android.compose")
    id("aaru.hilt")
    id("aaru.screenshots")
}

android {
    namespace = "app.aaru.feature.imports"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(project(":core:shelf"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(project(":core:testing"))
}
