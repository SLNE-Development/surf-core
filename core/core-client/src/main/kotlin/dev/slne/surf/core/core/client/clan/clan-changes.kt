package dev.slne.surf.core.core.client.clan

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.ClanView
import dev.slne.surf.core.api.clan.clan.listener.ClanCreatedListener
import dev.slne.surf.core.api.clan.clan.listener.ClanDeletedListener
import dev.slne.surf.core.api.clan.clan.listener.ClanListener
import dev.slne.surf.core.api.clan.clan.listener.ClanUpdateMemberListener
import dev.slne.surf.core.api.clan.clan.listener.ClanUpdatedListener
import java.util.*

/**
 * Calls [onChange] whenever a clan is created, updated or deleted, or gains or loses a member, with
 * every player whose clan tag may have changed: the clan's members and, when a member was removed,
 * that former member, who is no longer among the clan's members.
 */
fun onEveryClanChange(onChange: (players: Set<UUID>) -> Unit) {
    clanChangeListeners(onChange).forEach(SurfClanApi::registerListener)
}

/** The listeners [onEveryClanChange] registers. */
internal fun clanChangeListeners(onChange: (players: Set<UUID>) -> Unit): List<ClanListener> = listOf(
    ClanCreatedListener { clan -> onChange(memberUuids(clan)) },
    ClanUpdatedListener { clan -> onChange(memberUuids(clan)) },
    ClanDeletedListener { clan -> onChange(memberUuids(clan)) },
    ClanUpdateMemberListener { clan, memberUuid, _ -> onChange(memberUuids(clan) + memberUuid) },
)

private fun memberUuids(clan: ClanView): Set<UUID> = clan.members.mapTo(HashSet()) { it.uuid }
