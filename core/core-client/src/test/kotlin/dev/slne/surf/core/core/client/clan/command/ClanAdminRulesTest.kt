package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.api.clan.member.ClanMemberRole.*
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class ClanAdminRulesTest {
    private fun member(role: ClanMemberRole, uuid: UUID = UUID.randomUUID()) = mockk<ClanMember> {
        every { this@mockk.uuid } returns uuid
        every { this@mockk.role } returns role
    }

    private fun clan(vararg members: ClanMember) = mockk<Clan> {
        every { this@mockk.members } returns members.toSet()
    }

    @Test
    fun `setRoleError rejects the role the member already has`() {
        val officer = member(OFFICER)
        assertEquals(ClanAdminError.ALREADY_HAS_ROLE, clan(member(OWNER), officer).setRoleError(officer, OFFICER))
    }

    @Test
    fun `setRoleError rejects demoting the only owner`() {
        val owner = member(OWNER)
        assertEquals(ClanAdminError.CANNOT_DEMOTE_LAST_OWNER, clan(owner, member(MEMBER)).setRoleError(owner, LEADER))
    }

    @Test
    fun `setRoleError allows demoting one of two owners`() {
        val owner = member(OWNER)
        assertNull(clan(owner, member(OWNER)).setRoleError(owner, LEADER))
    }

    @Test
    fun `setRoleError allows a second owner`() {
        val regular = member(MEMBER)
        assertNull(clan(member(OWNER), regular).setRoleError(regular, OWNER))
    }

    @Test
    fun `kickError rejects kicking the only owner`() {
        val owner = member(OWNER)
        assertEquals(ClanAdminError.CANNOT_KICK_LAST_OWNER, clan(owner, member(MEMBER)).kickError(owner))
    }

    @Test
    fun `kickError allows kicking one of two owners or a member`() {
        val owner = member(OWNER)
        val regular = member(MEMBER)
        assertNull(clan(owner, member(OWNER)).kickError(owner))
        assertNull(clan(member(OWNER), regular).kickError(regular))
    }

    @Test
    fun `transferOwnerError needs exactly one owner`() {
        val leader = member(LEADER)
        assertEquals(ClanAdminError.TRANSFER_NEEDS_SINGLE_OWNER, clan(leader).transferOwnerError(leader))
        assertEquals(
            ClanAdminError.TRANSFER_NEEDS_SINGLE_OWNER,
            clan(member(OWNER), member(OWNER), leader).transferOwnerError(leader)
        )
    }

    @Test
    fun `transferOwnerError rejects the current owner as target`() {
        val owner = member(OWNER)
        assertEquals(ClanAdminError.TARGET_ALREADY_OWNER, clan(owner, member(LEADER)).transferOwnerError(owner))
    }

    @Test
    fun `transferOwnerError allows a regular transfer`() {
        val leader = member(LEADER)
        assertNull(clan(member(OWNER), leader).transferOwnerError(leader))
    }

    @Test
    fun `descriptionError accepts the maximum length and rejects one more`() {
        assertNull(descriptionError("a".repeat(MAX_CLAN_DESCRIPTION_LENGTH)))
        assertEquals(ClanAdminError.DESCRIPTION_TOO_LONG, descriptionError("a".repeat(MAX_CLAN_DESCRIPTION_LENGTH + 1)))
    }

    @Test
    fun `parseClanRole ignores case and rejects unknown roles`() {
        assertEquals(LEADER, parseClanRole("Leader"))
        assertNull(parseClanRole("x"))
    }

    private val steve = member(MEMBER)
    private val alex = member(OWNER)
    private val uuids = mapOf("steve" to steve.uuid, "alex" to alex.uuid)
    private val uuidOf: suspend (String) -> UUID? = { uuids[it.lowercase()] }

    @Test
    fun `findMemberOf resolves a name with one uuid lookup`() = runBlocking {
        var lookups = 0
        val counting: suspend (String) -> UUID? = { lookups++; uuidOf(it) }

        assertSame(steve, findMemberOf(clan(steve, alex), "sTeVe", counting))
        assertEquals(1, lookups)
    }

    @Test
    fun `findMemberOf matches the uuid of a member without a lookup`() = runBlocking {
        assertSame(alex, findMemberOf(clan(steve, alex), alex.uuid.toString()) { error("no lookup expected") })
    }

    @Test
    fun `findMemberOf ignores players outside the clan`() = runBlocking {
        val outsider = UUID.randomUUID()
        assertNull(findMemberOf(clan(steve, alex), "Notch") { if (it == "Notch") outsider else null })
        assertNull(findMemberOf(clan(steve, alex), UUID.randomUUID().toString(), uuidOf))
        assertNull(findMemberOf(clan(steve, alex), "Steve") { null })
    }

    private fun invite(invited: UUID) = mockk<ClanInvite> {
        every { this@mockk.invited } returns invited
    }

    @Test
    fun `findPendingInviteOf finds an invite by the invitee name`() = runBlocking {
        val invitee = UUID.randomUUID()
        val invite = invite(invitee)
        val clan = mockk<Clan> { coEvery { getPendingInvites() } returns setOf(invite) }

        assertSame(invite, findPendingInviteOf(clan, "notch") { if (it == "notch") invitee else null })
        assertNull(findPendingInviteOf(clan, "Other") { UUID.randomUUID() })
    }
}
