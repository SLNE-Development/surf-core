package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyEntities
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.doubleArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import org.bukkit.entity.Damageable
import org.bukkit.entity.Entity

/**
 * `/surfcore essentials hurt <targets> <amount>`: plain damage to many entities. The vanilla-shaped
 * `/damage` lives in [dev.slne.surf.core.paper.essentials.command.minecraft.damageCommand].
 */
fun hurtAction() = PaperAdminAction(
    "hurt",
    CorePermissions.Essentials.HURT_COMMAND,
    "essentials.admin.help.hurt",
    "<targets> <amount>",
) {
    visibleEntitySelectorArgumentManyEntities("targets", allowEmpty = false)
    doubleArgument("amount", min = 0.0)

    anyExecutor { sender, args ->
        val targets: Collection<Entity> by args
        val amount: Double by args

        val damageable = targets.filterIsInstance<Damageable>()
        if (damageable.isEmpty()) {
            sender.failTranslated("essentials.hurt.no-damageable")
        }

        for (target in damageable) {
            target.runOwned { it.damage(amount) }
        }

        sender.sendTranslated(
            "essentials.hurt.hurt",
            *targetPlaceholders(sender.language(), damageable, TargetNoun.ENTITIES),
            "amount" to amount,
        )
    }
}
