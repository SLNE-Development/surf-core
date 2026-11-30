package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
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
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.api.minestom.command.dsl.playersArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.VisibleLocalPlayerArgument
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.service.GodService
import dev.slne.surf.core.minestom.essentials.service.SpectateService
import dev.slne.surf.core.minestom.essentials.service.teleportTracked
import dev.slne.surf.core.minestom.essentials.util.hasEmptyInventory
import dev.slne.surf.core.minestom.essentials.util.itemsToRemove
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.speedToMinestom
import dev.slne.surf.core.minestom.essentials.util.topStandingY
import dev.slne.surf.core.minestom.essentials.util.variableEntity
import dev.slne.surf.core.minestom.essentials.util.variableGameMode
import dev.slne.surf.core.minestom.essentials.util.variableTranslatable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

// ---------------------------------------------------------------- gamemode

fun gameModeCommand() = commandTree("gamemode") {
    withAliases("gm")
    withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND)
    gameModeArgument("gamemode") {
        anyExecutor { sender, args ->
            val gameMode: GameMode = args.get("gamemode")
            checkGameModePermission(sender, gameMode)
            val player = sender.requirePlayer()

            player.gameMode = gameMode
            player.sendText {
                appendSuccessPrefix()
                success("Dein Spielmodus wurde zu ")
                variableGameMode(gameMode)
                success(" geändert.")
            }
        }

        playersArgument("target") {
            withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND_OTHERS)
            anyExecutor { sender, args ->
                val gameMode: GameMode = args.get("gamemode")
                val players: List<Player> = args.get("target")
                checkGameModePermission(sender, gameMode)

                players.forEach { it.gameMode = gameMode }

                sender.sendText {
                    appendSuccessPrefix()
                    success("Der Spielmodus von ")
                    if (players.size == 1) variableValue(players.first().username) else variableValue("${players.size} Spielern")
                    success(" wurde zu ")
                    variableGameMode(gameMode)
                    success(" geändert.")
                }
                players.forEach { player ->
                    player.sendText {
                        appendInfoPrefix()
                        info("Dein Spielmodus wurde zu ")
                        variableGameMode(gameMode)
                        info(" geändert.")
                    }
                }
            }
        }
    }
}

private fun checkGameModePermission(sender: CommandSender, gameMode: GameMode) {
    if (!sender.hasPermission(CorePermissions.Essentials.gameMode(gameMode.name))) {
        failCommand("Du hast keine Berechtigung, in diesen Spielmodus zu wechseln!")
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
            sender.sendText {
                appendSuccessPrefix()
                variableValue(player.username)
                success(if (flying) " kann nun fliegen." else " kann nun nicht mehr fliegen.")
            }
        }
        player.sendText {
            appendSuccessPrefix()
            success(if (flying) "Du kannst nun fliegen." else "Du kannst nun nicht mehr fliegen.")
        }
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
            sender.sendText {
                appendSuccessPrefix()
                variableValue(player.username)
                success(" wurde geheilt.")
            }
            player.sendText {
                appendSuccessPrefix()
                success("Du wurdest geheilt.")
            }
        } else {
            player.sendText {
                appendSuccessPrefix()
                success("Du hast dich geheilt.")
            }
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
            sender.sendText {
                appendSuccessPrefix()
                variableValue(player.username)
                success(" ist nun ")
                variableValue(if (god) "unverwundbar." else "verwundbar.")
            }
        }
        player.sendText {
            appendSuccessPrefix()
            success("Du bist nun ")
            variableValue(if (god) "unverwundbar." else "verwundbar.")
        }
    }
}

// ---------------------------------------------------------------- speed

private const val DEFAULT_WALK_SPEED = 0.1
private const val DEFAULT_FLY_SPEED = 0.05f

private fun setWalkSpeed(player: Player, value: Double) {
    player.getAttribute(Attribute.MOVEMENT_SPEED).baseValue = value
}

private fun checkSpeed(speed: Double) {
    if (speed !in 0.0..10.0) failCommand("Die Geschwindigkeit muss zwischen 0 und 10 liegen.")
}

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
        player.sendText {
            appendSuccessPrefix()
            success("Deine Geh- und Fluggeschwindigkeit wurde zurückgesetzt.")
        }
    }

    withSubcommand(subcommand("both") {
        withArguments(DoubleArgument("speed"))
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val speed: Double = args.get("speed")
            checkSpeed(speed)
            setWalkSpeed(player, speedToMinestom(speed).toDouble())
            player.flyingSpeed = speedToMinestom(speed)
            player.sendText {
                appendSuccessPrefix()
                success("Deine Geh- und Fluggeschwindigkeit wurde auf ")
                variableValue(speed.toString())
                success(" gesetzt.")
            }
        }
    })

    withSubcommand(speedSubcommand("walk", "Geh", CorePermissions.Essentials.SPEED_COMMAND_WALK, CorePermissions.Essentials.SPEED_COMMAND_WALK_OTHERS) { player, speed ->
        setWalkSpeed(player, speed?.let { speedToMinestom(it).toDouble() } ?: DEFAULT_WALK_SPEED)
    })
    withSubcommand(speedSubcommand("fly", "Flug", CorePermissions.Essentials.SPEED_COMMAND_FLY, CorePermissions.Essentials.SPEED_COMMAND_FLY_OTHERS) { player, speed ->
        player.flyingSpeed = speed?.let { speedToMinestom(it) } ?: DEFAULT_FLY_SPEED
    })
}

