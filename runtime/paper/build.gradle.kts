import dev.slne.surf.api.gradle.util.registerRequired
import dev.slne.surf.api.gradle.util.registerSoft
import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule

plugins {
    id("dev.slne.surf.api.gradle.paper-plugin")
    id("dev.slne.surf.microservice")
}

surfMicroservice {
    withRabbitModule(RabbitModule.CLIENT_API)
}

surfPaperPluginApi {
    mainClass("dev.slne.surf.core.paper.SurfCorePaperPlugin")
    bootstrapper("dev.slne.surf.core.paper.SurfCorePaperBootstrap")
    foliaSupported(true)
    generateLibraryLoader(false)

    // essentials listens to Canvas' async teleport/portal events when it runs on CanvasMC.
    useCanvasMc()

    withSurfRedis()
    // whitelist and deathmessages still use their own tables from the plugin (phase C moves them
    // behind RPC).
    withSurfDatabaseR2dbc("2.3.5", "dev.slne.surf.core.libs.database")

    bootstrapDependencies {
        registerRequired("surf-rabbitmq-paper")
    }

    serverDependencies {
        registerRequired("LuckPerms")
        registerRequired("MiniPlaceholders")
        registerRequired("surf-rabbitmq-paper")
        registerRequired("surf-punish-paper")
        registerSoft("surf-transaction-paper")
        registerSoft("PolarLoader")
    }

    authors.addAll(listOf("red", "twisti", "Ammo", "mikey", "Jo_field"))
}

dependencies {
    api(projects.surfCoreCoreClient)
    api(projects.surfCoreApiPaper)
    implementation(projects.surfCoreLauncherApi)
    // The MiniPlaceholders clan expansion, registered by the plugin itself (PaperClanPlaceholders).
    implementation(projects.surfCorePlaceholderExpansion)

    compileOnly(libs.mini.placeholders)
    compileOnly(libs.luckperms.api)

    compileOnly(libs.polar)
    compileOnly(libs.surf.transaction.api)
}
