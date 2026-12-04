package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.LocationArgument
import dev.jorel.commandapi.arguments.LocationType
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.entityTypeArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.plugin
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.block.CreatureSpawner
import org.bukkit.command.CommandSender
import org.bukkit.entity.EntityType

/**
 * `/surfcore essentials spawner info <pos>` and
 * `… spawner modify delay|count|type|range <pos> …`: shows or changes a monster spawner.
 */
fun spawnerAction() = PaperAdminAction(
    "spawner",
    CorePermissions.Essentials.SPAWNER_COMMAND,
    "essentials.admin.help.spawner",
    "info <pos> | modify delay|count|type|range <pos> ...",
) {
    subcommand("info") {
        posArgument()
        anyExecutor { sender, args ->
            val pos: Location by args

            withSpawner(sender, pos, update = false) { spawner ->
                val type = spawner.spawnedType?.let { Component.translatable(it.translationKey(), Colors.VARIABLE_VALUE) }
                    ?: sender.translate("essentials.spawner.unknown-type")

                sender.sendTranslated(
                    "essentials.spawner.info",
                    "delay" to spawner.delay,
                    "count" to spawner.spawnCount,
                    "type" to type,
                    "range" to spawner.spawnRange,
                    "player-range" to spawner.requiredPlayerRange,
                )
            }
        }
    }

    subcommand("modify") {
        subcommand("delay") {
            posArgument()
            integerArgument("minTicks", min = 0)
            // Bukkit requires a positive maximum delay.
            integerArgument("maxTicks", min = 1)

            anyExecutor { sender, args ->
                val pos: Location by args
                val minTicks: Int by args
                val maxTicks: Int by args

                if (minTicks > maxTicks) {
                    sender.failTranslated("essentials.spawner.min-above-max")
                }

                withSpawner(sender, pos) { spawner ->
                    // Raise the maximum first, Bukkit rejects a minimum above the current maximum.
                    spawner.maxSpawnDelay = maxOf(maxTicks, spawner.maxSpawnDelay)
                    spawner.minSpawnDelay = minTicks
                    spawner.maxSpawnDelay = maxTicks

                    sender.sendTranslated("essentials.spawner.delay", "min" to minTicks, "max" to maxTicks)
                }
            }
        }

        subcommand("count") {
            posArgument()
            integerArgument("amount", min = 1, max = MAX_SPAWN_COUNT)

            anyExecutor { sender, args ->
                val pos: Location by args
                val amount: Int by args

                withSpawner(sender, pos) { spawner ->
                    spawner.spawnCount = amount

                    sender.sendTranslated("essentials.spawner.count", "amount" to amount)
                }
            }
        }

        subcommand("type") {
            posArgument()
            entityTypeArgument("entityType")

            anyExecutor { sender, args ->
                val pos: Location by args
                val entityType: EntityType by args

                withSpawner(sender, pos) { spawner ->
                    spawner.spawnedType = entityType

                    sender.sendTranslated(
                        "essentials.spawner.type",
                        "type" to Component.translatable(entityType.translationKey(), Colors.VARIABLE_VALUE),
                    )
                }
            }
        }

        subcommand("range") {
            posArgument()
            integerArgument("spawnRange", min = 1, max = MAX_SPAWNER_RANGE)
            integerArgument("requiredPlayerRange", min = 1, max = MAX_SPAWNER_RANGE)

            anyExecutor { sender, args ->
                val pos: Location by args
                val spawnRange: Int by args
                val requiredPlayerRange: Int by args

                withSpawner(sender, pos) { spawner ->
                    spawner.spawnRange = spawnRange
                    spawner.requiredPlayerRange = requiredPlayerRange

                    sender.sendTranslated(
                        "essentials.spawner.range",
                        "range" to spawnRange,
                        "player-range" to requiredPlayerRange,
                    )
                }
            }
        }
    }
}

/** Upper bounds that keep a spawner from overloading its region. */
internal const val MAX_SPAWN_COUNT = 64
internal const val MAX_SPAWNER_RANGE = 64

private fun CommandAPICommand.posArgument() =
    withArguments(LocationArgument("pos", LocationType.BLOCK_POSITION))

/**
 * Runs [block] with the spawner at [pos] on the thread of its region and saves it afterwards when
 * [update] is set. The command has returned by then, so a failure is sent to [sender] here.
 */
private fun withSpawner(sender: CommandSender, pos: Location, update: Boolean = true, block: (CreatureSpawner) -> Unit) {
    Bukkit.getRegionScheduler().run(plugin, pos) {
        val spawner = pos.block.state as? CreatureSpawner
        if (spawner == null) {
            sender.sendTranslated("essentials.spawner.no-spawner")
            return@run
        }

        try {
            sender.sendingFailures {
                block(spawner)
                if (update) spawner.update()
            }
        } catch (e: IllegalArgumentException) {
            sender.sendTranslated("essentials.spawner.failed", "reason" to (e.message ?: e.javaClass.simpleName))
        }
    }
}
