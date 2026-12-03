plugins {
    id("dev.slne.surf.api.gradle.standalone")
}

dependencies {
    api(projects.surfCoreLauncherApi)
    implementation(projects.surfCoreApiCommon)
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.17.2")
    // Same surf-redis as the servers and the microservice (gradle/libs.versions.toml).
    implementation(libs.surf.redis.standalone)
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

// Dead weight the launcher never loads: it talks HTTP through java.net.http (also github-api's
// default connector), and Redisson's Netty is shaded inside surf-redis-standalone
// (dev.slne.surf.redis.shaded.io.netty). okhttp3 and reactor-netty stay in the jar without
// their okio/netty and must not be used here.
tasks.shadowJar {
    exclude("okio/**")
    exclude("io/netty/**")
}
