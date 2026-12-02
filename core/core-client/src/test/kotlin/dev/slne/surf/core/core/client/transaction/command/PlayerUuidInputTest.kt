package dev.slne.surf.core.core.client.transaction.command

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class PlayerUuidInputTest {
    private val uuid = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")

    @Test
    fun `canonical uuids are parsed`() {
        assertEquals(uuid, PlayerUuidInput.parse("069a79f4-44e9-4726-a5be-fca90e38aaf5"))
        assertEquals(uuid, PlayerUuidInput.parse(" 069A79F4-44E9-4726-A5BE-FCA90E38AAF5 "))
    }

    @Test
    fun `compact uuids without dashes are parsed`() {
        assertEquals(uuid, PlayerUuidInput.parse("069a79f444e94726a5befca90e38aaf5"))
    }

    @Test
    fun `everything else is rejected`() {
        assertNull(PlayerUuidInput.parse(""))
        assertNull(PlayerUuidInput.parse("Notch"))
        assertNull(PlayerUuidInput.parse("1-1-1-1-1"))
        assertNull(PlayerUuidInput.parse("069a79f444e94726a5befca90e38aaf"))
        assertNull(PlayerUuidInput.parse("069a79f4-44e9-4726-a5be-fca90e38aafz"))
    }
}
