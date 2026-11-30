package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.essentials.command.argument.EntityTypeSelection
import dev.slne.surf.core.paper.essentials.command.argument.hashTagEntityTypeArgument
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.bukkit.command.CommandSender
import org.bukkit.damage.DamageSource
import org.bukkit.damage.DamageType
import org.bukkit.entity.Damageable
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player

private const val MAX_KILL_ENTITIES = 100

/**
 * `/kill [<targets>]` after the vanilla 26.3 tree, for any source (without targets the executing
 * entity dies). Kills like vanilla with `minecraft:generic_kill`. Additions: the entity cap and
 * `#<entity type|tag>` for every such entity on the server.
 */
@Suppress("UnstableApiUsage")
fun killCommand() = commandTree("kill") {
    withPermission(CorePermissions.Essentials.KILL_COMMAND)
    nativeExecutor { sender, _ ->
        val self = sender.callee as? Entity
            ?: failCommand("Dieser Befehl kann nur von einer Entität ausgeführt werden.")

        killEntity(self)

        sender.sendText {
            appendSuccessPrefix()
            success("Du wurdest getötet.")
        }
    }

    entitySelectorArgumentManyEntities("targets", allowEmpty = false) {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_OTHERS)
        nativeExecutor { sender, args ->
            val targets: Collection<Entity> by args

            if (targets.size > MAX_KILL_ENTITIES &&
                !sender.caller.hasPermission(CorePermissions.Essentials.KILL_COMMAND_MANY)
            ) {
                failCommand("Du kannst maximal $MAX_KILL_ENTITIES Entitäten auf einmal töten. (${targets.size})")
            }

            targets.forEach {
                killEntity(it)
                if (it is Player) {
                    it.sendText {
                        appendSuccessPrefix()
                        success("Du wurdest von ")
                        variableValue(sender.caller.name)
                        success(" getötet.")
                    }
                }
            }

            sender.sendText {
                appendSuccessPrefix()
                success("Du hast ")
                variableValue(targets.size.toString())
                success(" Entität(en) getötet.")
            }
        }
    }

    hashTagEntityTypeArgument("entityType") {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_HASHTAG)
        nativeExecutor { sender, args ->
            val selection = args["entityType"] as EntityTypeSelection

            if (selection.single == EntityType.PLAYER) {
                failCommand("Du kannst keine Spieler mit diesem Befehl töten. Verwende stattdessen /kill @a.")
            }

            killAllOfType(sender.caller, selection)
        }
    }
}

/** Vanilla `/kill`: lethal `generic_kill` damage, entities that cannot take damage are removed. */
@Suppress("UnstableApiUsage")
private fun killEntity(entity: Entity) {
    if (entity is Damageable) {
        entity.damage(Float.MAX_VALUE.toDouble(), DamageSource.builder(DamageType.GENERIC_KILL).build())
    } else {
        entity.remove()
    }
}

private fun killAllOfType(sender: CommandSender, selection: EntityTypeSelection) {
    val types = selection.types - EntityType.PLAYER

    plugin.launch(plugin.globalRegionDispatcher) {
        val entities = server.worlds.flatMap { world ->
            world.entities.filter { it.type in types }
        }

        if (entities.size > MAX_KILL_ENTITIES && !sender.hasPermission(
                CorePermissions.Essentials.KILL_COMMAND_MANY
            )
        ) {
            sender.sendText {
                appendErrorPrefix()
                error("Du kannst maximal $MAX_KILL_ENTITIES Entitäten auf einmal töten.")
                spacer(" (${entities.size})")
            }
            return@launch
        }

        val semaphore = Semaphore(100)

        val amount = coroutineScope {
            entities.map { entity ->
                async {
                    semaphore.withPermit {
                        withContext(plugin.entityDispatcher(entity)) {
                            killEntity(entity)
                            1
                        }
                    }
                }
            }.awaitAll().sum()
        }

        val single = selection.single
        if (amount > 0) {
            sender.sendText {
                appendSuccessPrefix()
                success("Du hast ")
                variableValue(amount.toString())
                if (single != null) {
                    success(" Entität(en) vom Typ ")
                    translatable(single.translationKey())
                } else {
                    success(" Entität(en) aus ")
                    variableValue("#${selection.key.asString()}")
                }
                success(" getötet.")
            }
        } else {
            sender.sendText {
                appendErrorPrefix()
                if (single != null) {
                    error("Es wurden keine Entitäten vom Typ ")
                    translatable(single.translationKey())
                } else {
                    error("Es wurden keine Entitäten aus ")
                    variableValue("#${selection.key.asString()}")
                }
                error(" gefunden.")
            }
        }
    }
}
