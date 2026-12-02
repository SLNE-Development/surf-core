import dev.slne.surf.api.gradle.util.slneReleases

buildscript {
    repositories {
        gradlePluginPortal()
        maven("https://reposilite.slne.dev/public")
    }
    dependencies {
        classpath("dev.slne.surf.api:surf-api-gradle-plugin:+")
        classpath("dev.slne.surf.microservice:surf-microservice-gradle-plugin:2.+")
    }
}

allprojects {
    group = "dev.slne.surf.core"
    version = findProperty("version") as String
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

        // The transaction feature's internal services (formerly surf-transaction's opt-in): every
        // surf-core module may use them, plugins built against the published API may not.
        if (!path.startsWith(":surf-core-api-")) {
            extensions.findByType<org.jetbrains.kotlin.gradle.dsl.KotlinJvmExtension>()?.apply {
                compilerOptions {
                    optIn.add("dev.slne.surf.core.api.transaction.util.InternalTransactionApi")
                }
            }
        }
    }
}
