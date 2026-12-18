import dev.slne.surf.api.gradle.util.slneReleases
import java.util.zip.ZipFile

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
 * as jars/images. Other plugins pin these artifacts in their version catalogs (README,
 * "Installation"); surf-api's Gradle plugin no longer adds them (`withCore…()` is gone since 2.5.2).
 */
// Keep in step with the publish step of .github/workflows/publish.yml.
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
        // Service files of the same name from several dependencies (Jackson modules, AutoService
        // registrations) are merged instead of the first one winning. The microservice plugin
        // already does this where it is applied; Velocity and Minestom do not apply it.
        mergeServiceFiles()
        filesMatching("META-INF/services/**") {
            duplicatesStrategy = DuplicatesStrategy.INCLUDE
        }

        relocate("io.sentry", "dev.slne.surf.core.libs.sentry")
        // Monitoring (Micrometer, the Prometheus client and their histogram libraries): a server
        // may run other plugins with their own copies.
        relocate("io.micrometer", "dev.slne.surf.core.libs.micrometer")
        relocate("io.prometheus", "dev.slne.surf.core.libs.prometheus")
        relocate("org.HdrHistogram", "dev.slne.surf.core.libs.hdrhistogram")
        relocate("org.LatencyUtils", "dev.slne.surf.core.libs.latencyutils")
    }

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

/**
 * The plugin jars (Paper, Velocity, Minestom) also carry twitch4j's dependency tree. Its common
 * libraries are relocated so they cannot meet another plugin's or the server's copy (classloader
 * order would decide, NoSuchMethodError/LinkageError at runtime). Only packages the jar contains
 * completely are listed: relocation also rewrites references to classes the platform provides,
 * which is why org.apache.commons (partly provided by the server) and org.slf4j stay as they are.
 */
val pluginJarRelocations = mapOf(
    "com.fasterxml.jackson" to "dev.slne.surf.core.libs.jackson",
    "okhttp3" to "dev.slne.surf.core.libs.okhttp3",
    "okio" to "dev.slne.surf.core.libs.okio",
    "rx" to "dev.slne.surf.core.libs.rx",
    "com.netflix" to "dev.slne.surf.core.libs.netflix",
    "feign" to "dev.slne.surf.core.libs.feign",
    "com.apollographql" to "dev.slne.surf.core.libs.apollographql",
)

configure(subprojects.filter { it.path in setOf(":surf-core-paper", ":surf-core-velocity", ":surf-core-minestom") }) {
    tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>().configureEach {
        pluginJarRelocations.forEach { (from, to) -> relocate(from, to) }
    }
}

/**
 * surf-core's own modules may use the internal parts of its API (`@InternalSurfCoreApi`, a compile
 * error for every other plugin). Not monitoring and i18n (they do not see the API) and not the
 * PlaceholderAPI expansion, which uses the API like any other plugin.
 */
val internalApiOptOutProjects = setOf(
    ":surf-core-monitoring",
    ":surf-core-i18n",
    ":surf-core-placeholder-expansion",
)

configure(subprojects.filter { it.path !in internalApiOptOutProjects }) {
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions.optIn.add("dev.slne.surf.core.api.InternalSurfCoreApi")
    }
}

/**
 * The published API modules: every declaration states its visibility (`explicitApi()`), and the
 * public ABI is checked against the dump in `<module>/api/` by `checkKotlinAbi` (part of `check`,
 * so of `build`). After an intended API change run `./gradlew updateKotlinAbi` and commit the dump;
 * a change of the dump in review is a change of the API (docs/api-conventions.md, "API evolution").
 */
val apiProjects = setOf(
    ":surf-core-api-common",
    ":surf-core-api-paper",
    ":surf-core-api-velocity",
    ":surf-core-api-minestom",
)

configure(subprojects.filter { it.path in apiProjects }) {
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            explicitApi()
            @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
            abiValidation {
                // Internal hooks may change in any release (InternalSurfCoreApi's KDoc).
                filters {
                    exclude {
                        annotatedWith.add("dev.slne.surf.core.api.InternalSurfCoreApi")
                    }
                }
            }
        }
    }
}

/**
 * Projects whose tests compile and run against the `compileOnly` dependencies of their main code
 * (the server provides them at runtime, the tests need them on the classpath).
 */
val testsSeeCompileOnlyProjects = setOf(
    ":surf-core-api-common",
    ":surf-core-monitoring",
    ":surf-core-i18n",
    ":surf-core-core-common",
    ":surf-core-core-client",
    ":surf-core-microservice",
)

