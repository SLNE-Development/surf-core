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
