package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOneEntity
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.NamespacedKeyArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.floatArgument
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.locationArgument
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.translatedArgumentError
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.runOwned
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.command.CommandSender
import org.bukkit.damage.DamageSource
import org.bukkit.damage.DamageType
import org.bukkit.entity.Damageable
import org.bukkit.entity.Entity

private val damageTypes get() = RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE)

/** A `minecraft:damage_type` key, suggested from the registry. */
private class DamageTypeArgument(nodeName: String) :
    CustomArgument<DamageType, NamespacedKey>(NamespacedKeyArgument(nodeName), { info ->
        damageTypes.get(info.currentInput)
            ?: throw translatedArgumentError(info.sender, "essentials.damage.unknown-type", "type" to info.input)
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollection {
            damageTypes.keyStream().map { it.asString() }.toList()
        })
    }
}

private fun Argument<*>.damageTypeArgument(nodeName: String, block: Argument<*>.() -> Unit): Argument<*> =
    then(DamageTypeArgument(nodeName).apply(block))

/**
 * `/damage <target> <amount> [<damageType> [at <location> | by <entity> [from <cause>]]]`, the
 * vanilla 26.3 tree. The plain bulk variant is `/surfcore essentials hurt`.
 */
fun damageCommand() = commandTree("damage") {
    withPermission(CorePermissions.Essentials.HURT_COMMAND)

    visibleEntitySelectorArgumentOneEntity("target") {
        floatArgument("amount", min = 0.0f) {
            anyExecutor { sender, args -> damage(sender, args) { DamageSource.builder(DamageType.GENERIC).build() } }

            damageTypeArgument("damageType") {
                anyExecutor { sender, args -> damage(sender, args) { DamageSource.builder(it).build() } }

                literalArgument("at") {
                    locationArgument("location") {
                        anyExecutor { sender, args ->
                            val location = args["location"] as Location
                            damage(sender, args) { DamageSource.builder(it).withDamageLocation(location).build() }
                        }
                    }
                }

                literalArgument("by") {
                    visibleEntitySelectorArgumentOneEntity("entity") {
                        anyExecutor { sender, args ->
                            val entity = args["entity"] as Entity
                            damage(sender, args) {
                                DamageSource.builder(it).withDirectEntity(entity).withCausingEntity(entity).build()
                            }
                        }

                        literalArgument("from") {
                            visibleEntitySelectorArgumentOneEntity("cause") {
                                anyExecutor { sender, args ->
                                    val entity = args["entity"] as Entity
                                    val cause = args["cause"] as Entity
                                    damage(sender, args) {
                                        DamageSource.builder(it).withDirectEntity(entity).withCausingEntity(cause).build()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private inline fun damage(sender: CommandSender, args: CommandArguments, source: (DamageType) -> DamageSource) {
    val target = args["target"] as Entity
    val amount = args["amount"] as Float
    val type = args["damageType"] as DamageType? ?: DamageType.GENERIC

    val damageable = target as? Damageable ?: sender.failTranslated("essentials.damage.not-damageable")
    val damageSource = source(type)

    damageable.runOwned { it.damage(amount.toDouble(), damageSource) }

    sender.sendTranslated("essentials.damage.dealt", "target" to target.name, "amount" to amount.toString())
}
