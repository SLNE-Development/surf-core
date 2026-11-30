package dev.slne.surf.core.core.common.commandcontrol

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.core.common.commandcontrol.config.CommandControlConfig
import java.nio.file.Path
import org.jetbrains.annotations.MustBeInvokedByOverriders

abstract class CommandControlInstance {
    abstract val dataPath: Path

    @MustBeInvokedByOverriders
    open suspend fun onLoad() {
        CommandControlConfig.init()
    }

    @MustBeInvokedByOverriders
    open suspend fun onEnable() {
    }

    @MustBeInvokedByOverriders
    open suspend fun onDisable() {
    }

    companion object {
        val instance = requiredService<CommandControlInstance>()
        fun get() = instance
    }
}