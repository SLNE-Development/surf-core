package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyEntities
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.TargetNoun
import dev.slne.surf.core.paper.essentials.command.forEachOwned
import dev.slne.surf.core.paper.essentials.command.targetPlaceholders
import org.bukkit.command.CommandSender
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
    visibleEntitySelectorArgumentManyEntities("targets", allowEmpty = false) {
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

    // The item in hand is read and changed on the thread that owns each target.
    executor.forEachOwned(targets, { target ->
        val living = target as? LivingEntity
        val item = living?.equipment?.itemInMainHand
        val problem = enchantTargetProblem(living != null, item != null && !item.isEmpty)
        if (problem == null) {
            if (enchantmentLevel == 0) {
                item!!.removeEnchantment(enchantment)
            } else {
                item!!.addUnsafeEnchantment(enchantment, enchantmentLevel)
            }
            living!!.equipment!!.setItemInMainHand(item)
        }
        problem
    }) { results ->
        val successful = results.filter { it.second == null }.map { it.first as LivingEntity }
        val problems = results.mapNotNull { (target, problem) -> problem?.let { target to it } }.toMap()
        sendEnchantSummary(executor, enchantment, level, successful, problems)
    }
}

private fun sendEnchantSummary(
    executor: CommandSender,
    enchantment: Enchantment,
    level: Int?,
    successful: List<LivingEntity>,
    problems: Map<Entity, EnchantTargetProblem>,
) {
    val enchantmentLevel = level ?: 1
    if (successful.isEmpty()) {
        val single = problems.entries.singleOrNull()
        when (single?.value) {
            EnchantTargetProblem.NOT_LIVING ->
                executor.sendTranslated("essentials.enchantment.not-living", "target" to single.key.name)

            EnchantTargetProblem.NO_ITEM ->
                executor.sendTranslated("essentials.enchantment.no-item", "target" to single.key.name)

            null -> executor.sendTranslated("essentials.enchantment.failed")
        }
        return
    }

    val targetPlaceholders = targetPlaceholders(executor.language(), successful, TargetNoun.ENTITIES)
    when {
        enchantmentLevel == 0 -> executor.sendTranslated(
            "essentials.enchantment.removed",
            *targetPlaceholders,
            "enchantment" to enchantment.description(),
        )

        level != null -> executor.sendTranslated(
            "essentials.enchantment.added-level",
            *targetPlaceholders,
            "enchantment" to enchantment.displayName(enchantmentLevel),
            "level" to enchantmentLevel,
        )

        else -> executor.sendTranslated(
            "essentials.enchantment.added",
            *targetPlaceholders,
            "enchantment" to enchantment.displayName(enchantmentLevel),
        )
    }
}
