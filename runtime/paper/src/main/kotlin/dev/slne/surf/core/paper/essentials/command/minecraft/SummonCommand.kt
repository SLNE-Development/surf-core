package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.paper.command.args.adventureCompoundBinaryTagArgument
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.bridges.SurfPaperNmsEntityBridge
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.plugin
import net.kyori.adventure.nbt.CompoundBinaryTag
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.EntityType

/** The most entities one `/summon` may create (essentials' `<amount>` addition). */
private const val MAX_SUMMON_AMOUNT = 100

/**
 * `/summon <entity> [<pos> [<nbt>]]` after the vanilla 26.3 tree, for any source. Additions: an
 * `<amount>` after `<pos>` or `<nbt>`, and the summoned entity looks the way the source looks
 * (vanilla uses the entity's own rotation).
 */
@Suppress("UnstableApiUsage")
@NmsUseWithCaution
fun summonCommand() = commandTree("summon") {
    withPermission(CorePermissions.Essentials.SUMMON_COMMAND)
    entityTypeArgument("entity") {
        nativeExecutor { sender, args ->
            summon(sender, args, sender.location, null, 1)
        }

        locationArgument("pos") {
            nativeExecutor { sender, args ->
                summon(sender, args, args["pos"] as Location, null, 1)
            }

            adventureCompoundBinaryTagArgument("nbt") {
                nativeExecutor { sender, args ->
                    summon(sender, args, args["pos"] as Location, args["nbt"] as CompoundBinaryTag, 1)
                }

                integerArgument("amount", 1, MAX_SUMMON_AMOUNT) {
                    nativeExecutor { sender, args ->
                        summon(
                            sender,
                            args,
                            args["pos"] as Location,
                            args["nbt"] as CompoundBinaryTag,
                            args["amount"] as Int
                        )
                    }
                }
            }

            integerArgument("amount", 1, MAX_SUMMON_AMOUNT) {
                nativeExecutor { sender, args ->
                    summon(sender, args, args["pos"] as Location, null, args["amount"] as Int)
                }
            }
        }
    }
}

@Suppress("UnstableApiUsage")
@NmsUseWithCaution
private fun summon(
    sender: NativeProxyCommandSender,
    args: CommandArguments,
    position: Location,
    nbt: CompoundBinaryTag?,
    amount: Int,
) {
    val entityType = args["entity"] as EntityType
    if (!entityType.isSpawnable || entityType == EntityType.PLAYER) {
        sender.failTranslated("essentials.summon.not-summonable")
    }
    if (!isInVanillaSpawnableBounds(position.x, position.y, position.z)) {
        sender.failTranslated("essentials.summon.invalid-position")
    }

    val world = position.world ?: sender.world
    val sourceLocation = sender.location
    val location = Location(world, position.x, position.y, position.z, sourceLocation.yaw, sourceLocation.pitch)

    Bukkit.getRegionScheduler().execute(plugin, location) {
        repeat(amount) {
            if (nbt != null) {
                SurfPaperNmsEntityBridge.createEntityByNbt(world, entityType, location, nbt)
            } else {
                world.spawnEntity(location, entityType)
            }
        }
    }

    sender.sendTranslated(
        "essentials.summon.success",
        "count" to amount,
        "entity" to Component.translatable(entityType.translationKey(), Colors.VARIABLE_VALUE),
    )
}
