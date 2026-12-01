package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.DoubleArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.anyExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.entityArgument
import dev.slne.surf.api.minestom.command.dsl.gameModeArgument
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.playerArgument
import dev.slne.surf.api.minestom.command.dsl.playersArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.VisibleLocalPlayerArgument
import dev.slne.surf.core.minestom.essentials.service.GodService
import dev.slne.surf.core.minestom.essentials.service.SpectateService
import dev.slne.surf.core.minestom.essentials.service.teleportTracked
import dev.slne.surf.core.minestom.essentials.util.TargetNoun
import dev.slne.surf.core.minestom.essentials.util.displayName
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.minestom.essentials.util.hasEmptyInventory
import dev.slne.surf.core.minestom.essentials.util.itemsToRemove
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.minestom.essentials.util.speedToMinestom
import dev.slne.surf.core.minestom.essentials.util.targetPlaceholders
import dev.slne.surf.core.minestom.essentials.util.targetsComponent
import dev.slne.surf.core.minestom.essentials.util.topStandingY
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Entity
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerSkin
import net.minestom.server.entity.attribute.Attribute
import net.minestom.server.instance.block.Block
import net.minestom.server.item.Material

/** `[player]` with [othersPermission]: the target of a command that acts on the sender by default. */
internal fun CommandAPICommand.optionalPlayerArgument(othersPermission: String): CommandAPICommand =
    withArguments(VisibleLocalPlayerArgument("player").setOptional(optional = true).withPermission(othersPermission))

/** The `[player]` given, or the sender itself. */
internal fun targetOrSelf(sender: CommandSender, args: dev.slne.surf.api.minestom.command.executor.CommandArguments): Player =
    args.getOptional<Player>("player") ?: sender.requirePlayer()

/** The `targets` and `count` placeholders of the single [player] for a summary text in the language of [sender]. */
private fun singleTarget(sender: CommandSender, player: Player) = targetPlaceholders(sender.language(), listOf(player))

/** The name of an entity as a message placeholder, in the variable colour unless it has its own. */
private fun Entity.variableName(): Component = displayName().colorIfAbsent(Colors.VARIABLE_VALUE)

// ---------------------------------------------------------------- gamemode

/** The client-translated name of [gameMode] in the variable colour. */
private fun gameModeComponent(gameMode: GameMode): Component =
    Component.translatable("gameMode.${gameMode.name.lowercase()}", Colors.VARIABLE_VALUE)

fun gameModeCommand() = commandTree("gamemode") {
    withAliases("gm")
    withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND)
    gameModeArgument("gamemode") {
        anyExecutor { sender, args ->
            val gameMode: GameMode = args.get("gamemode")
            checkGameModePermission(sender, gameMode)
            val player = sender.requirePlayer()

            player.gameMode = gameMode
            player.sendTranslated("essentials.gamemode.self", "gamemode" to gameModeComponent(gameMode))
        }

        playersArgument("target") {
            withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND_OTHERS)
            anyExecutor { sender, args ->
                val gameMode: GameMode = args.get("gamemode")
                val players: List<Player> = args.get("target")
                checkGameModePermission(sender, gameMode)

                players.forEach { it.gameMode = gameMode }

                // "von 3 Spielern": the dative of the common target names.
                sender.sendTranslated(
                    "essentials.gamemode.summary",
                    "targets" to targetsComponent(sender.language(), players, TargetNoun.PLAYERS_DATIVE),
                    "gamemode" to gameModeComponent(gameMode),
                )
                players.forEach { player ->
                    player.sendTranslated("essentials.gamemode.target", "gamemode" to gameModeComponent(gameMode))
                }
            }
        }
    }
}

private fun checkGameModePermission(sender: CommandSender, gameMode: GameMode) {
    if (!sender.hasPermission(CorePermissions.Essentials.gameMode(gameMode.name))) {
        sender.failTranslated("essentials.gamemode.no-permission")
    }
}

// ---------------------------------------------------------------- fly / heal (shortcut + long form)

fun flyShortcut() = commandAPICommand("fly") { configureFly() }
fun healShortcut() = commandAPICommand("heal") { configureHeal() }

internal fun CommandAPICommand.configureFly() {
    withPermission(CorePermissions.Essentials.FLY_COMMAND)
    optionalPlayerArgument(CorePermissions.Essentials.FLY_COMMAND_OTHERS)
    anyExecutor { sender, args ->
        val player = targetOrSelf(sender, args)
        val flying = !player.isAllowFlying
        player.isAllowFlying = flying
        player.isFlying = flying

        if (player != sender) {
            sender.sendTranslated(
                if (flying) "essentials.fly.summary-enabled" else "essentials.fly.summary-disabled",
                *singleTarget(sender, player),
            )
        }
        player.sendTranslated(if (flying) "essentials.fly.enabled" else "essentials.fly.disabled")
    }
}

