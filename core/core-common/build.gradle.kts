import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule

plugins {
    id("dev.slne.surf.api.gradle.core")
    id("dev.slne.surf.microservice")
}

surfCoreApi {
    withSurfRedis()
}

surfMicroservice {
    withRabbitModule(RabbitModule.CLIENT_API)
}

dependencies {
    api(projects.surfCoreApiCommon)
    // Plural rules and number formats of the translation texts (dev.slne.surf.core.i18n).
    api(libs.icu4j)

    // Error reporting, logs and metrics (docs/monitoring.md); also reaches plugins through
    // surf-core-api-common for its public API.
    api(projects.surfCoreMonitoring)
    testImplementation(libs.log4j.core)
}

/**
 * Lists the feature folders of `src/main/resources/i18n` in `i18n/index.txt`, because a class
 * loader cannot list a folder inside a jar (see DefaultTranslations).
 */
val generateI18nIndex by tasks.registering {
    val source = layout.projectDirectory.dir("src/main/resources/i18n")
    val output = layout.buildDirectory.dir("generated/i18n-index")
    inputs.files(fileTree(source) { include("*/*.yml") }).withPropertyName("texts")
    outputs.dir(output).withPropertyName("index")

    doLast {
        val features = source.asFile.listFiles { file -> file.isDirectory }.orEmpty().map { it.name }.sorted()
        val index = output.get().file("i18n/index.txt").asFile
        index.parentFile.mkdirs()
        index.writeText(features.joinToString("\n", postfix = "\n"))
    }
}

sourceSets.main {
    resources.srcDir(generateI18nIndex)
}

// The release tag of every error event (surf-core@<version>).
tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("surf-core-build.properties") {
        expand("version" to version)
    }
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}
