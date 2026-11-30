package dev.slne.surf.core.paper.chat

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.chat.config.AiModerationConfig
import dev.slne.surf.core.core.client.chat.config.initChatConfig
import dev.slne.surf.core.core.client.chat.processor.ChatProcessorRegistry
import dev.slne.surf.core.core.client.chat.processor.post.AiModerationPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.LogPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.PrivateMessageSpyPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.IgnorePreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.SlowChatPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.ValidatorPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.CharPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.LinkPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.SpamPreChatProcessor
import dev.slne.surf.core.core.client.chat.redis.ChatRedisListener
import dev.slne.surf.core.core.client.chat.service.FunctionalityService
import dev.slne.surf.core.core.client.chat.service.SpyService
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.chat.command.chatAdminActions
import dev.slne.surf.core.paper.chat.command.directMessageCommand
import dev.slne.surf.core.paper.chat.command.ignoreCommand
import dev.slne.surf.core.paper.chat.command.replyCommand
import dev.slne.surf.core.paper.chat.command.slowChatCommand
import dev.slne.surf.core.paper.chat.command.spyCommand
import dev.slne.surf.core.paper.chat.command.teamchatCommand
import dev.slne.surf.core.paper.chat.listener.AdvancementMessageListener
import dev.slne.surf.core.paper.chat.listener.AsyncChatListener
import dev.slne.surf.core.paper.chat.listener.ConnectListener
import dev.slne.surf.core.paper.chat.listener.DisconnectListener
import dev.slne.surf.core.paper.chat.processor.pre.CorrectViewersPreChatProcessor
import dev.slne.surf.core.paper.chat.processor.pre.FormatPreChatProcessor
import dev.slne.surf.core.paper.chat.redis.listener.RedisEventListener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

object PaperChatFeature : PaperFeature {
    override val name = "chat"

    override suspend fun onLoad() {
        initChatConfig(dataPath)
        AiModerationConfig.init(dataPath)

        SpyService.register(SurfCoreClient.redisApi)
        SurfCoreClient.redisApi.subscribeToEvents(ChatRedisListener)
        SurfCoreClient.redisApi.registerRequestHandler(RedisEventListener)

        ChatProcessorRegistry.register(CharPreChatProcessor)
        ChatProcessorRegistry.register(LinkPreChatProcessor)
        ChatProcessorRegistry.register(SpamPreChatProcessor)
        ChatProcessorRegistry.register(CorrectViewersPreChatProcessor)
        ChatProcessorRegistry.register(FormatPreChatProcessor)
        ChatProcessorRegistry.register(IgnorePreChatProcessor)
        ChatProcessorRegistry.register(ValidatorPreChatProcessor)
        ChatProcessorRegistry.register(SlowChatPreChatProcessor)

        ChatProcessorRegistry.register(LogPostChatProcessor)
        ChatProcessorRegistry.register(AiModerationPostChatProcessor)
        ChatProcessorRegistry.register(PrivateMessageSpyPostChatProcessor)
    }

    override suspend fun onEnable() {
        teamchatCommand()
        ignoreCommand()
        spyCommand()
        directMessageCommand()
        replyCommand()
        slowChatCommand()

        AsyncChatListener.register()
        DisconnectListener.register()
        ConnectListener.register()
        AdvancementMessageListener.register()

        FunctionalityService.fetch(SurfCoreApi.getCurrentServerName())
    }

    override fun onPlayerJoin(event: PlayerJoinEvent) {
        ConnectListener.handleJoin(event)
    }

    override fun onPlayerQuit(event: PlayerQuitEvent) {
        DisconnectListener.handleQuit(event)
    }

    override fun adminActions() = chatAdminActions()
}