private fun speedSubcommand(
    name: String,
    label: String,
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
        speed?.let(::checkSpeed)
        apply(target, speed)

        when {
            target != sender && speed != null -> sender.sendText {
                appendSuccessPrefix()
                success("Du hast die ${label}geschwindigkeit von ")
                variableValue(target.username)
                success(" auf ")
                variableValue(speed.toString())
                success(" gesetzt.")
            }

            target != sender -> sender.sendText {
                appendSuccessPrefix()
                success("Du hast die ${label}geschwindigkeit von ")
                variableValue(target.username)
                success(" zurückgesetzt.")
            }

            speed != null -> target.sendText {
                appendSuccessPrefix()
                success("Deine ${label}geschwindigkeit wurde auf ")
                variableValue(speed.toString())
                success(" gesetzt.")
            }

            else -> target.sendText {
                appendSuccessPrefix()
                success("Deine ${label}geschwindigkeit wurde zurückgesetzt.")
            }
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
            ?: failCommand("Es wurde kein Spieler gefunden, zu dem du teleportiert werden kannst.")

        teleportTracked(player, selected.instance ?: return@anyExecutor, selected.position)
        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest zu ")
            variableValue(selected.username)
            success(" teleportiert.")
        }
    }
}

/**
 * Teleports [player] onto the highest solid block of their column. Only the loaded chunk is read;
 * Minestom generates nothing here, so an unloaded chunk fails.
 */
private fun teleportToTop(player: Player) {
    val instance = player.instance ?: return
    val position = player.position
    val chunk = instance.getChunkAt(position) ?: failCommand("Der Chunk ist nicht geladen.")
    val dimension = instance.cachedDimensionType
    val x = position.blockX()
    val z = position.blockZ()
    val y = topStandingY(dimension.minY(), dimension.maxY()) { blockY ->
        chunk.getBlock(x, blockY, z, Block.Getter.Condition.TYPE)?.solid() == true
    } ?: failCommand("Es wurde kein Block gefunden.")

    teleportTracked(player, instance, position.withY(y.toDouble()))
}

internal fun CommandAPICommand.configureTop() {
    optionalPlayerArgument(CorePermissions.Essentials.TELEPORT_TOP_COMMAND_OTHERS)
    anyExecutor { sender, args ->
        val player = targetOrSelf(sender, args)
        teleportToTop(player)

        if (player != sender) {
            sender.sendText {
                appendSuccessPrefix()
                variableValue(player.username)
                success(" wurde zum höchsten Block teleportiert.")
            }
        }
        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest zum höchsten Block teleportiert.")
        }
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
            sender.sendText {
                appendInfoPrefix()
                if (self) info("Deine Skin-Daten werden zurückgesetzt...") else {
                    info("Die Skin-Daten von ")
                    variableValue(target.username)
                    info(" werden zurückgesetzt...")
                }
            }

            val skin = fetchSkin(target.username) ?: run {
                sender.sendText {
                    appendErrorPrefix()
                    if (self) error("Deine Skin-Daten konnten nicht zurückgesetzt werden.") else {
                        error("Die Skin-Daten von ")
                        variableValue(target.username)
                        error(" konnten nicht zurückgesetzt werden.")
                    }
                }
                return@anyExecutorSuspend
            }
            target.skin = skin

            if (self) {
                sender.sendText {
                    appendSuccessPrefix()
                    success("Deine Skin-Daten wurden erfolgreich zurückgesetzt.")
                }
            } else {
                sender.sendText {
                    appendSuccessPrefix()
                    success("Die Skin-Daten von ")
                    variableValue(target.username)
                    success(" wurden zurückgesetzt.")
                }
                target.sendText {
                    appendInfoPrefix()
                    info("Deine Skin-Daten wurden zurückgesetzt.")
                }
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

        sender.sendText {
            appendInfoPrefix()
            if (self) info("Die Skin-Daten werden geladen...") else {
                info("Die Skin-Daten von ")
                variableValue(name)
                info(" werden geladen...")
            }
        }

        val skin = fetchSkin(name) ?: run {
            sender.sendText {
                appendErrorPrefix()
                if (self) error("Der Skin konnte nicht gefunden werden.") else {
                    error("Der Skin von ")
                    variableValue(name)
                    error(" konnte nicht gefunden werden.")
                }
            }
            return@anyExecutorSuspend
        }
        target.skin = skin

        if (self) {
            sender.sendText {
                appendSuccessPrefix()
                success("Dein Skin wurde erfolgreich zu ")
                variableValue(name)
                success(" geändert.")
            }
        } else {
            sender.sendText {
                appendSuccessPrefix()
                success("Der Skin von ")
                variableValue(target.username)
                success(" wurde geändert.")
            }
            target.sendText {
                appendInfoPrefix()
                info("Dein Skin wurde zu ")
                variableValue(name)
                info(" geändert.")
            }
        }
    }
}

