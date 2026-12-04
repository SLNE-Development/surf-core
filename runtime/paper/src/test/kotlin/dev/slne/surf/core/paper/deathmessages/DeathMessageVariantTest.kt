package dev.slne.surf.core.paper.deathmessages

import dev.slne.surf.core.paper.deathmessages.deathmessages.DeathMessageVariant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeathMessageVariantTest {
    @Test
    fun `a receiver who may not see the dead player gets nothing`() {
        assertEquals(DeathMessageVariant.NONE, DeathMessageVariant.of(seesVictim = false, seesKiller = true))
        assertEquals(DeathMessageVariant.NONE, DeathMessageVariant.of(seesVictim = false, seesKiller = false))
    }

    @Test
    fun `a receiver who may not see the killer gets the message without them`() {
        assertEquals(DeathMessageVariant.WITHOUT_KILLER, DeathMessageVariant.of(seesVictim = true, seesKiller = false))
    }

    @Test
    fun `everybody else gets the full message`() {
        assertEquals(DeathMessageVariant.FULL, DeathMessageVariant.of(seesVictim = true, seesKiller = true))
    }
}
