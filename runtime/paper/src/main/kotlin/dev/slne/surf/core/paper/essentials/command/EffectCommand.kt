package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyEntities
import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOneEntity
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.minecraft.commandSourceEntity
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/** Vanilla bounds of `effect give … <seconds> <amplifier>`. */
internal const val EFFECT_MAX_SECONDS = 1_000_000
internal const val EFFECT_MAX_AMPLIFIER = 255

/** Vanilla default duration when `<seconds>` is omitted: 30 seconds. */
private const val EFFECT_DEFAULT_SECONDS = 30

/**
 * Duration in ticks vanilla uses for `effect give`: `null` seconds → 30 s, instant effects run one
 * tick per "second", `infinite` → [PotionEffect.INFINITE_DURATION].
 */
internal fun effectDurationTicks(seconds: Int?, infinite: Boolean, instant: Boolean): Int = when {
    infinite -> PotionEffect.INFINITE_DURATION
    instant -> seconds ?: 1
    else -> (seconds ?: EFFECT_DEFAULT_SECONDS) * 20
}

fun effectCommand() = commandTree("effect") {
    withPermission(CorePermissions.Essentials.EFFECT_COMMAND)

    // essentials addition: list the active effects of the source or of a target.
    literalArgument("list") {
        anyExecutor { executor, _ ->
            val target = executor.commandSourceEntity() as? LivingEntity
                ?: executor.failTranslated("essentials.effect.list-no-target")
            sendEffectList(executor, target)
        }
        visibleEntitySelectorArgumentOneEntity("target") {
            anyExecutor { executor, args ->
                val target: Entity by args
                val living = target as? LivingEntity
                    ?: executor.failTranslated("essentials.effect.not-living", "entity" to target.name)
                sendEffectList(executor, living)
            }
        }
    }

    literalArgument("give") {
        visibleEntitySelectorArgumentManyEntities("targets") {
            potionEffectArgument("effect") {
                giveExecutor(infinite = false)
                integerArgument("seconds", 1, EFFECT_MAX_SECONDS) {
                    giveExecutor(infinite = false)
                    integerArgument("amplifier", 0, EFFECT_MAX_AMPLIFIER) {
                        giveExecutor(infinite = false)
                        booleanArgument("hideParticles") { giveExecutor(infinite = false) }
                    }
                }
                literalArgument("infinite") {
                    giveExecutor(infinite = true)
                    integerArgument("amplifier", 0, EFFECT_MAX_AMPLIFIER) {
                        giveExecutor(infinite = true)
                        booleanArgument("hideParticles") { giveExecutor(infinite = true) }
                    }
                }
            }
        }
    }

    literalArgument("clear") {
        anyExecutor { executor, _ ->
            val target = executor.commandSourceEntity() as? LivingEntity
                ?: executor.failTranslated("essentials.effect.clear-no-target")

            executor.forEachOwned(listOf(target), { it.clearActivePotionEffects() }) { results ->
                if (results.none { it.second }) executor.failTranslated("essentials.effect.clear-self-none")
                executor.sendTranslated("essentials.effect.clear-self")
            }
        }

        visibleEntitySelectorArgumentManyEntities("targets") {
            anyExecutor { executor, args ->
                val targets: Collection<Entity> by args
                executor.forEachOwned(targets.filterIsInstance<LivingEntity>(), { it.clearActivePotionEffects() }) { results ->
                    val cleared = results.filter { it.second }.map { it.first }
                    if (cleared.isEmpty()) executor.failTranslated("essentials.effect.clear-none")

                    executor.sendTranslated("essentials.effect.clear-all", "targets" to effectTargets(executor, cleared))
                }
            }

            potionEffectArgument("effect") {
                anyExecutor { executor, args ->
                    val targets: Collection<Entity> by args
                    val effect: PotionEffectType by args
                    val living = targets.filterIsInstance<LivingEntity>()
                    executor.forEachOwned(living, { target ->
                        target.hasPotionEffect(effect).also { if (it) target.removePotionEffect(effect) }
                    }) { results ->
                        val cleared = results.filter { it.second }.map { it.first }
                        if (cleared.isEmpty()) executor.failTranslated("essentials.effect.clear-effect-none")

                        executor.sendTranslated(
                            "essentials.effect.clear-effect",
                            "effect" to effectName(effect),
                            "targets" to effectTargets(executor, cleared),
                        )
                    }
                }
            }
        }
    }
}

private fun Argument<*>.giveExecutor(infinite: Boolean) {
    anyExecutor { executor, args ->
        val targets: Collection<Entity> by args
        val effect: PotionEffectType by args
        val seconds = args["seconds"] as Int?
        val amplifier = args["amplifier"] as Int? ?: 0
        val hideParticles = args["hideParticles"] as Boolean? ?: false

        val duration = effectDurationTicks(seconds, infinite, effect.isInstant)
        val potionEffect = PotionEffect(effect, duration, amplifier, false, !hideParticles)
        executor.forEachOwned(targets.filterIsInstance<LivingEntity>(), { it.addPotionEffect(potionEffect) }) { results ->
            val affected = results.filter { it.second }.map { it.first }
            sendGiveSummary(executor, affected, effect, amplifier, infinite, seconds)
        }
    }
}

private fun sendGiveSummary(
    executor: CommandSender,
    affected: List<LivingEntity>,
    effect: PotionEffectType,
    amplifier: Int,
    infinite: Boolean,
    seconds: Int?,
) {
    if (affected.isEmpty()) executor.failTranslated("essentials.effect.give-none")

    val level = if (amplifier > 0) {
        executor.translate("essentials.effect.give-level", "level" to amplifier + 1)
    } else {
        Component.empty()
    }
    val durationText = if (infinite) {
        executor.translate("essentials.effect.duration-infinite")
    } else {
        executor.translate("essentials.effect.duration-seconds", "seconds" to (seconds ?: EFFECT_DEFAULT_SECONDS))
    }

    executor.sendTranslated(
        "essentials.effect.give",
        "effect" to effectName(effect),
        "level" to level,
        "duration" to durationText,
        "targets" to effectTargets(executor, affected),
    )
}

private fun sendEffectList(executor: CommandSender, target: LivingEntity) =
    executor.forEachOwned(listOf(target), { it.activePotionEffects }) { results ->
        val effects = results.singleOrNull()?.second.orEmpty()
        if (effects.isEmpty()) executor.failTranslated("essentials.effect.list-empty", "entity" to target.name)

        executor.sendTranslated(
            "essentials.effect.list",
            "entity" to target.name,
            "count" to effects.size,
            "effects" to effects.joinToComponent { effectName(it.type) },
        )
    }

private fun effectName(effect: PotionEffectType): Component =
    Component.translatable(effect.translationKey(), Colors.VARIABLE_VALUE)

/** The name of the only target, or the number of targets, in the language of [receiver]. */
private fun effectTargets(receiver: CommandSender, targets: Collection<Entity>): Component =
    if (targets.size == 1) {
        Component.text(targets.first().name, Colors.VARIABLE_VALUE)
    } else {
        receiver.translate("essentials.effect.targets", "count" to targets.size)
    }
