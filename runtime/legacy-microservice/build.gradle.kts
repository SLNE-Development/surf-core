import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule

/*
 * surf-core's former microservice (player registry, name/IP/texture history, error codes) on its
 * own RabbitMQ connection "surf-core" and database schema. It runs next to surf-core-microservice
 * until phase B merges it into that one.
 */
plugins {
    id("dev.slne.surf.api.gradle.standalone")
    id("dev.slne.surf.microservice")
}

surfStandaloneApi {
    withSurfDatabaseR2dbc("2.3.5", "dev.slne.surf.core.libs.database")
}

surfMicroservice {
    withMicroserviceApi()
    withRabbitModule(RabbitModule.SERVER_API, true)
}

dependencies {
    api(projects.surfCoreCoreCommon)
}
