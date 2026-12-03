import dev.slne.surf.api.gradle.util.slneReleases

buildscript {
    repositories {
        gradlePluginPortal()
        maven("https://reposilite.slne.dev/public")
    }
    dependencies {
        classpath(libs.surf.api.gradle.plugin)
        classpath(libs.surf.microservice.gradle.plugin)
    }
    // The microservice plugin itself asks for surf-api-gradle-plugin:+, which would otherwise win
    // over the pin above as soon as a newer plugin is published.
    configurations.classpath {
        resolutionStrategy.force("dev.slne.surf.api:surf-api-gradle-plugin:${libs.versions.surf.api.gradle.plugin.get()}")
    }
}

/**
 * The pinned version of every house library (gradle/libs.versions.toml), by `group` or
 * `group:module`. surf-core's own modules (`dev.slne.surf.core`) are not in here.
 */
val houseLibraryVersions: Map<String, String> = mapOf(
    "dev.slne.surf.api" to libs.versions.surf.api.asProvider().get(),
    "dev.slne.surf.api:surf-api-gradle-plugin" to libs.versions.surf.api.gradle.plugin.get(),
    "dev.slne.surf.microservice" to libs.versions.surf.microservice.get(),
    "dev.slne.surf.redis" to libs.versions.surf.redis.get(),
    "dev.slne.surf.rabbitmq" to libs.versions.surf.rabbitmq.get(),
    "dev.slne.surf:surf-database-r2dbc" to libs.versions.surf.database.r2dbc.get(),
    "dev.slne.surf.punish" to libs.versions.surf.punish.get(),
)

allprojects {
    group = "dev.slne.surf.core"

    // The surf Gradle plugins add surf-api, surf-redis, surf-rabbitmq, surf-database-r2dbc and
    // surf-microservice with `+` / `2.+` (also on the ksp configurations). Every such request is
    // pinned to the catalog, so a build is reproducible and the plugin jars and the microservice
    // image of one release are built against the same libraries. A dynamic house-library request
    // without a pin fails the build instead of silently taking the newest version.
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            val group = requested.group
            if (!group.startsWith("dev.slne.surf") || group == "dev.slne.surf.core") return@eachDependency
            val version = requested.version.orEmpty()
            val dynamic = version.isEmpty() || version.endsWith("+") || version.startsWith("latest.") ||
                version.startsWith("[") || version.startsWith("(") || version.startsWith("]")
            if (!dynamic) return@eachDependency

            val pinned = houseLibraryVersions["$group:${requested.name}"] ?: houseLibraryVersions[group]
                ?: throw GradleException(
                    "$group:${requested.name}:$version is requested with a dynamic version and has no pin; " +
                        "add its version to gradle/libs.versions.toml and houseLibraryVersions in build.gradle.kts"
                )
            useVersion(pinned)
            because("house libraries are pinned in gradle/libs.versions.toml")
        }
    }
}

/**
 * Only the public API is published to reposilite; plugins, the launcher and the microservices ship
 * as jars/images. The artifact names are the ones surf-api's `withCore…()` adds to other plugins.
 */
val publishedProjects = setOf(
    ":surf-core-api-common",
    ":surf-core-api-paper",
    ":surf-core-api-velocity",
    ":surf-core-api-minestom",
    // Pulled in by surf-core-api-common (the public metrics and event API).
    ":surf-core-monitoring",
    // The translation engine; plugins check their text files with it in tests (TranslationFiles).
    ":surf-core-i18n",
)

subprojects {
    // surf-core's own Sentry SDK (error reporting, core-common) must not meet another plugin's
    // copy on the server.
    tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>().configureEach {
        relocate("io.sentry", "dev.slne.surf.core.libs.sentry")
        // Monitoring (Micrometer, the Prometheus client and their histogram libraries): a server
        // may run other plugins with their own copies.
        relocate("io.micrometer", "dev.slne.surf.core.libs.micrometer")
        relocate("io.prometheus", "dev.slne.surf.core.libs.prometheus")
        relocate("org.HdrHistogram", "dev.slne.surf.core.libs.hdrhistogram")
        relocate("org.LatencyUtils", "dev.slne.surf.core.libs.latencyutils")
    }

    afterEvaluate {
        plugins.withType<PublishingPlugin> {
            configure<PublishingExtension> {
                repositories {
                    slneReleases()
                }
            }
        }

        if (path !in publishedProjects) {
            tasks.withType<PublishToMavenRepository>().configureEach {
                enabled = false
            }
        }
    }
}
