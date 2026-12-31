plugins {
    id("aaru.android.library")
    id("aaru.android.compose")
    id("aaru.hilt")
    id("aaru.screenshots")
}

android {
    namespace = "app.aaru.widgets"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.glance.appwidget.testing)
    testImplementation(libs.androidx.work.testing)
}
