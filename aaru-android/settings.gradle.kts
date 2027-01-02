pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "aaru-android"

include(":app")
include(":core:api")
include(":core:api-generated")
include(":core:data")
include(":core:design")
include(":core:rules")
include(":core:shelf")
include(":core:testing")
include(":feature:assistant")
include(":feature:calendar")
include(":feature:discover")
include(":feature:firstrun")
include(":feature:home")
include(":feature:imports")
include(":feature:library")
include(":feature:lists")
include(":feature:search")
include(":feature:settings")
include(":feature:share")
include(":feature:sports")
include(":feature:title")
include(":feature:welcome")
include(":widgets")
