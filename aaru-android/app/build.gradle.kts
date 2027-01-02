plugins {
    id("aaru.android.application")
    id("aaru.android.compose")
    id("aaru.hilt")
    id("aaru.screenshots")
    id("aaru.serialization")
}

android {
    namespace = "app.aaru"

    defaultConfig {
        applicationId = "com.fernandocorreia.aaru"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    // One backend, as the Apple app: dev talks to a server on this machine, beta and prod to
    // production. Beta installs beside prod under its own id, like TestFlight's build.
    flavorDimensions += "channel"
    productFlavors {
        create("dev") {
            dimension = "channel"
            applicationIdSuffix = ".beta"
            buildConfigField("String", "API_URL", "\"http://10.0.2.2:8080/\"")
        }
        create("beta") {
            dimension = "channel"
            applicationIdSuffix = ".beta"
            buildConfigField("String", "API_URL", "\"https://api.aaruapp.com/\"")
        }
        create("prod") {
            dimension = "channel"
            buildConfigField("String", "API_URL", "\"https://api.aaruapp.com/\"")
        }
    }

    // What installs beside the App one says so on its icon.
    sourceSets {
        listOf("dev", "beta").forEach { getByName(it).res.directories.add("src/prerelease/res") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(project(":core:api"))
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(project(":core:rules"))
    implementation(project(":feature:assistant"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:discover"))
    implementation(project(":feature:firstrun"))
    implementation(project(":feature:home"))
    implementation(project(":feature:imports"))
    implementation(project(":feature:library"))
    implementation(project(":feature:lists"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:share"))
    implementation(project(":feature:sports"))
    implementation(project(":feature:title"))
    implementation(project(":feature:welcome"))
    implementation(project(":widgets"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.compose.material3.adaptive.navigation.suite)
    implementation(libs.kotlinx.coroutines.android)
}

// ModuleBoundaryTest reads every module's sources, so a change in any of them runs it again.
tasks.withType<Test>().configureEach {
    inputs
        .files(fileTree(rootDir) { include("*/src/main/kotlin/**/*.kt", "*/*/src/main/kotlin/**/*.kt") })
        .withPropertyName("everyModulesSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
