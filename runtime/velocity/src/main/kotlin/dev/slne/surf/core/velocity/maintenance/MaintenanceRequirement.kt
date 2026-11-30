package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component

/**
 * The `maintenance` join gate of the proxy: global maintenance refuses the network login, server
 * maintenance refuses connections to that server. Holders of [CorePermissions.Maintenance.BYPASS]
 * pass both.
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

        return if (server == null) networkInMaintenance else serverInMaintenance(server)
    }

    val networkInMaintenance = buildText {
        appendDisconnectMessage("DER SERVER BEFINDET SICH IM WARTUNGSMODUS", {
            variableValue("Zurzeit werden Wartungen am Server durchgeführt.")
            appendNewline()
            spacer("Weitere Informationen findest du in unserem Discord.")
        }, {
            append(CommonComponents.RETRY_LATER_FOOTER)
        })
    }

    fun serverInMaintenance(server: String) = buildText {
        appendDisconnectMessage("SERVER IN WARTUNGSMODUS", {
            variableValue("Der Server ")
            variableValue(server)
            variableValue(" befindet sich im Wartungsmodus.")
            appendNewline()
            spacer("Weitere Informationen findest du in unserem Discord.")
        }, {
            append(CommonComponents.RETRY_LATER_FOOTER)
        })
    }
}
