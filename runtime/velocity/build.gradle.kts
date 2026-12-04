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
        // core-client's tab list uses MiniPlaceholders when it is installed (OptionalDependencies);
        // optional, so surf-core loads after it but also runs without it. surf-punish has no
        // Velocity plugin; the AI moderation auto-mute is skipped where it is missing.
        register("miniplaceholders") {
            optional = true
        }
    }
}

dependencies {
    api(projects.surfCoreCoreClient)
    api(projects.surfCoreApiVelocity)
    implementation(projects.surfCoreLauncherApi)

    compileOnly(libs.luckperms.api)
}
