package dev.slne.surf.core.paper

import dev.slne.surf.core.paper.core.PaperCoreBootstrap
import dev.slne.surf.core.paper.error.PaperErrorReporting
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap

/**
 * Paper's bootstrap phase of [SurfCorePaperPlugin]. Only the core feature has work here: it
 * connects surf-core's RabbitMQ and Redis and registers this server before any plugin loads.
 */
@Suppress("UnstableApiUsage")
class SurfCorePaperBootstrap : PluginBootstrap {
    override fun bootstrap(context: BootstrapContext) {
        // First, so failures of the core bootstrap and of every plugin loading after us are
        // captured.
        PaperErrorReporting.install(context.dataDirectory)
        PaperCoreBootstrap.bootstrap(context)
    }
}
