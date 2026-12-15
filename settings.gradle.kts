pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "MetroReader"
include(":app")
include(":core:vfs")
include(":core:text")
include(":core:highlight")
include(":core:outline")
include(":core:design")
include(":data")
include(":feature:library")
include(":feature:tree")
include(":feature:reader")
include(":feature:handsfree")
include(":feature:markdown")
