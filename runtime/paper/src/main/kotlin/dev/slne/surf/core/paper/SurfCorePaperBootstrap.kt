package dev.slne.surf.core.paper

import dev.slne.surf.core.paper.core.PaperCoreBootstrap
import dev.slne.surf.core.paper.error.PaperErrorReporting
import dev.slne.surf.core.paper.monitoring.PaperMonitoringFeature
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap

/**
 * Paper's bootstrap phase of [SurfCorePaperPlugin]. Only the core feature has work here: it reads
 * surf-core's `config.yml`. Connections are opened later, in the plugin's load phase.
 */
@Suppress("UnstableApiUsage")
class SurfCorePaperBootstrap : PluginBootstrap {
    override fun bootstrap(context: BootstrapContext) {
        // First, so failures of the core bootstrap and of every plugin loading after us are
        // captured.
        PaperErrorReporting.install(context.dataDirectory)
        PaperCoreBootstrap.bootstrap(context)
        // As soon as the server's name is known: logs to Loki and the metrics endpoint.
        PaperMonitoringFeature.install()
    }
}
