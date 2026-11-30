package dev.slne.surf.commandcontrol.core.config

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
import dev.slne.surf.commandcontrol.core.CommandControlInstance
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class CommandControlConfig(
    val bypassPermission: String = "surf.commandcontrol.bypass",
    val allowSlashCommands: Boolean = false,
    val allowedCommands: Map<String, AllowedCommand> = mutableMapOf()
) {
    @ConfigSerializable
    data class AllowedCommand(
        val permission: String,
        val commands: List<String>
    )

    companion object : SpongeYmlConfigClass<CommandControlConfig>(
        CommandControlConfig::class.java,
        CommandControlInstance.get().dataPath,
        "config.yml"
    ) {
        val allPermissions
            get() = getConfig().allowedCommands.map {
                it.value.permission
            }
    }
}
