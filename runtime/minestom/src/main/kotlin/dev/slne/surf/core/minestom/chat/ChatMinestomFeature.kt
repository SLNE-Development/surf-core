package dev.slne.surf.core.minestom.chat

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.client.SurfCoreClient.redisApi
import dev.slne.surf.core.core.client.chat.config.AiModerationConfig
import dev.slne.surf.core.core.client.chat.config.initChatConfig
import dev.slne.surf.core.core.client.chat.redis.ChatRedisListener
import dev.slne.surf.core.core.client.chat.service.FunctionalityService
import dev.slne.surf.core.core.client.chat.service.SpyService
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.chat.command.chatAdminActions
import dev.slne.surf.core.minestom.chat.command.registerChatCommands
import dev.slne.surf.core.minestom.chat.listener.ChatConnectionHandler
import dev.slne.surf.core.minestom.chat.listener.ChatEventListener
import dev.slne.surf.core.minestom.chat.redis.listener.MinestomRedisEventListener
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent

object ChatMinestomFeature : MinestomFeature {
    override val id = "chat"

    override suspend fun onLoad() {
        initChatConfig(dataDirectory)
        AiModerationConfig.init(dataDirectory)

        registerProcessors()

        SpyService.register(redisApi)
        redisApi.subscribeToEvents(ChatRedisListener)
        redisApi.registerRequestHandler(MinestomRedisEventListener)

        ChatEventListener.register()
        MinecraftServer.getGlobalEventHandler()
            .addListener(AsyncPlayerConfigurationEvent::class.java, ChatConnectionHandler::onConfiguration)

        FunctionalityService.fetch(SurfCoreApi.getCurrentServerName())
    }

    override suspend fun onEnable() {
        registerChatCommands()
    }

    override fun adminActions() = chatAdminActions()

    override fun onPlayerJoin(player: Player) = ChatConnectionHandler.onJoin(player)

    override fun onPlayerQuit(player: Player) = ChatConnectionHandler.onQuit(player)
}
