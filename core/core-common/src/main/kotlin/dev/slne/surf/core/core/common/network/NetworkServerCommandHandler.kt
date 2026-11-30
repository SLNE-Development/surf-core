package dev.slne.surf.core.core.common.network

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.server.redis.SurfServerChangeMaxPlayersRedisEvent
import dev.slne.surf.core.core.common.util.appendCorePrefix
import net.kyori.adventure.audience.Audience

object NetworkServerCommandHandler {
    fun changeMaxPlayers(audience: Audience, backend: CommonSurfServer, maxPlayers: Int) {
        CoreInstance.redisApi.publishEvent(
            SurfServerChangeMaxPlayersRedisEvent(backend, maxPlayers)
        )
        audience.sendText {
            appendCorePrefix()
            success("Die maximale Spieleranzahl des Servers ")
            variableValue("'${backend.name}'")
            success(" wurde auf ")
            variableValue(maxPlayers)
            success(" gesetzt.")
        }
    }
}