internal fun CommandAPICommand.configureHeal() {
    withPermission(CorePermissions.Essentials.HEAL_COMMAND)
    optionalPlayerArgument(CorePermissions.Essentials.HEAL_COMMAND_OTHERS)
    anyExecutor { sender, args ->
        val player = targetOrSelf(sender, args)
        player.health = player.getAttributeValue(Attribute.MAX_HEALTH).toFloat()
        player.fireTicks = 0
        player.food = 20
        player.foodSaturation = 5f

        if (player != sender) {
            sender.sendTranslated("essentials.heal.summary", *singleTarget(sender, player))
            player.sendTranslated("essentials.heal.target")
        } else {
            player.sendTranslated("essentials.heal.self")
        }
    }
}

// ---------------------------------------------------------------- god

internal fun CommandAPICommand.configureGod() {
    optionalPlayerArgument(CorePermissions.Essentials.GOD_COMMAND_OTHER)
    anyExecutor { sender, args ->
        val player = targetOrSelf(sender, args)
        val god = GodService.toggle(player.uuid)

        if (player != sender) {
            sender.sendTranslated(
                if (god) "essentials.god.summary-enabled" else "essentials.god.summary-disabled",
                *singleTarget(sender, player),
            )
        }
        player.sendTranslated(if (god) "essentials.god.enabled" else "essentials.god.disabled")
    }
}

// ---------------------------------------------------------------- speed

private const val DEFAULT_WALK_SPEED = 0.1
private const val DEFAULT_FLY_SPEED = 0.05f

private fun setWalkSpeed(player: Player, value: Double) {
    player.getAttribute(Attribute.MOVEMENT_SPEED).baseValue = value
}

private fun checkSpeed(sender: CommandSender, speed: Double) {
    if (speed !in 0.0..10.0) sender.failTranslated("essentials.speed.out-of-range")
}

/** The name of the speed of [labelKey] in the language of [receiver], to insert into a text. */
private fun speedLabel(receiver: CommandSender, labelKey: String): String =
    SurfTranslations.translator.raw(labelKey, receiver.language())

/**
 * `speed` resets both speeds, `speed both <speed>` sets both, `speed walk|fly [speed] [player]` one
 * of them. (A subcommand cannot follow an argument in surf-api's linear commands, so setting both
 * moved from `speed <speed>` to `speed both <speed>`.)
 */
internal fun CommandAPICommand.configureSpeed() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        setWalkSpeed(player, DEFAULT_WALK_SPEED)
        player.flyingSpeed = DEFAULT_FLY_SPEED
        player.sendTranslated("essentials.speed.reset", "kind" to speedLabel(player, "essentials.speed.label-both"))
    }

    withSubcommand(subcommand("both") {
        withArguments(DoubleArgument("speed"))
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val speed: Double = args.get("speed")
            checkSpeed(sender, speed)
            setWalkSpeed(player, speedToMinestom(speed).toDouble())
            player.flyingSpeed = speedToMinestom(speed)
            player.sendTranslated(
                "essentials.speed.set",
                "kind" to speedLabel(player, "essentials.speed.label-both"),
                "speed" to speed,
            )
        }
    })

    withSubcommand(speedSubcommand("walk", "essentials.speed.label-walk", CorePermissions.Essentials.SPEED_COMMAND_WALK, CorePermissions.Essentials.SPEED_COMMAND_WALK_OTHERS) { player, speed ->
        setWalkSpeed(player, speed?.let { speedToMinestom(it).toDouble() } ?: DEFAULT_WALK_SPEED)
    })
    withSubcommand(speedSubcommand("fly", "essentials.speed.label-fly", CorePermissions.Essentials.SPEED_COMMAND_FLY, CorePermissions.Essentials.SPEED_COMMAND_FLY_OTHERS) { player, speed ->
        player.flyingSpeed = speed?.let { speedToMinestom(it) } ?: DEFAULT_FLY_SPEED
    })
}

private fun speedSubcommand(
    name: String,
    labelKey: String,
    permission: String,
    othersPermission: String,
    apply: (Player, Double?) -> Unit,
) = subcommand(name) {
    withPermission(permission)
    withArguments(DoubleArgument("speed").setOptional(optional = true))
    optionalPlayerArgument(othersPermission)
    anyExecutor { sender, args ->
        val speed = args.getOptional<Double>("speed")
        val target = targetOrSelf(sender, args)
        speed?.let { checkSpeed(sender, it) }
        apply(target, speed)

        if (target != sender) {
            sender.sendTranslated(
                if (speed == null) "essentials.speed.summary-reset" else "essentials.speed.summary-set",
                *singleTarget(sender, target),
                "kind" to speedLabel(sender, labelKey),
                "speed" to speed,
            )
        } else {
            target.sendTranslated(
                if (speed == null) "essentials.speed.reset" else "essentials.speed.set",
                "kind" to speedLabel(target, labelKey),
                "speed" to speed,
            )
        }
    }
}

