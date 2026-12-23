plugins {
    id("aaru.kotlin.jvm")
    id("aaru.serialization")
    id("aaru.coverage")
}

kotlin {
    explicitApi()
}

dependencies {
    api(project(":core:api-generated"))
    api(libs.okhttp)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp.sse)

    testImplementation(project(":core:testing"))
}
