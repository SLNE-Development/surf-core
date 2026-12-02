import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule

plugins {
    id("dev.slne.surf.api.gradle.standalone")
    id("dev.slne.surf.microservice")
}

surfStandaloneApi {
    withSurfDatabaseR2dbc("2.3.5", "dev.slne.surf.core.libs.database")
    withSurfRedis()
}

surfMicroservice {
    withMicroserviceApi()
    withRabbitModule(RabbitModule.SERVER_API, true)
}

dependencies {
    api(projects.surfCoreCoreCommon)

    // withSurfRedis() only adds the API for compiling; the microservice runs standalone and
    // needs the implementation for the change bus (surf-core:changes).
    implementation("dev.slne.surf.redis:surf-redis-standalone:1.12.1")
}

// surf-redis-standalone pushes the jar past 65535 entries.
tasks.shadowJar {
    isZip64 = true
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}