// ---------------------------------------------------------------- teleport random / top

internal fun CommandAPICommand.configureTeleportRandom() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        val viewer = player.asPlayerViewer()
        val selected = MinecraftServer.getConnectionManager().onlinePlayers
            .filter { it != player && !it.hasPermission(CorePermissions.Essentials.TELEPORT_RANDOM_BYPASS) }
            .filter { PlayerVisibility.network.canSee(viewer, it.uuid) }
            .randomOrNull()
            ?: sender.failTranslated("essentials.tpr.no-player")

        teleportTracked(player, selected.instance ?: return@anyExecutor, selected.position)
        player.sendTranslated("essentials.tpr.teleported", "player" to selected.username)
    }
}

/**
 * Teleports [player] onto the highest solid block of their column. Only the loaded chunk is read;
 * Minestom generates nothing here, so an unloaded chunk fails (with a message to [sender]).
 */
private fun teleportToTop(sender: CommandSender, player: Player) {
    val instance = player.instance ?: return
    val position = player.position
    val chunk = instance.getChunkAt(position) ?: sender.failTranslated("essentials.top.chunk-not-loaded")
    val dimension = instance.cachedDimensionType
    val x = position.blockX()
    val z = position.blockZ()
    val y = topStandingY(dimension.minY(), dimension.maxY()) { blockY ->
        chunk.getBlock(x, blockY, z, Block.Getter.Condition.TYPE)?.solid() == true
    } ?: sender.failTranslated("essentials.top.no-block")

    teleportTracked(player, instance, position.withY(y.toDouble()))
}

internal fun CommandAPICommand.configureTop() {
    optionalPlayerArgument(CorePermissions.Essentials.TELEPORT_TOP_COMMAND_OTHERS)
    anyExecutor { sender, args ->
        val player = targetOrSelf(sender, args)
        teleportToTop(sender, player)

        if (player != sender) {
            sender.sendTranslated("essentials.top.summary", *singleTarget(sender, player))
        }
        player.sendTranslated("essentials.top.teleported")
    }
}

// ---------------------------------------------------------------- skin

/** Mojang's skin of [name]; the lookup blocks, so it runs on the IO dispatcher. */
private suspend fun fetchSkin(name: String): PlayerSkin? =
    withContext(Dispatchers.IO) { runCatching { PlayerSkin.fromUsername(name) }.getOrNull() }

internal fun CommandAPICommand.configureSkin() {
    withSubcommand(subcommand("reset") {
        optionalPlayerArgument(CorePermissions.Essentials.SKIN_CHANGE_COMMAND_OTHERS)
        anyExecutorSuspend { sender, args ->
            val target = targetOrSelf(sender, args)
            val self = target == sender
            if (self) {
                sender.sendTranslated("essentials.skin.reset-self-loading")
            } else {
                sender.sendTranslated("essentials.skin.reset-other-loading", "player" to target.username)
            }

            val skin = fetchSkin(target.username) ?: run {
                if (self) {
                    sender.sendTranslated("essentials.skin.reset-self-failed")
                } else {
                    sender.sendTranslated("essentials.skin.reset-other-failed", "player" to target.username)
                }
                return@anyExecutorSuspend
            }
            target.skin = skin

            if (self) {
                sender.sendTranslated("essentials.skin.reset-self")
            } else {
                sender.sendTranslated("essentials.skin.reset-executor", "player" to target.username)
                target.sendTranslated("essentials.skin.reset-target")
            }
        }
    })

    withSubcommand(subcommand("set") { configureSkinSet() })
}

private fun CommandAPICommand.configureSkinSet() {
    withArguments(StringArgument("name"))
    optionalPlayerArgument(CorePermissions.Essentials.SKIN_CHANGE_COMMAND_OTHERS)
    anyExecutorSuspend { sender, args ->
        val name: String = args.get("name")
        val target = targetOrSelf(sender, args)
        val self = target == sender

        if (self) {
            sender.sendTranslated("essentials.skin.set-self-loading")
        } else {
            sender.sendTranslated("essentials.skin.set-other-loading", "skin" to name)
        }

        val skin = fetchSkin(name) ?: run {
            if (self) {
                sender.sendTranslated("essentials.skin.set-self-not-found")
            } else {
                sender.sendTranslated("essentials.skin.set-other-not-found", "skin" to name)
            }
            return@anyExecutorSuspend
        }
        target.skin = skin

        if (self) {
            sender.sendTranslated("essentials.skin.set-self", "skin" to name)
        } else {
            sender.sendTranslated("essentials.skin.set-executor", "player" to target.username)
            target.sendTranslated("essentials.skin.set-target", "skin" to name)
        }
    }
}

