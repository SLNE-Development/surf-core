package dev.slne.surf.core.core.client.clan

import dev.slne.surf.core.api.clan.clan.listener.ClanCreatedListener
import dev.slne.surf.core.api.clan.clan.listener.ClanDeletedListener
import dev.slne.surf.core.api.clan.clan.listener.ClanUpdateMemberListener
import dev.slne.surf.core.api.clan.clan.listener.ClanUpdatedListener
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import dev.slne.surf.core.core.common.clan.member.ClanMemberImpl
import java.time.OffsetDateTime
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The tab and nametag clan hooks re-render exactly the players [onEveryClanChange] reports, so a
 * member who was removed has to be among them although the clan no longer lists them.
 */
class ClanChangesTest {
    private fun member() = ClanMemberImpl(ID = 0uL, uuid = UUID.randomUUID(), role = ClanMemberRole.MEMBER, addedBy = null)

    private fun clan(vararg members: ClanMemberImpl) = ClanImpl(
        clanID = 1uL,
        uuid = UUID.randomUUID(),
        name = "Warriors",
        tag = "WAR",
        createdByUuid = UUID.randomUUID(),
        clanTagColor = null,
        description = null,
        discordInvite = null,
        members = members.toSet(),
        updatedAt = OffsetDateTime.now(),
        createdAt = OffsetDateTime.now()
    )

    private val reported = mutableListOf<Set<UUID>>()
    private val listeners = clanChangeListeners { reported += it }

    private inline fun <reified T> listener(): T = listeners.filterIsInstance<T>().single()

    @Test
    fun `a removed member is reported along with the remaining members`() {
        val staying = member()
        val removed = member()
        val clan = clan(staying, removed)
        clan.removeMemberLocally(removed.uuid)

        listener<ClanUpdateMemberListener>().onClanMemberUpdated(clan, removed.uuid, false)

        assertEquals(listOf(setOf(staying.uuid, removed.uuid)), reported)
    }

    @Test
    fun `an added member is reported along with the other members`() {
        val existing = member()
        val added = member()
        val clan = clan(existing, added)

        listener<ClanUpdateMemberListener>().onClanMemberUpdated(clan, added.uuid, true)

        assertEquals(listOf(setOf(existing.uuid, added.uuid)), reported)
    }

    @Test
    fun `created, updated and deleted clans report their members`() {
        val first = member()
        val second = member()
        val clan = clan(first, second)

        listener<ClanCreatedListener>().onClanCreated(clan)
        listener<ClanUpdatedListener>().onClanUpdated(clan)
        listener<ClanDeletedListener>().onClanDeleted(clan.view())

        assertEquals(List(3) { setOf(first.uuid, second.uuid) }, reported)
    }
}
