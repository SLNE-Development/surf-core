package dev.slne.surf.commandcontrol.core

import dev.slne.surf.surfapi.core.api.util.requiredService
import java.nio.file.Path

private val instance = requiredService<CommandControlInstance>()

interface CommandControlInstance {
    val pluginDataPath: Path

    suspend fun onLoad()
    suspend fun onEnable()
    suspend fun onDisable()

    companion object  : CommandControlInstance by instance {
        val INSTANCE get() = instance
    }
}