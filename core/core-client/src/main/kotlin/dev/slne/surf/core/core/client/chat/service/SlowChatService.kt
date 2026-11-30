package dev.slne.surf.core.core.client.chat.service

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

object SlowChatService {
    private val slowChatInterval = 30.seconds

    private val slowChat: AtomicBoolean = AtomicBoolean(false)

    /**
     * Players that already sent a message within [slowChatInterval].
     */
    private val cooldowns = Caffeine.newBuilder()
        .expireAfterWrite(slowChatInterval)
        .build<UUID, Boolean>()
        .asMap()

    fun isSlowChat(): Boolean {
        return slowChat.get()
    }

    fun setSlowChat(enabled: Boolean) {
        slowChat.set(enabled)
        handleSlowChatModeChange(enabled)
    }

    fun checkPlayer(uuid: UUID): Boolean {
        if (!isSlowChat()) {
            return true
        }

        if (ChatPlatform.hasPermission(uuid, CorePermissions.Chat.SLOW_CHAT_BYPASS)) {
            return true
        }

        return cooldowns.putIfAbsent(uuid, true) == null
    }

    /** Announces the new slow chat mode to every player on this server, each in their language. */
    private fun handleSlowChatModeChange(enabled: Boolean) {
        ChatPlatform.broadcast(permission = null) { language ->
            if (enabled) {
                SurfTranslations.translate(
                    language, "chat.slowchat.announce-enabled", "seconds" to slowChatInterval.inWholeSeconds
                )
            } else {
                SurfTranslations.translate(language, "chat.slowchat.announce-disabled")
            }
        }
    }
}
