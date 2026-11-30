package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.client.join.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component

/**
 * The `maintenance` join gate of the proxy: global maintenance refuses the network login, server
 * maintenance refuses connections to that server. Holders of [CorePermissions.Maintenance.BYPASS]
 * pass both. The refusal is written in the player's language.
 */
object MaintenanceRequirement : JoinRequirement {
    const val ID = "maintenance"

    override suspend fun check(attempt: JoinAttempt): Component? {
        val server = attempt.server
        val refused = if (server == null) {
            MaintenanceService.globalEnabled
        } else {
            MaintenanceService.isServerEnabled(server)
        }

        if (!refused || attempt.hasPermission(CorePermissions.Maintenance.BYPASS)) {
            return null
        }

        return MaintenanceMessages.disconnect(attempt.language(), server)
    }
}
