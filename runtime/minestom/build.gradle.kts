plugins {
    id("dev.slne.surf.api.gradle.minestom")
}

surfMinestomApi {
    withSurfRedis()
}

minestomPluginFile {
    main = "dev.slne.surf.core.minestom.SurfCoreMinestomPlugin"
    authors = listOf("red", "twisti", "Ammo")

    // core-client also uses surf-punish (AI moderation auto-mute) and MiniPlaceholders (tab list)
    // when they are on the class path; without them those parts are skipped (OptionalDependencies).
    pluginDependencies {
        register("surf-rabbitmq-minestom")
        register("surf-redis-minestom")
    }
}

dependencies {
    api(projects.surfCoreCoreClient)
    api(projects.surfCoreApiMinestom)
    // LauncherConstants.isLaunchedByCore(): the launcher announces start/online itself.
    implementation(projects.surfCoreLauncherApi)

    compileOnly(libs.luckperms.api)
}

// Lets Minestom's test environment connect players outside virtual threads (minimap tests).
tasks.test {
    systemProperty("minestom.inside-test", "true")
}
