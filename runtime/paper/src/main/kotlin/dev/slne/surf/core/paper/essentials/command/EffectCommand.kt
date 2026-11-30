package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.minecraft.vanillaSourceEntity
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
            val target = executor.vanillaSourceEntity() as? LivingEntity ?: run {
                executor.sendError("Bitte gib ein Lebewesen an, dessen Effekte angezeigt werden sollen.")
                return@anyExecutor
            }
            sendEffectList(executor, target)
        }
        entitySelectorArgumentOneEntity("target") {
            anyExecutor { executor, args ->
                val target: Entity by args
                val living = target as? LivingEntity ?: run {
                    executor.sendError("${target.name} ist kein Lebewesen.")
                    return@anyExecutor
                }
                sendEffectList(executor, living)
            }
        }
    }

    literalArgument("give") {
        entitySelectorArgumentManyEntities("targets") {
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
            val target = executor.vanillaSourceEntity() as? LivingEntity ?: run {
                executor.sendError("Bitte gib an, von welchen Lebewesen die Effekte entfernt werden sollen.")
                return@anyExecutor
            }
            if (target.activePotionEffects.isEmpty()) {
                executor.sendError("Du hast keine aktiven Effekte.")
                return@anyExecutor
            }

            target.clearActivePotionEffects()

            executor.sendText {
                appendSuccessPrefix()
                success("Du hast alle deine Effekte entfernt.")
            }
        }

        entitySelectorArgumentManyEntities("targets") {
            anyExecutor { executor, args ->
                val targets: Collection<Entity> by args
                val cleared = targets.filterIsInstance<LivingEntity>().filter { it.clearActivePotionEffects() }

                if (cleared.isEmpty()) {
                    executor.sendError("Es konnten keine Effekte entfernt werden.")
                    return@anyExecutor
                }

                executor.sendText {
                    appendSuccessPrefix()
                    success("Du hast alle Effekte von ")
                    appendTargets(cleared)
                    success(" entfernt.")
                }
            }

            potionEffectArgument("effect") {
                anyExecutor { executor, args ->
                    val targets: Collection<Entity> by args
                    val effect: PotionEffectType by args
                    val cleared = targets.filterIsInstance<LivingEntity>().filter { it.hasPotionEffect(effect) }
                    cleared.forEach { it.removePotionEffect(effect) }

                    if (cleared.isEmpty()) {
                        executor.sendError("Keines der Ziele hatte diesen Effekt.")
                        return@anyExecutor
                    }

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Du hast den Effekt ")
                        translatable(effect.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                        success(" von ")
                        appendTargets(cleared)
                        success(" entfernt.")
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
        val affected = targets.filterIsInstance<LivingEntity>().filter { it.addPotionEffect(potionEffect) }

        if (affected.isEmpty()) {
            executor.sendError("Der Effekt konnte keinem Ziel gegeben werden.")
            return@anyExecutor
        }

        executor.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            translatable(effect.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
            if (amplifier > 0) {
                success(" (Stufe ")
                variableValue(amplifier + 1)
                success(")")
            }
            success(" für ")
            variableValue(if (infinite) "unbegrenzt" else "${seconds ?: EFFECT_DEFAULT_SECONDS} Sekunden")
            success(" an ")
            appendTargets(affected)
            success(" vergeben.")
        }
    }
}

private fun sendEffectList(executor: CommandSender, target: LivingEntity) {
    val effects = target.activePotionEffects
    if (effects.isEmpty()) {
        executor.sendError("${target.name} hat keine aktiven Effekte.")
        return
    }

    executor.sendText {
        appendInfoPrefix()
        variableValue(target.name)
        info(" hat aktuell ")
        variableValue(effects.size)
        info(" aktive Effekte: ")

        effects.forEachIndexed { index, effect ->
            translatable(effect.type.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)

            if (index < effects.size - 1) {
                append {
                    spacer(", ")
                }
            }
        }
    }
}

private fun SurfComponentBuilder.appendTargets(targets: Collection<Entity>) {
    if (targets.size == 1) {
        variableValue(targets.first().name)
    } else {
        variableValue("${targets.size} Zielen")
    }
}

private fun CommandSender.sendError(message: String) = sendText {
    appendErrorPrefix()
    error(message)
}
