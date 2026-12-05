import dev.slne.surf.api.gradle.util.registerRequired
import dev.slne.surf.api.gradle.util.registerSoft
import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule
import net.minecrell.pluginyml.paper.PaperPluginDescription.RelativeLoadOrder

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

    bootstrapDependencies {
        registerRequired("surf-rabbitmq-paper")
    }

    serverDependencies {
        registerRequired("LuckPerms")
        registerRequired("MiniPlaceholders")
        registerRequired("surf-rabbitmq-paper")
        // surf-punish-paper itself loads after surf-core-paper. surf-core only touches punish's API at
        // runtime (AI moderation auto-mute), so it joins the classpath without a load order; BEFORE
        // here made Paper report a circular load order.
        registerRequired("surf-punish-paper", loadOrder = RelativeLoadOrder.OMIT)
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
}
