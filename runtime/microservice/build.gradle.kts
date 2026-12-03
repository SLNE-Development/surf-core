import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule

plugins {
    id("dev.slne.surf.api.gradle.standalone")
    id("dev.slne.surf.microservice")
}

surfStandaloneApi {
    // surf-api-gradle-plugin ignores the version argument and adds surf-database-r2dbc:+; the
    // version actually used is the pin in gradle/libs.versions.toml (root build script). Only the
    // relocation prefix takes effect here.
    withSurfDatabaseR2dbc(libs.versions.surf.database.r2dbc.get(), "dev.slne.surf.core.libs.database")
    withSurfRedis()
}

surfMicroservice {
    withMicroserviceApi()
    withRabbitModule(RabbitModule.SERVER_API, true)
}

dependencies {
    api(projects.surfCoreCoreCommon)

    // withSurfRedis() only adds the API for compiling; the microservice runs standalone and
    // needs the implementation for the change bus (surf-core:changes). API and implementation
    // share the `surf-redis` version of the catalog.
    implementation(libs.surf.redis.standalone)
}

// surf-redis-standalone pushes the jar past 65535 entries.
tasks.shadowJar {
    isZip64 = true
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}
