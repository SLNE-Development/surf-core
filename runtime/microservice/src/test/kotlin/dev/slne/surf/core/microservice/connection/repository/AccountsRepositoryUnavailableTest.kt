package dev.slne.surf.core.microservice.connection.repository

import dev.slne.surf.core.core.common.connection.rpc.UnlinkResult
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * Without the website's `public.account` table, links are reported as missing without touching
 * the database (there is none in this test, so any query would fail).
 */
class AccountsRepositoryUnavailableTest {
    private val player = UUID.fromString("0f3a2c1e-8a64-4d0b-9a8e-3b5c7d9e1f20")

    @AfterEach
    fun restore() {
        AccountsRepository.tableAvailable = true
    }

    @Test
    fun `lookups report no link`() = runBlocking {
        AccountsRepository.tableAvailable = false

        assertNull(AccountsRepository.findDiscordAccountId(player))
        assertNull(AccountsRepository.findDiscordConnection(player))
        assertNull(AccountsRepository.findTwitchConnection(player))
    }

    @Test
    fun `unlinking reports not linked`() = runBlocking {
        AccountsRepository.tableAvailable = false

        assertEquals(UnlinkResult.NotLinked, AccountsRepository.unlinkMinecraftAccount(player))
    }
}
