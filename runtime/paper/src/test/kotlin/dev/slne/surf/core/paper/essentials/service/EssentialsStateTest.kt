package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.GameMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EssentialsStateTest {
    private val fly = FlyService()

    @Test
    fun `stored fly is restored while the permission is held`() {
        val state = FakePlayerState(permissions = mutableSetOf(CorePermissions.Essentials.FLY_COMMAND))
        val player = fakePlayer(state)
        fly.setFlying(player, flying = true, save = true)
        state.allowFlight = false // reset by the game (respawn, game mode change)

        fly.updateFlying(player)

        assertTrue(state.allowFlight)
        assertTrue(fly.isFlyingSaved(player))
    }

    @Test
    fun `stored fly is dropped once the permission is gone`() {
        val state = FakePlayerState(allowFlight = true, flying = true)
        val player = fakePlayer(state)
        state.data[EssentialsKeys.FLYING.key] = true

        fly.updateFlying(player)

        assertFalse(state.allowFlight)
        assertFalse(state.flying)
        assertFalse(fly.isFlyingSaved(player))
    }

    @Test
    fun `fly off in creative keeps the flight of the game mode`() {
        val state = FakePlayerState(gameMode = GameMode.CREATIVE, allowFlight = true, flying = true)
        val player = fakePlayer(state)
        state.data[EssentialsKeys.FLYING.key] = true

        assertTrue(fly.isFlyEnabled(player))
        fly.setFlying(player, flying = false, save = true)

        assertTrue(state.allowFlight)
        assertFalse(fly.isFlyEnabled(player))
    }

    @Test
    fun `fly toggles from the flight ability in survival`() {
        val player = fakePlayer(FakePlayerState(allowFlight = true))
        assertTrue(fly.isFlyEnabled(player))
    }

    @Test
    fun `god is taken away on join without the permission`() {
        val state = FakePlayerState(permissions = mutableSetOf(CorePermissions.Essentials.GOD_COMMAND))
        val player = fakePlayer(state)
        GodService.setGod(player, true)

        GodService.checkPermission(player)
        assertTrue(state.invulnerable)

        state.permissions.clear()
        GodService.checkPermission(player)
        assertFalse(state.invulnerable)
        assertTrue(state.data.isEmpty())
    }

    @Test
    fun `invulnerability of other plugins is left alone`() {
        val state = FakePlayerState(invulnerable = true)
        GodService.checkPermission(fakePlayer(state))
        assertTrue(state.invulnerable)
    }

    @Test
    fun `spectate gives the previous game mode back`() {
        val state = FakePlayerState(gameMode = GameMode.CREATIVE)
        val player = fakePlayer(state)

        SpectateService.enterSpectator(player)
        SpectateService.enterSpectator(player) // a second target keeps the first mode
        assertEquals(GameMode.SPECTATOR, state.gameMode)
        assertTrue(SpectateService.isSpectating(player))

        SpectateService.restore(player)
        assertEquals(GameMode.CREATIVE, state.gameMode)
        assertFalse(SpectateService.isSpectating(player))

        SpectateService.restore(player) // nothing remembered: no change
        assertEquals(GameMode.CREATIVE, state.gameMode)
    }
}
