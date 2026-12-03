pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://reposilite.slne.dev/public")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    // Must equal `surf-api-gradle-plugin` in gradle/libs.versions.toml (this block cannot read it).
    id("dev.slne.surf.api.gradle.settings") version "2.5.3"
}

rootProject.name = "surf-core"

/**
 * Projects carry their artifact names (`surf-core-*`) while living in short directories.
 */
fun module(name: String, directory: String) {
    include(name)
    project(name).projectDir = file(directory)
}

// Published API; other plugins pin surf-core-api-* in their own version catalogs (README, "Installation")
module(":surf-core-api-common", "api/common")
module(":surf-core-api-paper", "api/paper")
module(":surf-core-api-velocity", "api/velocity")
module(":surf-core-api-minestom", "api/minestom")

// Logs, metrics and error reporting, independent of surf-core (meant to move to surf-api, see
// docs/monitoring.md). Published: its public API (dev.slne.surf.monitoring.api) is part of the
// surf-core API other plugins compile against.
module(":surf-core-monitoring", "monitoring")

// The translation engine. Published: plugins check their own text files with it in their tests
// (docs/translations.md, "Texts of other plugins").
module(":surf-core-i18n", "i18n")

// Shared implementation
module(":surf-core-core-common", "core/core-common")
module(":surf-core-core-client", "core/core-client")

// Plugins, microservices and the launcher
module(":surf-core-paper", "runtime/paper")
module(":surf-core-minestom", "runtime/minestom")
module(":surf-core-velocity", "runtime/velocity")
module(":surf-core-microservice", "runtime/microservice")
module(":surf-core-placeholder-expansion", "runtime/placeholder-expansion")
module(":surf-core-launcher-api", "runtime/launcher-api")
module(":surf-core-launcher-server", "runtime/launcher")
