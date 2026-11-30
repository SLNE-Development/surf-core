plugins {
    id("dev.slne.surf.api.gradle.velocity")
}

surfVelocityApi {
    withSurfRedis()
}

velocityPluginFile {
    main = "dev.slne.surf.core.velocity.SurfCoreVelocityPlugin"
    authors = listOf("Ammo", "red", "twisti")

    pluginDependencies {
        register("luckperms") {
            optional = false
        }
        register("surf-rabbitmq-velocity")
    }
}

dependencies {
    api(projects.surfCoreCoreClient)
    api(projects.surfCoreApiVelocity)
    implementation(projects.surfCoreLauncherApi)

    compileOnly(libs.luckperms.api)
}