configure(subprojects.filter { it.path in testsSeeCompileOnlyProjects }) {
    plugins.withId("java") {
        val sourceSets = extensions.getByType<SourceSetContainer>()
        sourceSets.named("test") {
            compileClasspath += sourceSets.getByName("main").compileClasspath
            runtimeClasspath += sourceSets.getByName("main").compileClasspath
        }
    }
}

/**
 * Fails when a release jar lacks what KSP generates: the AutoService registrations
 * (the files in `META-INF/services`) and surf-rabbitmq's RPC service descriptor classes. KSP has been seen
 * to report UP-TO-DATE without generating anything, which gives a green build and a jar that does
 * not start ("CoreInstance not available", "Unable to find a service descriptor").
 *
 * The expected numbers come from the sources of the jar's own project and every surf-core project
 * it includes: one service line per class named in an `@AutoService(...)`, one descriptor per
 * `@RpcService` interface. Service files of relocated libraries (`dev.slne.surf.core.libs.*`) do
 * not count. Runs after every `shadowJar` of a release jar (finalizer), so CI, the Docker image
 * and local builds are all checked.
 */
abstract class VerifyReleaseJar : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val jar: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @TaskAction
    fun verify() {
        val autoServiceAnnotation = Regex("""@AutoService\(([^)]*)\)""")
        val rpcServiceAnnotation = Regex("""^\s*@RpcService\b""", RegexOption.MULTILINE)
        var expectedServices = 0
        var expectedDescriptors = 0
        sources.asFileTree.matching { include("**/*.kt", "**/*.java") }.forEach { file ->
            val text = file.readText()
            autoServiceAnnotation.findAll(text).forEach { match ->
                expectedServices += Regex("""::class|\.class""").findAll(match.groupValues[1]).count()
            }
            expectedDescriptors += rpcServiceAnnotation.findAll(text).count()
        }

        val jarFile = jar.get().asFile
        var services = 0
        var descriptors = 0
        ZipFile(jarFile).use { zip ->
            for (entry in zip.entries()) {
                val name = entry.name
                if (name.startsWith("META-INF/services/") && !entry.isDirectory) {
                    services += zip.getInputStream(entry).bufferedReader().readLines()
                        .map { it.substringBefore('#').trim() }
                        .count { it.startsWith("dev.slne.surf.core.") && !it.startsWith("dev.slne.surf.core.libs.") }
                } else if (name.endsWith("RpcServiceDescriptor.class") && !name.startsWith("dev/slne/surf/core/libs/")) {
                    descriptors++
                }
            }
        }

        logger.lifecycle(
            "${jarFile.name}: $services/$expectedServices surf-core service registrations, " +
                "$descriptors/$expectedDescriptors RPC service descriptors"
        )
        val problems = buildList {
            if (services < expectedServices) {
                add("only $services of $expectedServices AutoService registrations in META-INF/services")
            }
            if (descriptors < expectedDescriptors) {
                add("only $descriptors of $expectedDescriptors RPC service descriptors")
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "${jarFile.name}: ${problems.joinToString("; ")}. KSP generated nothing for a module? " +
                    "Rebuild with --rerun-tasks."
            )
        }
    }
}

/** The jars that are released or deployed (GitHub release, Docker image). */
val releaseJarProjects = setOf(
    ":surf-core-paper",
    ":surf-core-velocity",
    ":surf-core-minestom",
    ":surf-core-microservice",
)

/** [project] and every surf-core project it depends on, transitively. */
fun includedProjects(project: Project): Set<Project> {
    val result = linkedSetOf<Project>()
    fun visit(current: Project) {
        if (!result.add(current)) return
        current.configurations
            .filter { it.name in setOf("api", "implementation", "runtimeOnly", "compileOnlyApi") }
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .forEach { visit(project(it.path)) }
    }
    visit(project)
    return result
}

configure(subprojects.filter { it.path in releaseJarProjects }) {
    plugins.withId("com.gradleup.shadow") {
        val shadowJar = tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar")
        val verifyReleaseJar = tasks.register<VerifyReleaseJar>("verifyReleaseJar") {
            group = "verification"
            description = "Checks that the shadow jar contains every KSP-generated service file."
            jar.set(shadowJar.flatMap { it.archiveFile })
            val owner = project
            sources.from(provider { includedProjects(owner).map { it.layout.projectDirectory.dir("src/main") } })
        }
        shadowJar.configure { finalizedBy(verifyReleaseJar) }
    }
}
