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

rootProject.name = "okdownload-root"

include(":okdownload", ":process", ":okhttp", ":sqlite", ":kotlin", ":filedownloader", ":sample")

project(":process").projectDir = file("okdownload-process")
project(":okhttp").projectDir = file("okdownload-connection-okhttp")
project(":sqlite").projectDir = file("okdownload-breakpoint-sqlite")
project(":kotlin").projectDir = file("okdownload-kotlin-enhance")
project(":filedownloader").projectDir = file("okdownload-filedownloader")
