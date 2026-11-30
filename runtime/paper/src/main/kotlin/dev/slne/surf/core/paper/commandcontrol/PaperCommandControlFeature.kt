package dev.slne.surf.core.paper.commandcontrol

import dev.slne.surf.core.core.common.commandcontrol.CommandControlInstance
import dev.slne.surf.core.paper.PaperFeature

/**
 * The former surf-commandcontrol Paper plugin: hides and blocks commands per LuckPerms group.
 * Its groups still come from `commandcontrol/config.yml`.
 */
object PaperCommandControlFeature : PaperFeature {
    override val name = "commandcontrol"
    override val switchable = true

    override suspend fun onLoad() {
        CommandControlInstance.get().onLoad()
    }

    override suspend fun onEnable() {
        CommandControlInstance.get().onEnable()
    }

    override suspend fun onDisable() {
        CommandControlInstance.get().onDisable()
    }
}
