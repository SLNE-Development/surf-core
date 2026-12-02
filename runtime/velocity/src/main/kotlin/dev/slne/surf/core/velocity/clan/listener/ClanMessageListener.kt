package dev.slne.surf.core.velocity.clan.listener

import com.github.shynixn.mccoroutine.velocity.launch
import dev.slne.surf.core.core.client.clan.notify.ClanMessageRedisEvent
import dev.slne.surf.core.core.client.clan.notify.ClanNotifications
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.event.OnRedisEvent
import kotlin.jvm.optionals.getOrNull

/**
 * Delivers clan messages ([ClanMessageRedisEvent]) to the receivers connected to this proxy, each
 * rendered in the receiver's language. The proxy delivers them because it knows every player's
 * client language, wherever on the network they play.
 */
object ClanMessageListener {
    @OnRedisEvent
    fun onClanMessage(event: ClanMessageRedisEvent) {
        val receivers = event.receivers.mapNotNull { plugin.proxy.getPlayer(it).getOrNull() }
        if (receivers.isEmpty()) return

        plugin.container.launch {
            for (receiver in receivers) {
                receiver.sendMessage(ClanNotifications.render(event, SurfTranslations.language(receiver.uniqueId)))
            }
        }
    }
}
