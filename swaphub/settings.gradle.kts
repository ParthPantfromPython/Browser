pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "SwapApps"
include(":calculator", ":camera", ":notes", ":calendar", ":clock", ":files", ":gallery", ":music", ":hub")
