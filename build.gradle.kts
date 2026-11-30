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
)

subprojects {
    // surf-core's own Sentry SDK (error reporting, core-common) must not meet another plugin's
    // copy on the server.
    tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>().configureEach {
        relocate("io.sentry", "dev.slne.surf.core.libs.sentry")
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
