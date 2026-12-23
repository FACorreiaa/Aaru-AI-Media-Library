plugins {
    id("aaru.kotlin.jvm")
}

kotlin {
    explicitApi()
}

// What every module's tests share. Never a dependency of code that ships.
dependencies {
    api(project(":core:api"))
    api(libs.junit)
    api(libs.okhttp.mockwebserver)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
}