// ---------------------------------------------------------------- spectate

fun spectateCommand() = commandTree("spectate") {
    withPermission(CorePermissions.Essentials.SPECTATE_COMMAND)
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        val target = SpectateService.stop(player) ?: sender.failTranslated("essentials.spectate.not-spectating")

        player.sendTranslated("essentials.spectate.stopped", "target" to target.variableName())
    }

    entityArgument("target") {
        anyExecutor { sender, args ->
            val target: Entity = args.get("target")
            val player = sender.requirePlayer()
            spectate(sender, player, target)

            player.sendTranslated("essentials.spectate.target", "target" to target.variableName())
        }

        playerArgument("player") {
            withPermission(CorePermissions.Essentials.SPECTATE_COMMAND_OTHERS)
            anyExecutor { sender, args ->
                val target: Entity = args.get("target")
                val player: Player = args.get("player")
                spectate(sender, player, target)

                sender.sendTranslated(
                    "essentials.spectate.success",
                    "player" to player.username,
                    "target" to target.variableName(),
                )
                player.sendTranslated("essentials.spectate.target", "target" to target.variableName())
            }
        }
    }
}

private fun spectate(sender: CommandSender, player: Player, target: Entity) {
    if (player == target) sender.failTranslated("essentials.spectate.self")
    if (player.instance != target.instance) sender.failTranslated("essentials.spectate.other-world")
    player.gameMode = GameMode.SPECTATOR
    SpectateService.start(player, target)
}

// ---------------------------------------------------------------- clear

fun clearCommand() = commandTree("clear") {
    withPermission(CorePermissions.Essentials.CLEAR_COMMAND)
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        if (player.hasEmptyInventory()) sender.failTranslated("essentials.clear.already-empty")
        player.inventory.clear()
        player.sendTranslated("essentials.clear.cleared")
    }

    playersArgument("targets") {
        withPermission(CorePermissions.Essentials.CLEAR_COMMAND_OTHERS)
        anyExecutor { sender, args -> clearAll(sender, args.get("targets")) }

        then(MaterialArgument("item").apply {
            anyExecutor { sender, args -> clearItems(sender, args.get("targets"), args.get("item"), null) }
            integerArgument("maxCount", min = 0) {
                anyExecutor { sender, args ->
                    clearItems(sender, args.get("targets"), args.get("item"), args.get<Int>("maxCount"))
                }
            }
        })
    }
}

/** The names of [players] in the variable colour, joined like vanilla. */
private fun playerList(players: Collection<Player>): Component =
    players.joinToComponent { Component.text(it.username, Colors.VARIABLE_VALUE) }

private fun clearAll(sender: CommandSender, players: List<Player>) {
    val (alreadyEmpty, cleared) = players.partition { it.hasEmptyInventory() }
    cleared.forEach { player ->
        player.inventory.clear()
        player.sendTranslated("essentials.clear.cleared")
    }

    if (cleared.isNotEmpty()) {
        sender.sendTranslated("essentials.clear.cleared-others", "players" to playerList(cleared))
    }
    if (alreadyEmpty.isNotEmpty()) {
        sender.sendTranslated("essentials.clear.already-empty-others", "players" to playerList(alreadyEmpty))
    }
}

/** Removes up to [maxCount] items of [material] per player; `maxCount` 0 only counts (vanilla). */
private fun clearItems(sender: CommandSender, players: List<Player>, material: Material, maxCount: Int?) {
    val removed = linkedMapOf<Player, Int>()
    val notFound = mutableListOf<Player>()

    for (player in players) {
        val inventory = player.inventory
        val stacks = inventory.itemStacks
        val amounts = stacks.map { if (it.material() == material) it.amount() else 0 }
        val toRemove = itemsToRemove(amounts, maxCount)
        val found = if (maxCount == 0) amounts.sum() else toRemove.sum()

        if (found == 0) {
            notFound += player
            continue
        }
        if (maxCount != 0) {
            toRemove.forEachIndexed { slot, take ->
                if (take > 0) inventory.setItemStack(slot, stacks[slot].withAmount { it - take })
            }
            player.sendTranslated("essentials.clear.removed-target", "amount" to found)
        }
        removed[player] = found
    }

    if (removed.isNotEmpty()) {
        if (maxCount == 0) {
            sender.sendTranslated(
                "essentials.clear.counted",
                "amount" to removed.values.sum(),
                "players" to playerList(removed.keys),
            )
        } else {
            sender.sendTranslated("essentials.clear.removed", "amount" to removed.values.sum(), "inventories" to removed.size)
        }
    }
    if (notFound.isNotEmpty()) {
        sender.sendTranslated("essentials.clear.no-matches", "players" to playerList(notFound))
    }
}
