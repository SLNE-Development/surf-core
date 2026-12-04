package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyEntities
import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.EntityTypeSelection
import dev.slne.surf.core.paper.essentials.command.argument.hashTagEntityTypeArgument
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.runOwned
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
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
            ?: sender.failTranslated("essentials.common.entities-only")

        self.runOwned(::killEntity)

        sender.sendTranslated("essentials.kill.self")
    }

    visibleEntitySelectorArgumentManyEntities("targets", allowEmpty = false) {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_OTHERS)
        nativeExecutor { sender, args ->
            val targets: Collection<Entity> by args

            if (targets.size > MAX_KILL_ENTITIES &&
                !sender.caller.hasPermission(CorePermissions.Essentials.KILL_COMMAND_MANY)
            ) {
                sender.failTranslated("essentials.kill.too-many", "max" to MAX_KILL_ENTITIES, "count" to targets.size)
            }

            targets.forEach {
                it.runOwned(::killEntity)
                if (it is Player) {
                    it.sendTranslated("essentials.kill.killed-by", "player" to sender.caller.name)
                }
            }

            sender.sendTranslated("essentials.kill.killed", "count" to targets.size)
        }
    }

    hashTagEntityTypeArgument("entityType") {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_HASHTAG)
        nativeExecutor { sender, args ->
            val selection = args["entityType"] as EntityTypeSelection

            if (selection.single == EntityType.PLAYER) {
                sender.failTranslated("essentials.kill.no-players")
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
            sender.sendTranslated("essentials.kill.too-many", "max" to MAX_KILL_ENTITIES, "count" to entities.size)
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
        val tag = "#${selection.key.asString()}"
        when {
            amount > 0 && single != null -> sender.sendTranslated(
                "essentials.kill.killed-type",
                "count" to amount,
                "type" to Component.translatable(single.translationKey()),
            )

            amount > 0 -> sender.sendTranslated("essentials.kill.killed-tag", "count" to amount, "tag" to tag)

            single != null -> sender.sendTranslated(
                "essentials.kill.none-type",
                "type" to Component.translatable(single.translationKey()),
            )

            else -> sender.sendTranslated("essentials.kill.none-tag", "tag" to tag)
        }
    }
}
