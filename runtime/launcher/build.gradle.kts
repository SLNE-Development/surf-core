plugins {
    id("dev.slne.surf.api.gradle.standalone")
}

dependencies {
    api(projects.surfCoreLauncherApi)
    implementation(projects.surfCoreApiCommon)
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.17.2")
    implementation("dev.slne.surf.redis:surf-redis-standalone:1.10.0")
    implementation("org.kohsuke:github-api:1.330")
    // SLF4J provider: library logs (Redisson, Netty) go to java.util.logging, see LauncherLogging.
    implementation("org.slf4j:slf4j-jdk14:2.0.19")
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "dev.slne.surf.core.launcher.server.CoreLauncherKt"
        attributes["Implementation-Version"] = project.version
    }
}

tasks.shadowJar {
    exclude("okio/**")
    exclude("io/netty/**")
}
