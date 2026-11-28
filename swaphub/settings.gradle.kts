pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "SwapApps"
include(":browser", ":gallery", ":music", ":notes", ":calculator", ":files", ":calendar", ":clock", ":camera")
