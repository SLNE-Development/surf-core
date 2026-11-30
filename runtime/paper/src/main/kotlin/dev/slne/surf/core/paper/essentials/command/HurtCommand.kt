package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.doubleArgument
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyEntities
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.failCommand
import org.bukkit.entity.Damageable
import org.bukkit.entity.Entity

/**
 * `/surfcore essentials hurt <targets> <amount>`: plain damage to many entities. The vanilla-shaped
 * `/damage` lives in [dev.slne.surf.core.paper.essentials.command.minecraft.damageCommand].
 */
fun hurtAction() = PaperAdminAction(
    "hurt",
    CorePermissions.Essentials.HURT_COMMAND,
    "Fügt Entitäten Schaden zu",
    "<targets> <amount>",
) {
    entitySelectorArgumentManyEntities("targets", allowEmpty = false)
    doubleArgument("amount", min = 0.0)

    anyExecutor { sender, args ->
        val targets: Collection<Entity> by args
        val amount: Double by args

        val damageable = targets.filterIsInstance<Damageable>()
        if (damageable.isEmpty()) {
            failCommand("Keines der Ziele kann Schaden nehmen.")
        }

        for (target in damageable) {
            target.runOwned { it.damage(amount) }
        }

        sender.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            targets(damageable, "Entitäten")
            success(" ")
            variableValue("${amount}x")
            success(" geschlagen.")
        }
    }
}
