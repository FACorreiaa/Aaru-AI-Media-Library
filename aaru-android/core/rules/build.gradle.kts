plugins {
    id("aaru.kotlin.jvm")
    id("aaru.coverage")
}

kotlin {
    explicitApi()
}

kover {
    reports.verify.rule {
        minBound(90)
    }
}

// The AaruCore rules the clients use, on the generated types: no Android, no network, no text.
dependencies {
    api(project(":core:api-generated"))

    testImplementation(libs.junit)
}
