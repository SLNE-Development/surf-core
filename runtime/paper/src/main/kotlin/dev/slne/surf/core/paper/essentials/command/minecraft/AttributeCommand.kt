package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOneEntity
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.NamespacedKeyArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.translatedArgumentError
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.forEachOwned
import net.kyori.adventure.text.Component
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
    visibleEntitySelectorArgumentOneEntity("target") {
        then(AttributeArgument("attribute").apply {
            literalArgument("get") {
                attributeExecutor { executor, target, attribute, instance, args ->
                    sendValue(executor, "essentials.attribute.value", target, attribute, instance.value, args)
                }
                doubleArgument("scale") {
                    attributeExecutor { executor, target, attribute, instance, args ->
                        sendValue(executor, "essentials.attribute.value", target, attribute, instance.value, args)
                    }
                }
            }

            literalArgument("base") {
                literalArgument("get") {
                    attributeExecutor { executor, target, attribute, instance, args ->
                        sendValue(executor, "essentials.attribute.base-value", target, attribute, instance.baseValue, args)
                    }
                    doubleArgument("scale") {
                        attributeExecutor { executor, target, attribute, instance, args ->
                            sendValue(executor, "essentials.attribute.base-value", target, attribute, instance.baseValue, args)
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
                                            executor.sendModifierMessage("essentials.attribute.modifier-exists", id, target, attribute)
                                            return@attributeExecutor
                                        }

                                        instance.addModifier(AttributeModifier(id, value, operation))

                                        executor.sendModifierMessage("essentials.attribute.modifier-added", id, target, attribute)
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
                                executor.sendModifierMessage("essentials.attribute.modifier-missing", id, target, attribute)
                                return@attributeExecutor
                            }

                            instance.removeModifier(id)

                            executor.sendModifierMessage("essentials.attribute.modifier-removed", id, target, attribute)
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
        Registry.ATTRIBUTE.get(info.currentInput)
            ?: throw translatedArgumentError(info.sender, "essentials.attribute.not-found", "attribute" to info.input)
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

        val living = target as? LivingEntity
            ?: executor.failTranslated("essentials.attribute.not-living", "target" to target.name)

        // Attributes are entity state: read and changed on the thread that owns the target.
        executor.forEachOwned(listOf(living), { entity ->
            val instance = entity.getAttribute(attribute) ?: executor.failTranslated(
                "essentials.attribute.missing",
                "target" to entity.name,
                "attribute" to attributeComponent(attribute),
            )
            block(executor, entity, attribute, instance, args)
        }) {}
    }
}

/** The value vanilla returns as command result: `value * scale`, truncated (the scale defaults to 1). */
internal fun scaledAttributeValue(value: Double, scale: Double?): Int = (value * (scale ?: 1.0)).toInt()

/** Sends [key] (`essentials.attribute.value` or `.base-value`), with `-scaled` when a scale was given. */
private fun sendValue(
    executor: CommandSender,
    key: String,
    target: Entity,
    attribute: Attribute,
    value: Double,
    args: CommandArguments,
) {
    val scale = args["scale"] as Double?
    executor.sendTranslated(
        if (scale != null) "$key-scaled" else key,
        "attribute" to attributeComponent(attribute),
        "target" to target.name,
        "value" to value.toString(),
        "scaled" to scale?.let { scaledAttributeValue(value, it) },
    )
}

private fun sendBaseChanged(executor: CommandSender, target: Entity, attribute: Attribute, value: Double) {
    executor.sendTranslated(
        "essentials.attribute.base-set",
        "attribute" to attributeComponent(attribute),
        "target" to target.name,
        "value" to value.toString(),
    )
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
        executor.sendModifierMessage("essentials.attribute.modifier-missing", id, target, attribute)
        return
    }
    val scale = args["scale"] as Double?

    executor.sendTranslated(
        if (scale != null) "essentials.attribute.modifier-value-scaled" else "essentials.attribute.modifier-value",
        "id" to id.asString(),
        "attribute" to attributeComponent(attribute),
        "target" to target.name,
        "value" to modifier.amount.toString(),
        "scaled" to scale?.let { scaledAttributeValue(modifier.amount, it) },
    )
}

private fun CommandSender.sendModifierMessage(key: String, id: NamespacedKey, target: Entity, attribute: Attribute) =
    sendTranslated(
        key,
        "id" to id.asString(),
        "attribute" to attributeComponent(attribute),
        "target" to target.name,
    )

private fun attributeComponent(attribute: Attribute): Component =
    Component.translatable(attribute.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