// ---------------------------------------------------------------- spectate

fun spectateCommand() = commandTree("spectate") {
    withPermission(CorePermissions.Essentials.SPECTATE_COMMAND)
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        val target = SpectateService.stop(player) ?: failCommand("Du beobachtest gerade keinen Spieler.")

        player.sendText {
            appendSuccessPrefix()
            success("Du beobachtest nun nicht mehr ")
            variableEntity(target)
            success(".")
        }
    }

    entityArgument("target") {
        anyExecutor { sender, args ->
            val target: Entity = args.get("target")
            val player = sender.requirePlayer()
            spectate(player, target)

            player.sendText {
                appendSuccessPrefix()
                success("Du beobachtest nun ")
                variableEntity(target)
                success(".")
            }
        }

        playerArgument("player") {
            withPermission(CorePermissions.Essentials.SPECTATE_COMMAND_OTHERS)
            anyExecutor { sender, args ->
                val target: Entity = args.get("target")
                val player: Player = args.get("player")
                spectate(player, target)

                sender.sendText {
                    appendSuccessPrefix()
                    variableValue(player.username)
                    success(" beobachtet nun ")
                    variableEntity(target)
                    success(".")
                }
                player.sendText {
                    appendSuccessPrefix()
                    success("Du beobachtest nun ")
                    variableEntity(target)
                    success(".")
                }
            }
        }
    }
}

private fun spectate(player: Player, target: Entity) {
    if (player == target) failCommand("Du kannst dich nicht selbst beobachten.")
    if (player.instance != target.instance) failCommand("Das Ziel befindet sich in einer anderen Welt.")
    player.gameMode = GameMode.SPECTATOR
    SpectateService.start(player, target)
}

// ---------------------------------------------------------------- clear

fun clearCommand() = commandTree("clear") {
    withPermission(CorePermissions.Essentials.CLEAR_COMMAND)
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        if (player.hasEmptyInventory()) failCommand("Dein Inventar ist bereits leer.")
        player.inventory.clear()
        player.sendText {
            appendSuccessPrefix()
            success("Dein Inventar wurde geleert.")
        }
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

private fun clearAll(sender: CommandSender, players: List<Player>) {
    val (alreadyEmpty, cleared) = players.partition { it.hasEmptyInventory() }
    cleared.forEach { player ->
        player.inventory.clear()
        player.sendText {
            appendSuccessPrefix()
            success("Dein Inventar wurde geleert.")
        }
    }

    if (cleared.isNotEmpty()) {
        sender.sendText {
            appendSuccessPrefix()
            success("Das Inventar von ")
            variableValue(cleared.joinToString(", ") { it.username })
            success(" wurde geleert.")
        }
    }
    if (alreadyEmpty.isNotEmpty()) {
        sender.sendText {
            appendErrorPrefix()
            error("Das Inventar von ")
            variableValue(alreadyEmpty.joinToString(", ") { it.username })
            error(" war bereits leer.")
        }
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
            player.sendText {
                appendSuccessPrefix()
                success("Es wurden ")
                variableValue(found.toString())
                success(" Items aus deinem Inventar entfernt.")
            }
        }
        removed[player] = found
    }

    if (removed.isNotEmpty()) {
        sender.sendText {
            appendSuccessPrefix()
            if (maxCount == 0) {
                success("Es wurden ${removed.values.sum()} passende Items in ${removed.size} Inventaren gefunden.")
            } else {
                success("Es wurden ${removed.values.sum()} Items aus ${removed.size} Inventaren entfernt.")
            }
        }
    }
    if (notFound.isNotEmpty()) {
        sender.sendText {
            appendErrorPrefix()
            error("In den Inventaren von ")
            variableValue(notFound.joinToString(", ") { it.username })
            error(" wurden keine ")
            variableTranslatable(material.translationKey())
            error(" gefunden.")
        }
    }
}
