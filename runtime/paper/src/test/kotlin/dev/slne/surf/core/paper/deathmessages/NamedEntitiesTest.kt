package dev.slne.surf.core.paper.deathmessages

import dev.slne.surf.core.paper.deathmessages.listeners.namedEntities
import java.util.*
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.HoverEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NamedEntitiesTest {
    private fun name(name: String, uuid: UUID): Component =
        Component.text(name).hoverEvent(HoverEvent.showEntity(Key.key("minecraft:player"), uuid, Component.text(name)))

    @Test
    fun `finds the killer and the assisting player in the arguments of a vanilla message`() {
        val victim = UUID.randomUUID()
        val attacker = UUID.randomUUID()
        // "%1$s was doomed to fall by %2$s"
        val message = Component.translatable("death.fell.assist", name("Victim", victim), name("Admin", attacker))

        assertEquals(setOf(victim, attacker), namedEntities(message))
    }

    @Test
    fun `finds names nested in children and in arguments of arguments`() {
        val owner = UUID.randomUUID()
        val message = Component.text("x").append(
            Component.translatable("death.attack.explosion.player", Component.text("v"), Component.translatable("wrap", name("Admin", owner))),
        )

        assertEquals(setOf(owner), namedEntities(message))
    }

    @Test
    fun `a message without entity hovers names nobody`() {
        assertEquals(emptySet<UUID>(), namedEntities(Component.translatable("death.attack.lava", Component.text("v"))))
        assertEquals(emptySet<UUID>(), namedEntities(null))
    }
}
