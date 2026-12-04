package dev.slne.surf.core.core.common.transaction

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.util.*

class TransferIdentifiersTest {

    @Test
    fun `the receiver side is derived deterministically and differs from the sender side`() {
        val sender = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")

        assertEquals(TransferIdentifiers.receiverSide(sender), TransferIdentifiers.receiverSide(sender))
        assertNotEquals(sender, TransferIdentifiers.receiverSide(sender))
        assertNotEquals(TransferIdentifiers.receiverSide(sender), TransferIdentifiers.receiverSide(UUID.randomUUID()))
    }
}
