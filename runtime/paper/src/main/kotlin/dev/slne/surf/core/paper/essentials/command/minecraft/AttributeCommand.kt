package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.NamespacedKeyArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeInstance
import org.bukkit.attribute.AttributeModifier
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity

/**
 * The vanilla `attribute` tree:
 * `attribute <target> <attribute> get [<scale>] | base get [<scale>] | base set <value> | base reset
 * | modifier add <id> <value> add_value|add_multiplied_base|add_multiplied_total
 * | modifier remove <id> | modifier value get <id> [<scale>]`.
 */
fun attributeCommand() = commandTree("attribute") {
    withPermission(CorePermissions.Essentials.ATTRIBUTE_COMMAND)
    entitySelectorArgumentOneEntity("target") {
        then(AttributeArgument("attribute").apply {
            literalArgument("get") {
                attributeExecutor { executor, target, attribute, instance, args ->
                    sendValue(executor, "Der Wert", target, attribute, instance.value, args)
                }
                doubleArgument("scale") {
                    attributeExecutor { executor, target, attribute, instance, args ->
                        sendValue(executor, "Der Wert", target, attribute, instance.value, args)
                    }
                }
            }

            literalArgument("base") {
                literalArgument("get") {
                    attributeExecutor { executor, target, attribute, instance, args ->
                        sendValue(executor, "Der Basiswert", target, attribute, instance.baseValue, args)
                    }
                    doubleArgument("scale") {
                        attributeExecutor { executor, target, attribute, instance, args ->
                            sendValue(executor, "Der Basiswert", target, attribute, instance.baseValue, args)
                        }
                    }
                }
                literalArgument("set") {
                    doubleArgument("value") {
                        attributeExecutor { executor, target, attribute, instance, args ->
                            val value: Double by args
                            instance.baseValue = value
                            sendBaseChanged(executor, target, attribute, value)
                        }
                    }
                }
                literalArgument("reset") {
                    attributeExecutor { executor, target, attribute, instance, _ ->
                        instance.baseValue = instance.defaultValue
                        sendBaseChanged(executor, target, attribute, instance.defaultValue)
                    }
                }
            }

            literalArgument("modifier") {
                literalArgument("add") {
                    namespacedKeyArgument("id") {
                        doubleArgument("value") {
                            for ((literal, operation) in MODIFIER_OPERATIONS) {
                                literalArgument(literal) {
                                    attributeExecutor { executor, target, attribute, instance, args ->
                                        val id: NamespacedKey by args
                                        val value: Double by args

                                        if (instance.getModifier(id) != null) {
                                            executor.sendError {
                                                error("Der Modifikator ")
                                                variableValue(id.asString())
                                                error(" existiert bereits für das Attribut ")
                                                appendAttribute(attribute)
                                                error(" von ")
                                                variableValue(target.name)
                                                error(".")
                                            }
                                            return@attributeExecutor
                                        }

                                        instance.addModifier(AttributeModifier(id, value, operation))

                                        executor.sendText {
                                            appendSuccessPrefix()
                                            success("Der Modifikator ")
                                            variableValue(id.asString())
                                            success(" wurde zum Attribut ")
                                            appendAttribute(attribute)
                                            success(" von ")
                                            variableValue(target.name)
                                            success(" hinzugefügt.")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                literalArgument("remove") {
                    namespacedKeyArgument("id") {
                        attributeExecutor { executor, target, attribute, instance, args ->
                            val id: NamespacedKey by args
                            if (instance.getModifier(id) == null) {
                                executor.sendMissingModifier(id, target, attribute)
                                return@attributeExecutor
                            }

                            instance.removeModifier(id)

                            executor.sendText {
                                appendSuccessPrefix()
                                success("Der Modifikator ")
                                variableValue(id.asString())
                                success(" wurde vom Attribut ")
                                appendAttribute(attribute)
                                success(" von ")
                                variableValue(target.name)
                                success(" entfernt.")
                            }
                        }
                    }
                }

                literalArgument("value") {
                    literalArgument("get") {
                        namespacedKeyArgument("id") {
                            attributeExecutor { executor, target, attribute, instance, args ->
                                sendModifierValue(executor, target, attribute, instance, args)
                            }
                            doubleArgument("scale") {
                                attributeExecutor { executor, target, attribute, instance, args ->
                                    sendModifierValue(executor, target, attribute, instance, args)
                                }
                            }
                        }
                    }
                }
            }
        })
    }
}

/** Vanilla's modifier operation literals. */
private val MODIFIER_OPERATIONS = listOf(
    "add_value" to AttributeModifier.Operation.ADD_NUMBER,
    "add_multiplied_base" to AttributeModifier.Operation.ADD_SCALAR,
    "add_multiplied_total" to AttributeModifier.Operation.MULTIPLY_SCALAR_1,
)

/** An attribute from the registry; bare keys (`max_health`) resolve to `minecraft:`. */
private class AttributeArgument(nodeName: String) :
    CustomArgument<Attribute, NamespacedKey>(NamespacedKeyArgument(nodeName), { info ->
        Registry.ATTRIBUTE.get(info.currentInput) ?: throw CustomArgumentException.fromAdventureComponent {
            buildText {
                appendErrorPrefix()
                error("Das Attribut ${info.input} existiert nicht.")
            }
        }
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollection<CommandSender> {
            Registry.ATTRIBUTE.map { it.key.asString() }
        })
    }
}

/** Resolves the living target and its attribute instance like vanilla, or sends the vanilla error. */
private inline fun Argument<*>.attributeExecutor(
    crossinline block: (CommandSender, LivingEntity, Attribute, AttributeInstance, CommandArguments) -> Unit
) {
    anyExecutor { executor, args ->
        val target: Entity by args
        val attribute: Attribute by args

        val living = target as? LivingEntity ?: run {
            executor.sendError {
                variableValue(target.name)
                error(" ist kein Lebewesen.")
            }
            return@anyExecutor
        }
        val instance = living.getAttribute(attribute) ?: run {
            executor.sendError {
                variableValue(target.name)
                error(" hat das Attribut ")
                appendAttribute(attribute)
                error(" nicht.")
            }
            return@anyExecutor
        }

        block(executor, living, attribute, instance, args)
    }
}

/** The value vanilla returns as command result: `value * scale`, truncated (the scale defaults to 1). */
internal fun scaledAttributeValue(value: Double, scale: Double?): Int = (value * (scale ?: 1.0)).toInt()

private fun sendValue(
    executor: CommandSender,
    label: String,
    target: Entity,
    attribute: Attribute,
    value: Double,
    args: CommandArguments,
) {
    val scale = args["scale"] as Double?
    executor.sendText {
        appendInfoPrefix()
        info("$label des Attributs ")
        appendAttribute(attribute)
        info(" von ")
        variableValue(target.name)
        info(" ist ")
        variableValue(value.toString())
        if (scale != null) {
            info(" (skaliert: ")
            variableValue(scaledAttributeValue(value, scale))
            info(")")
        }
        info(".")
    }
}

private fun sendBaseChanged(executor: CommandSender, target: Entity, attribute: Attribute, value: Double) {
    executor.sendText {
        appendSuccessPrefix()
        success("Der Basiswert des Attributs ")
        appendAttribute(attribute)
        success(" von ")
        variableValue(target.name)
        success(" wurde auf ")
        variableValue(value.toString())
        success(" gesetzt.")
    }
}

private fun sendModifierValue(
    executor: CommandSender,
    target: Entity,
    attribute: Attribute,
    instance: AttributeInstance,
    args: CommandArguments,
) {
    val id: NamespacedKey by args
    val modifier = instance.getModifier(id) ?: run {
        executor.sendMissingModifier(id, target, attribute)
        return
    }
    val scale = args["scale"] as Double?

    executor.sendText {
        appendInfoPrefix()
        info("Der Modifikator ")
        variableValue(id.asString())
        info(" des Attributs ")
        appendAttribute(attribute)
        info(" von ")
        variableValue(target.name)
        info(" hat den Wert ")
        variableValue(modifier.amount.toString())
        if (scale != null) {
            info(" (skaliert: ")
            variableValue(scaledAttributeValue(modifier.amount, scale))
            info(")")
        }
        info(".")
    }
}

private fun CommandSender.sendMissingModifier(id: NamespacedKey, target: Entity, attribute: Attribute) =
    sendError {
        error("Der Modifikator ")
        variableValue(id.asString())
        error(" existiert nicht für das Attribut ")
        appendAttribute(attribute)
        error(" von ")
        variableValue(target.name)
        error(".")
    }

private fun SurfComponentBuilder.appendAttribute(attribute: Attribute) {
    translatable(attribute.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
}

private inline fun CommandSender.sendError(crossinline block: SurfComponentBuilder.() -> Unit) = sendText {
    appendErrorPrefix()
    block()
}
