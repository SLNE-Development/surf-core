plugins {
    id("dev.slne.surf.api.gradle.velocity")
}

velocityPluginFile {
    main = "dev.slne.surf.premium.velocity.VelocityMain"
    authors = listOf("SLNE Development Team")

    pluginDependencies {
        register("luckperms") {
            optional = false
        }
    }
}

surfVelocityApi {
    withCoreVelocity()
}

dependencies {
    compileOnly("net.luckperms:api:5.4")
}
