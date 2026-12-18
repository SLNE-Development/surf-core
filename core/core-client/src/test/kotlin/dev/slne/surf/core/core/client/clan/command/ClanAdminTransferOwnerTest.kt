package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.api.clan.member.ClanMemberRole.LEADER
import dev.slne.surf.core.api.clan.member.ClanMemberRole.OWNER
import dev.slne.surf.core.core.client.clan.notify.ClanNotifications
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.i18n.TestTranslations
import io.mockk.*
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ClanAdminTransferOwnerTest {
    private val actor = ClanAdminActor("Admin", UUID.randomUUID())

    @BeforeEach
    fun setUp() {
        TestTranslations.load()
        mockkObject(ClanNotifications)
        coEvery { ClanNotifications.broadcast(any(), any(), any(), any(), any()) } just Runs
    }

    @AfterEach
    fun tearDown() = unmockkObject(ClanNotifications)

    private fun member(role: ClanMemberRole, changes: Boolean = true) = mockk<ClanMember> {
        every { uuid } returns UUID.randomUUID()
        every { this@mockk.role } returns role
        coEvery { changeRole(any()) } returns changes
    }

    private fun clan(vararg members: ClanMember) = mockk<Clan> {
        every { this@mockk.members } returns members.toSet()
        every { tag } returns "WAR"
        every { uuid } returns UUID.randomUUID()
        every { getClanTagColorOrDefault() } returns Clan.DEFAULT_CLAN_TAG_COLORS
    }

    private class Names(vararg named: Pair<ClanMember, String>) {
        private val byUuid = named.associate { (member, name) -> member.uuid to name }
        private val byName = named.associate { (member, name) -> name.lowercase() to member.uuid }

        val nameOf: suspend (UUID) -> String = { byUuid[it] ?: it.toString() }
        val uuidOf: suspend (String) -> UUID? = { byName[it.lowercase()] }
    }

    private suspend fun transfer(clan: Clan, target: String, names: Names) =
        ClanAdminCommands.transferOwner(actor, clan, target, "de", names.nameOf, names.uuidOf)

    @Test
    fun `promotes the target before demoting the old owner`() = runBlocking {
        val owner = member(OWNER)
        val leader = member(LEADER)
        val clan = clan(owner, leader)

        val result = transfer(clan, "Leader", Names(owner to "Owner", leader to "Leader"))

        assertInstanceOf(CommandOutcome.Reply::class.java, result)
        coVerifyOrder {
            leader.changeRole(OWNER)
            owner.changeRole(LEADER)
        }
        coVerify { ClanNotifications.broadcast(clan, "clan.admin.announcement.owner-transferred", any(), any(), any()) }
    }

    @Test
    fun `stops when the promotion fails`() = runBlocking {
        val owner = member(OWNER)
        val leader = member(LEADER, changes = false)

        val result = transfer(clan(owner, leader), "Leader", Names(owner to "Owner", leader to "Leader"))

        assertInstanceOf(CommandOutcome.Failure::class.java, result)
        coVerify(exactly = 0) { owner.changeRole(any()) }
        coVerify(exactly = 0) { ClanNotifications.broadcast(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `reports two owners when the demotion throws`() = runBlocking {
        val owner = member(OWNER)
        coEvery { owner.changeRole(LEADER) } throws IllegalStateException("rpc unavailable")
        val leader = member(LEADER)
        val clan = clan(owner, leader)

        val result = transfer(clan, "Leader", Names(owner to "Owner", leader to "Leader"))

        val reply = assertInstanceOf(CommandOutcome.Reply::class.java, result)
        assertTrue(reply.message.plain().contains("/surfcore clan setrole WAR Owner leader"))
        coVerify { ClanNotifications.broadcast(clan, "clan.admin.announcement.owner-added", any(), any(), any()) }
    }

    @Test
    fun `rejects a clan with two owners`() = runBlocking {
        val first = member(OWNER)
        val second = member(OWNER)
        val leader = member(LEADER)

        val result = transfer(
            clan(first, second, leader), "Leader",
            Names(first to "First", second to "Second", leader to "Leader")
        )

        assertInstanceOf(CommandOutcome.Failure::class.java, result)
        coVerify(exactly = 0) { leader.changeRole(any()) }
    }

    @Test
    fun `names the member the target could not be found in`() = runBlocking {
        val result = transfer(clan(member(OWNER)), "Nobody", Names())

        val failure = assertInstanceOf(CommandOutcome.Failure::class.java, result)
        assertTrue(failure.message.plain().endsWith("'Nobody' ist kein Mitglied von WAR."))
    }
}
