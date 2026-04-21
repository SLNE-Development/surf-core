package dev.slne.surf.commandcontrol.core

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.commandcontrol.core.config.CommandControlConfig
import org.jetbrains.annotations.MustBeInvokedByOverriders
import java.nio.file.Path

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