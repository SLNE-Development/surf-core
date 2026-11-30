// Standalone build: a tiny Paper plugin that throws on purpose, for the error reporting test
// (docs/error-reporting.md). NOT part of the plugin build in the repository root.
rootProject.name = "surf-error-dummy"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}
