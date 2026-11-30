package dev.slne.surf.core.velocity.clan.listener

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.player.ServerConnectedEvent
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import dev.slne.surf.core.velocity.plugin
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val MAX_CONCURRENT_CLAN_LOOKUPS = 64

/**
 * Lists the pending clan invitations of a player once they have joined the network.
 */
object JoinInviteListener {
    @Subscribe
    fun onServerConnected(event: ServerConnectedEvent) {
        if (event.previousServer.isPresent) return

        plugin.container.launch {
            delay(1.seconds)

            val player = event.player
            if (player.currentServer.isEmpty) {
                return@launch
            }

            val invites = SurfClanApi.findClanInvites(player.uniqueId)

            if (invites.isEmpty()) {
                return@launch
            }

            val language = SurfTranslations.language(player.uniqueId)
            val renderedInvites = renderInvites(invites, language)

            player.sendText {
                append(SurfTranslations.translate(language, "clan.invite.pending", "count" to invites.size))
                appendCollectionNewLine(renderedInvites) { it.asComponent() }
            }
        }
    }

    /**
     * Renders [invites] in their order, leaving out invitations whose clan no longer exists.
     */
    private suspend fun renderInvites(invites: List<ClanInvite>, language: String): List<ClanInviteRenderData> {
        val rendered = arrayOfNulls<ClanInviteRenderData>(invites.size)
        val semaphore = Semaphore(MAX_CONCURRENT_CLAN_LOOKUPS)

        supervisorScope {
            invites.forEachIndexed { slot, invite ->
                launch {
                    semaphore.withPermit {
                        val clan = invite.getClan() ?: return@launch
                        rendered[slot] = ClanInviteRenderData(
                            clanInformationHover = ClanComponents.renderClanInformationHover(
                                clan as ClanImpl, language
                            ),
                            clanTag = clan.tag,
                            language = language,
                        )
                    }
                }
            }
        }

        return rendered.filterNotNull()
    }
}
