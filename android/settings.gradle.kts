pluginManagement {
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

rootProject.name = "AURA"
include(":app")
include(":core:common")
include(":core:design-system")
include(":core:database")
include(":core:security")
include(":core:network")
include(":core:voice")
include(":core:notifications")
include(":feature:onboarding")
include(":feature:dashboard")
include(":feature:assistant")
include(":feature:progress")
include(":feature:learning")
include(":feature:wellness")
include(":feature:food")
include(":feature:hydration")
include(":feature:exercise")
include(":feature:sleep")
include(":feature:schedule")
include(":feature:research")
include(":feature:settings")
