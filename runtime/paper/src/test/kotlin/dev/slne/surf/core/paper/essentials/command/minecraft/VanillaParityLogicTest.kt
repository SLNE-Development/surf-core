package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.essentials.command.argument.ANY_SOUND_SOURCE_LITERAL
import dev.slne.surf.core.paper.essentials.command.argument.DIFFICULTY_LITERALS
import dev.slne.surf.core.paper.essentials.command.argument.SOUND_SOURCE_LITERALS
import dev.slne.surf.core.paper.essentials.command.argument.difficultyOfLiteral
import dev.slne.surf.core.paper.essentials.command.argument.literal
import dev.slne.surf.core.paper.essentials.command.argument.soundSourceOfLiteral
import net.kyori.adventure.sound.Sound
import org.bukkit.Difficulty
import org.bukkit.GameMode
import org.bukkit.event.player.PlayerKickEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class VanillaParityLogicTest {

    // clear

    @Test
    fun `clear without maxCount takes every stack`() {
        assertEquals(listOf(64, 3, 10), clearRemovalPlan(listOf(64, 3, 10), null))
    }

    @Test
    fun `clear with maxCount stops after maxCount items`() {
        assertEquals(listOf(64, 6, 0), clearRemovalPlan(listOf(64, 10, 5), 70))
    }

    @Test
    fun `clear with maxCount above the total takes everything`() {
        assertEquals(listOf(2, 3), clearRemovalPlan(listOf(2, 3), 100))
    }

    @Test
    fun `clear with maxCount 0 takes nothing`() {
        assertEquals(listOf(0, 0), clearRemovalPlan(listOf(4, 8), 0))
    }

    // ride

    private class Node(val name: String) {
        val passengers = mutableListOf<Node>()
        override fun toString() = name
    }

    private fun check(
        rider: Node,
        vehicle: Node,
        riderVehicle: Node? = null,
        vehicleIsPlayer: Boolean = false,
        sameDimension: Boolean = true,
        allowPlayerVehicle: Boolean = false,
    ) = checkRideMount(rider, vehicle, riderVehicle, vehicleIsPlayer, sameDimension, { it.passengers }, allowPlayerVehicle)

    @Test
    fun `ride mounts an entity on an unrelated vehicle`() {
        assertNull(check(Node("pig"), Node("horse")))
    }

    @Test
    fun `ride refuses a rider that already rides`() {
        assertEquals(RideMountProblem.ALREADY_RIDING, check(Node("a"), Node("b"), riderVehicle = Node("c")))
    }

    @Test
    fun `ride refuses players as vehicle unless allowed`() {
        assertEquals(RideMountProblem.VEHICLE_IS_PLAYER, check(Node("a"), Node("player"), vehicleIsPlayer = true))
        assertNull(check(Node("a"), Node("player"), vehicleIsPlayer = true, allowPlayerVehicle = true))
    }

    @Test
    fun `ride refuses the entity itself`() {
        val a = Node("a")
        assertEquals(RideMountProblem.LOOP, check(a, a))
    }

    @Test
    fun `ride refuses an indirect passenger of the rider`() {
        val bottom = Node("bottom")
        val middle = Node("middle")
        val top = Node("top")
        bottom.passengers += middle
        middle.passengers += top
        assertEquals(RideMountProblem.LOOP, check(bottom, top))
    }

    @Test
    fun `ride refuses another dimension`() {
        assertEquals(RideMountProblem.WRONG_DIMENSION, check(Node("a"), Node("b"), sameDimension = false))
    }

    // sound

    @Test
    fun `sound within range plays at the position`() {
        val playback = planSoundPlayback(0.0, 0.0, 0.0, 10.0, 0.0, 0.0, 1f, 0f)
        assertEquals(SoundPlayback(10.0, 0.0, 0.0, 1f), playback)
    }

    @Test
    fun `sound out of range is skipped without minVolume`() {
        assertNull(planSoundPlayback(0.0, 0.0, 0.0, 17.0, 0.0, 0.0, 1f, 0f))
    }

    @Test
    fun `louder sounds reach further`() {
        assertEquals(32.0, soundRange(2f))
        assertNotNull(planSoundPlayback(0.0, 0.0, 0.0, 30.0, 0.0, 0.0, 2f, 0f))
    }

    @Test
    fun `sound out of range with minVolume plays two blocks from the listener`() {
        val playback = planSoundPlayback(0.0, 0.0, 0.0, 100.0, 0.0, 0.0, 1f, 0.5f)
        assertEquals(SoundPlayback(2.0, 0.0, 0.0, 0.5f), playback)
    }

    @Test
    fun `sound sources map the vanilla literals`() {
        assertEquals(11, SOUND_SOURCE_LITERALS.size)
        for (literal in SOUND_SOURCE_LITERALS) {
            assertNotNull(soundSourceOfLiteral(literal), literal)
        }
        assertEquals(Sound.Source.UI, soundSourceOfLiteral("ui"))
        assertNull(soundSourceOfLiteral(ANY_SOUND_SOURCE_LITERAL))
    }

    // difficulty, gamemode, stop

    @Test
    fun `difficulty literals round trip`() {
        for (literal in DIFFICULTY_LITERALS) {
            assertEquals(literal, difficultyOfLiteral(literal)!!.literal())
        }
        assertEquals(Difficulty.PEACEFUL, difficultyOfLiteral("peaceful"))
        assertNull(difficultyOfLiteral("0"))
    }

    @Test
    fun `game mode literals map to game modes`() {
        assertEquals(
            listOf(GameMode.SURVIVAL, GameMode.CREATIVE, GameMode.ADVENTURE, GameMode.SPECTATOR),
            VANILLA_GAME_MODE_LITERALS.map(::gameModeOfLiteral),
        )
    }

    @Test
    fun `stop does not use the restart cause`() {
        assertEquals(PlayerKickEvent.Cause.UNKNOWN, STOP_KICK_CAUSE)
    }

    // enchant

    @Test
    fun `enchant needs a living entity with an item`() {
        assertEquals(EnchantTargetProblem.NOT_LIVING, enchantTargetProblem(isLiving = false, hasItemInMainHand = false))
        assertEquals(EnchantTargetProblem.NO_ITEM, enchantTargetProblem(isLiving = true, hasItemInMainHand = false))
        assertNull(enchantTargetProblem(isLiving = true, hasItemInMainHand = true))
    }
}
