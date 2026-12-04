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
    fun `self-granted fly is dropped once the permission is gone`() {
        val state = FakePlayerState(permissions = mutableSetOf(CorePermissions.Essentials.FLY_COMMAND))
        val player = fakePlayer(state)
        fly.setFlying(player, flying = true, save = true, selfGranted = true)

        state.permissions.clear()
        fly.updateFlying(player)

        assertFalse(state.allowFlight)
        assertFalse(state.flying)
        assertFalse(fly.isFlyingSaved(player))
        assertFalse(state.data.containsKey(EssentialsKeys.FLYING_SELF_GRANTED.key))
    }

    @Test
    fun `stored fly without the self-granted flag is dropped once the permission is gone`() {
        val state = FakePlayerState()
        val player = fakePlayer(state)
        // data written before the flag existed: only FLYING is stored
        EssentialsKeys.FLY.set(player.persistentDataContainer, EssentialsKeys.FLYING, true)

        fly.updateFlying(player)

        assertFalse(state.allowFlight)
        assertFalse(fly.isFlyingSaved(player))
    }

    @Test
    fun `fly given by staff stays without the permission`() {
        val state = FakePlayerState()
        val player = fakePlayer(state)
        fly.setFlying(player, flying = true, save = true, selfGranted = false)
        state.allowFlight = false // reset by the game (world change)

        fly.updateFlying(player)

        assertTrue(state.allowFlight)
        assertTrue(fly.isFlyingSaved(player))
    }

    @Test
    fun `staff switching fly on again unbinds it from the permission`() {
        val state = FakePlayerState(permissions = mutableSetOf(CorePermissions.Essentials.FLY_COMMAND))
        val player = fakePlayer(state)
        fly.setFlying(player, flying = true, save = true, selfGranted = true)
        fly.setFlying(player, flying = true, save = true, selfGranted = false)

        state.permissions.clear()
        state.allowFlight = false
        fly.updateFlying(player)

        assertTrue(state.allowFlight)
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

    /** The game mode change as [FlyCorrectionListener] drives it, without the one tick delay. */
    private fun changeGameMode(state: FakePlayerState, player: org.bukkit.entity.Player, mode: GameMode) {
        val was = state.gameMode.allowsFlight()
        val will = mode.allowsFlight()
        if (!was && will) {
            fly.enteredFlightMode(player)
            state.gameMode = mode
            return
        }
        val previous = if (was && !will) fly.takeRemembered(player) else null
        state.gameMode = mode
        if (was && !will) state.allowFlight = false // the game takes the flight of the mode away
        fly.leftFlightMode(player, previous)
    }

    @Test
    fun `fly off in creative stays off after leaving creative`() {
        val state = FakePlayerState(permissions = mutableSetOf(CorePermissions.Essentials.FLY_COMMAND))
        val player = fakePlayer(state)
        fly.setFlying(player, flying = true, save = true)

        changeGameMode(state, player, GameMode.CREATIVE)
        assertTrue(fly.isFlyEnabled(player))
        fly.setFlying(player, flying = false, save = true)
        changeGameMode(state, player, GameMode.SURVIVAL)

        assertFalse(state.allowFlight)
        assertFalse(fly.isFlyingSaved(player))
    }

    @Test
    fun `fly choice in creative replaces flight granted otherwise`() {
        val state = FakePlayerState(allowFlight = true, permissions = mutableSetOf(CorePermissions.Essentials.FLY_COMMAND))
        val player = fakePlayer(state) // flight from another plugin, no stored /fly

        changeGameMode(state, player, GameMode.CREATIVE)
        fly.setFlying(player, flying = true, save = true)
        fly.setFlying(player, flying = false, save = true)
        changeGameMode(state, player, GameMode.SURVIVAL)

        assertFalse(state.allowFlight)
    }

    @Test
    fun `flight granted otherwise comes back after creative`() {
        val state = FakePlayerState(allowFlight = true, flying = true)
        val player = fakePlayer(state)

        changeGameMode(state, player, GameMode.CREATIVE)
        changeGameMode(state, player, GameMode.SURVIVAL)

        assertTrue(state.allowFlight)
        assertTrue(state.flying)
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
        GodService.setGod(player, true, selfGranted = true)

        GodService.checkPermission(player)
        assertTrue(state.invulnerable)

        state.permissions.clear()
        GodService.checkPermission(player)
        assertFalse(state.invulnerable)
        assertTrue(state.data.isEmpty())
    }

    @Test
    fun `god given by staff stays without the permission`() {
        val state = FakePlayerState()
        val player = fakePlayer(state)
        GodService.setGod(player, true, selfGranted = false)

        GodService.checkPermission(player)
        assertTrue(state.invulnerable)

        GodService.setGod(player, false)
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

    @Test
    fun `spectate remembers the mode set after a stale record`() {
        val state = FakePlayerState(gameMode = GameMode.CREATIVE)
        val player = fakePlayer(state)

        SpectateService.enterSpectator(player)
        state.gameMode = GameMode.SURVIVAL // /gamemode survival by staff, the record stays
        SpectateService.enterSpectator(player)

        SpectateService.restore(player)
        assertEquals(GameMode.SURVIVAL, state.gameMode)
    }
}
