package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity

/** Highest level the command accepts (enchantment levels are stored up to 255). */
internal const val MAX_ENCHANT_LEVEL = 255

/** Why an entity of `enchant` gets no enchantment, like vanilla's per-target failures. */
internal enum class EnchantTargetProblem { NOT_LIVING, NO_ITEM }

internal fun enchantTargetProblem(isLiving: Boolean, hasItemInMainHand: Boolean): EnchantTargetProblem? = when {
    !isLiving -> EnchantTargetProblem.NOT_LIVING
    !hasItemInMainHand -> EnchantTargetProblem.NO_ITEM
    else -> null
}

/**
 * `enchantment <targets> <enchantment> [<level>]` (alias `enchant`) after vanilla's `enchant`:
 * entity targets (living entities with an item in the main hand), level 0..255 (default 1).
 * Unlike vanilla, enchanting is unsafe: levels above the maximum and incompatible items work;
 * level 0 removes the enchantment.
 */
fun enchantmentCommand() = commandTree("enchantment") {
    withAliases("enchant")
    withPermission(CorePermissions.Essentials.ENCHANTMENT_COMMAND)
    entitySelectorArgumentManyEntities("targets", allowEmpty = false) {
        enchantmentArgument("enchantment") {
            enchantExecutor()
            integerArgument("level", min = 0, max = MAX_ENCHANT_LEVEL) {
                enchantExecutor()
            }
        }
    }
}

private fun Argument<*>.enchantExecutor() = anyExecutor { executor, args ->
    val targets: Collection<Entity> by args
    val enchantment: Enchantment by args
    val level = args.getOptional("level").orElse(null) as Int?
    val enchantmentLevel = level ?: 1

    val successful = mutableListOf<LivingEntity>()
    val problems = mutableMapOf<Entity, EnchantTargetProblem>()

    for (target in targets) {
        val living = target as? LivingEntity
        val item = living?.equipment?.itemInMainHand
        val problem = enchantTargetProblem(living != null, item != null && !item.isEmpty)
        if (problem != null) {
            problems[target] = problem
            continue
        }

        if (enchantmentLevel == 0) {
            item!!.removeEnchantment(enchantment)
        } else {
            item!!.addUnsafeEnchantment(enchantment, enchantmentLevel)
        }
        living!!.equipment!!.setItemInMainHand(item)
        successful.add(living)
    }

    if (successful.isEmpty()) {
        executor.sendText {
            appendErrorPrefix()
            val single = problems.entries.singleOrNull()
            when (single?.value) {
                EnchantTargetProblem.NOT_LIVING -> {
                    variableValue(single.key.name)
                    error(" kann keine Verzauberung erhalten.")
                }

                EnchantTargetProblem.NO_ITEM -> {
                    variableValue(single.key.name)
                    error(" hält kein Item in der Haupthand.")
                }

                null -> error("Es konnte keinem Entity die Verzauberung vergeben werden.")
            }
        }
        return@anyExecutor
    }

    executor.sendText {
        appendSuccessPrefix()
        if (enchantmentLevel == 0) {
            success("Du hast ")
            append(enchantment.description())
            success(" von ")
        } else {
            success("Du hast ")
            append(enchantment.displayName(enchantmentLevel))
            level?.let {
                success(" auf Stufe ")
                variableValue(enchantmentLevel)
            }
            success(" an ")
        }
        if (successful.size == 1) {
            variableValue(successful.single().name)
        } else {
            variableValue(successful.size)
            success(" Entities")
        }
        success(if (enchantmentLevel == 0) " entfernt." else " vergeben.")
    }
}
