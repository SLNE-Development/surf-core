package dev.slne.surf.core.paper.essentials.service

import java.util.*
import org.bukkit.Location
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LastLocationServiceTest {
    @Test
    fun `a location without a loaded world is not offered and quit forgets it`() {
        val service = LastLocationService()
        val uuid = UUID.randomUUID()

        service.setLatestLocation(uuid, Location(null, 1.0, 2.0, 3.0))
        assertNull(service.getLatestLocation(uuid))

        service.forget(uuid)
        assertNull(service.getLatestLocation(uuid))
    }
}
