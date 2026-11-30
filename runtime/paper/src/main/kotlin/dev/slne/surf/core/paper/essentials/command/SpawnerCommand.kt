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
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.plugin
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
    "Zeigt oder ändert einen Spawner",
    "info <pos> | modify delay|count|type|range <pos> ...",
) {
    subcommand("info") {
        posArgument()
        anyExecutor { sender, args ->
            val pos: Location by args

            withSpawner(sender, pos, update = false) { spawner ->
                sender.sendText {
                    appendInfoPrefix()
                    info("Der Spawner versucht alle ")
                    variableValue(spawner.delay)
                    info(" Ticks bis zu ")
                    variableValue(spawner.spawnCount)
                    info(" Entitäten vom Typ ")
                    translatable(spawner.spawnedType?.translationKey() ?: "Unbekannt")
                        .colorIfAbsent(Colors.VARIABLE_VALUE)
                    info(" im Radius von ")
                    variableValue("${spawner.spawnRange} Blöcken")
                    info(" zu spawnen, solange ein Spieler in ")
                    variableValue("${spawner.requiredPlayerRange} Blöcken Entfernung")
                    info(" ist.")
                }
            }
        }
    }

    subcommand("modify") {
        subcommand("delay") {
            posArgument()
            integerArgument("minTicks", min = 0)
            integerArgument("maxTicks", min = 0)

            anyExecutor { sender, args ->
                val pos: Location by args
                val minTicks: Int by args
                val maxTicks: Int by args

                if (minTicks > maxTicks) {
                    failCommand("Die minimale Tick-Anzahl darf die maximale nicht übersteigen.")
                }

                withSpawner(sender, pos) { spawner ->
                    // Raise the maximum first, Bukkit rejects a minimum above the current maximum.
                    spawner.maxSpawnDelay = maxOf(maxTicks, spawner.maxSpawnDelay)
                    spawner.minSpawnDelay = minTicks
                    spawner.maxSpawnDelay = maxTicks

                    sender.sendText {
                        appendSuccessPrefix()
                        success("Der Spawner versucht nun alle ")
                        variableValue("$minTicks bis $maxTicks Ticks")
                        success(" neue Monster zu spawnen.")
                    }
                }
            }
        }

        subcommand("count") {
            posArgument()
            integerArgument("amount", min = 1)

            anyExecutor { sender, args ->
                val pos: Location by args
                val amount: Int by args

                withSpawner(sender, pos) { spawner ->
                    spawner.spawnCount = amount

                    sender.sendText {
                        appendSuccessPrefix()
                        success("Der Spawner spawnt nun ")
                        variableValue("$amount Entitäten")
                        success(" pro Spawn-Versuch.")
                    }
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

                    sender.sendText {
                        appendSuccessPrefix()
                        success("Der Spawner spawnt nun ")
                        translatable(entityType.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                        success(".")
                    }
                }
            }
        }

        subcommand("range") {
            posArgument()
            integerArgument("spawnRange", min = 1)
            integerArgument("requiredPlayerRange", min = 1)

            anyExecutor { sender, args ->
                val pos: Location by args
                val spawnRange: Int by args
                val requiredPlayerRange: Int by args

                withSpawner(sender, pos) { spawner ->
                    spawner.spawnRange = spawnRange
                    spawner.requiredPlayerRange = requiredPlayerRange

                    sender.sendText {
                        appendSuccessPrefix()
                        success("Der Spawner spawnt nun Entitäten in einem Radius von ")
                        variableValue("$spawnRange Blöcken")
                        success(" und benötigt einen Spieler in einem Radius von ")
                        variableValue("$requiredPlayerRange Blöcken")
                        success(".")
                    }
                }
            }
        }
    }
}

private fun CommandAPICommand.posArgument() =
    withArguments(LocationArgument("pos", LocationType.BLOCK_POSITION))

/**
 * Runs [block] with the spawner at [pos] on the thread of its region and saves it afterwards when
 * [update] is set.
 */
private fun withSpawner(sender: CommandSender, pos: Location, update: Boolean = true, block: (CreatureSpawner) -> Unit) {
    Bukkit.getRegionScheduler().run(plugin, pos) {
        val spawner = pos.block.state as? CreatureSpawner
        if (spawner == null) {
            sender.sendText {
                appendErrorPrefix()
                error("Du musst einen Spawner auswählen.")
            }
            return@run
        }

        block(spawner)
        if (update) spawner.update()
    }
}
