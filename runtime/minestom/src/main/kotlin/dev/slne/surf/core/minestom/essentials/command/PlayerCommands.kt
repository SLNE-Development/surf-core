package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.core.util.dateTimeFormatter
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.instanceArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.VisibleLocalPlayerArgument
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.config.essentialsConfig
import dev.slne.surf.core.minestom.essentials.service.LastLocationService
import dev.slne.surf.core.minestom.essentials.service.teleportTracked
import dev.slne.surf.core.minestom.essentials.util.displayName
import dev.slne.surf.core.minestom.essentials.util.requireItemInHand
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.wrapWords
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.luckperms.api.LuckPermsProvider
import net.minestom.server.MinecraftServer
import net.minestom.server.component.DataComponents
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.inventory.Inventory
import net.minestom.server.inventory.InventoryType
import net.minestom.server.item.ItemStack
import net.minestom.server.sound.SoundEvent
import net.minestom.server.tag.Tag

/** The player commands of essentials on Minestom: spawn, back, hat, trash, rename, sign, suicide. */
fun registerPlayerCommands() {
    spawnCommand()
    backCommand()
    hatCommand()
    trashCommand()
    renameCommand()
    signCommand()
    suicideCommand()
}

private fun spawnCommand() = commandTree("spawn") {
    withPermission(CorePermissions.Essentials.SPAWN_COMMAND)
    playerExecutor { player, _ ->
        val instance = player.instance ?: return@playerExecutor
        player.sendText {
            appendInfoPrefix()
            info("Du wirst zum Spawn teleportiert...")
        }

        teleportTracked(player, instance, essentialsConfig.spawnOf(instance))

        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest zum Spawn teleportiert.")
        }
    }

    instanceArgument("world") {
        withPermission(CorePermissions.Essentials.SPAWN_COMMAND_WORLD)
        playerExecutor { player, args ->
            val world: Instance = args.get("world")

            player.sendText {
                appendInfoPrefix()
                info("Du wirst zum Spawn der Welt ")
                variableValue(world.displayName)
                info(" teleportiert...")
            }

            teleportTracked(player, world, essentialsConfig.spawnOf(world))

            player.sendText {
                appendSuccessPrefix()
                success("Du wurdest zum Spawn der Welt ")
                variableValue(world.displayName)
                success(" teleportiert.")
            }
        }
    }
}

private fun backCommand() = commandTree("back") {
    withPermission(CorePermissions.Essentials.BACK_COMMAND)
    playerExecutor { player, _ ->
        val (instance, position) = LastLocationService.lastLocation(player.uuid)
            ?: failCommand("Du besitzt keinen letzten Standort.")

        player.sendText {
            appendInfoPrefix()
            info("Du wirst zu deinem letzten Standort teleportiert...")
        }

        teleportTracked(player, instance, position)

        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest zu deinem letzten Standort teleportiert.")
        }
    }
}

private val BINDING_CURSE = Key.key("minecraft:binding_curse")

/** Whether the helmet may not be swapped: it carries the curse of binding. */
private fun ItemStack.isPreventArmorChange(): Boolean =
    get(DataComponents.ENCHANTMENTS)?.enchantments()?.keys?.any { it.key() == BINDING_CURSE } == true

private fun hatCommand() = commandTree("hat") {
    withPermission(CorePermissions.Essentials.HAT_COMMAND)
    playerExecutor { player, _ ->
        val itemInHand = player.itemInMainHand
        val helmet = player.helmet

        if (!player.hasPermission(CorePermissions.Essentials.HAT_COMMAND_BYPASS) && helmet.isPreventArmorChange()) {
            failCommand("Du kannst deinen Hut nicht verändern!")
        }

        player.helmet = itemInHand
        player.itemInMainHand = helmet

        player.sendText {
            appendSuccessPrefix()
            success(if (itemInHand.isAir) "Du hast deinen Hut entfernt." else "Du hast deinen Hut gesetzt.")
        }
    }

    then(VisibleLocalPlayerArgument("player").apply {
        withPermission(CorePermissions.Essentials.HAT_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player = args.get("player")
            val itemInHand = executor.itemInMainHand
            val helmet = player.helmet

            if (!executor.hasPermission(CorePermissions.Essentials.HAT_COMMAND_BYPASS) && helmet.isPreventArmorChange()) {
                failCommand("${player.username}s Hut kann nicht verändert werden!")
            }

            player.helmet = itemInHand
            executor.itemInMainHand = helmet

            val removed = itemInHand.isAir
            executor.sendText {
                appendSuccessPrefix()
                variableValue(player.username)
                success(if (removed) "s Hut wurde entfernt." else "s Hut wurde gesetzt.")
            }
            player.sendText {
                appendSuccessPrefix()
                success(if (removed) "Dir wurde der Hut entfernt." else "Dir wurde der Hut gesetzt.")
            }
        }
    })
}

private fun openTrash(player: Player) {
    player.openInventory(Inventory(InventoryType.CHEST_6_ROW, buildText {
        info("Mülleimer".toSmallCaps(), TextDecoration.BOLD)
    }))
    player.playSound(Sound.sound(SoundEvent.BLOCK_BARREL_OPEN, Sound.Source.UI, 1f, 1f), Sound.Emitter.self())
}

private fun trashCommand() = commandTree("trash") {
    withPermission(CorePermissions.Essentials.TRASH_COMMAND)
    playerExecutor { player, _ ->
        openTrash(player)
        player.sendText {
            appendSuccessPrefix()
            success("Du hast deinen Mülleimer geöffnet.")
        }
    }

    then(VisibleLocalPlayerArgument("player").apply {
        withPermission(CorePermissions.Essentials.TRASH_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player = args.get("player")
            openTrash(player)

            player.sendText {
                appendSuccessPrefix()
                success("Dein Mülleimer wurde von ")
                variableValue(executor.senderName)
                success(" geöffnet.")
            }
            executor.sendText {
                appendSuccessPrefix()
                success("Du hast den Mülleimer für ")
                variableValue(player.username)
                success(" geöffnet.")
            }
        }
    })
}

private fun renameCommand() = commandTree("rename") {
    withPermission(CorePermissions.Essentials.RENAME_COMMAND)
    greedyStringArgument("content") {
        playerExecutor { player, args ->
            val content: String = args.get("content")
            val item = player.requireItemInHand()

            if (content.length > 32 && !player.hasPermission(CorePermissions.Essentials.RENAME_COMMAND_BYPASS)) {
                failCommand("Der Name darf nicht länger als 32 Zeichen sein.")
            }

            val displayName = if (player.hasPermission(CorePermissions.Essentials.RENAME_COMMAND_MINIMESSAGE)) {
                miniMessage.deserialize(content)
            } else {
                Component.text(content)
            }

            player.itemInMainHand = item.withCustomName(displayName.decoration(TextDecoration.ITALIC, false))

            player.sendText {
                appendSuccessPrefix()
                success("Das Item wurde umbenannt.")
            }
        }
    }
}

private const val MAX_SIGN_TEXT_LENGTH = 50
private val SIGN_COOLDOWN = 30.minutes
private val signCooldowns = ConcurrentHashMap<UUID, Long>()

/** The lore lines the item had before it was signed, so signing again replaces the signature. */
private val SIGN_BASE_LORE_SIZE = Tag.Integer("surf_core_signed_base_lore")
private val SIGNED_BY = Tag.String("surf_core_signed_by")
private val SIGNED_AT = Tag.Long("surf_core_signed_at")
private val SIGNED_TEXT = Tag.String("surf_core_signed_text")

/**
 * Writes the signature lore of the Paper `SignVisualHandler` into the item itself: Minestom has no
 * packet lore handler, so the lines are part of the item.
 */
private fun ItemStack.signed(signerName: String, text: String?): ItemStack {
    val lore = get(DataComponents.LORE).orEmpty()
    val baseSize = getTag(SIGN_BASE_LORE_SIZE)?.coerceAtMost(lore.size) ?: lore.size
    val signedAt = System.currentTimeMillis()
    val signedAtFormatted = dateTimeFormatter.format(
        LocalDateTime.ofInstant(Instant.ofEpochMilli(signedAt), ZoneId.systemDefault())
    )

    val signature = buildList {
        add(Component.space())
        add(buildText {
            text("✦ ", Colors.VARIABLE_VALUE)
            text("Signiert von ".toSmallCaps(), Colors.WHITE)
            append(miniMessage.deserialize(signerName))
            text(" ✦", Colors.VARIABLE_VALUE)
        }.decoration(TextDecoration.ITALIC, false))
        add(buildText {
            text("» ", Colors.VARIABLE_VALUE)
            text("Signiert am ".toSmallCaps(), Colors.WHITE)
            variableValue(signedAtFormatted, TextDecoration.BOLD)
            text(" «", Colors.VARIABLE_VALUE)
        }.decoration(TextDecoration.ITALIC, false))

        if (text != null) {
            add(Component.empty())
            add(buildText {
                text("» ", Colors.VARIABLE_VALUE)
                text("Beschreibung:".toSmallCaps(), Colors.WHITE)
            }.decoration(TextDecoration.ITALIC, false))
            text.split("<br>").flatMap { wrapWords(it, 50) }.forEach { line ->
                add(if (line.isBlank()) Component.empty() else buildText { white(line) }.decoration(TextDecoration.ITALIC, false))
            }
            add(Component.empty())
        }
    }

    return withLore(lore.take(baseSize) + signature)
        .withTag(SIGN_BASE_LORE_SIZE, baseSize)
        .withTag(SIGNED_BY, signerName)
        .withTag(SIGNED_AT, signedAt)
        .withTag(SIGNED_TEXT, text)
}

private fun signCommand() = commandTree("sign") {
    withPermission(CorePermissions.Essentials.SIGN_COMMAND)
    playerExecutor { player, _ -> sign(player, null) }
    greedyStringArgument("text") {
        playerExecutor { player, args -> sign(player, args.get<String>("text")) }
    }
}

private fun sign(player: Player, text: String?) {
    val item = player.requireItemInHand()

    val textLength = text?.length ?: 0
    if (textLength > MAX_SIGN_TEXT_LENGTH && !player.hasPermission(CorePermissions.Essentials.SIGN_COMMAND_BYPASS_LENGTH)) {
        player.sendText {
            appendErrorPrefix()
            error("Der Text darf maximal ")
            variableValue(MAX_SIGN_TEXT_LENGTH.toString())
            error(" Zeichen lang sein (aktuell: ")
            variableValue(textLength.toString())
            error(").")
        }
        return
    }

    val now = System.currentTimeMillis()
    val lastSigned = signCooldowns[player.uuid]
    if (lastSigned != null && now - lastSigned < SIGN_COOLDOWN.inWholeMilliseconds &&
        !player.hasPermission(CorePermissions.Essentials.SIGN_COMMAND_BYPASS)
    ) {
        failCommand("Du kannst nur alle 30 Minuten ein Item signieren.")
    }

    val prefix = runCatching {
        LuckPermsProvider.get().userManager.getUser(player.uuid)?.cachedData?.metaData?.prefix
    }.getOrNull() ?: ""

    player.itemInMainHand = item.signed("$prefix${player.username}", text)

    player.sendText {
        appendSuccessPrefix()
        success("Das Item wurde signiert.")
    }

    signCooldowns[player.uuid] = now
}

private fun suicideCommand() = commandTree("suicide") {
    withPermission(CorePermissions.Essentials.SUICIDE_COMMAND)
    playerExecutor { player, _ ->
        player.inventory.clear()
        player.exp = 0f
        player.kill()

        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest auf tragische Weise getötet!")
        }
    }

    then(VisibleLocalPlayerArgument("player").apply {
        withPermission(CorePermissions.Essentials.SUICIDE_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player = args.get("player")
            player.inventory.clear()
            player.kill()

            player.sendText {
                appendSuccessPrefix()
                success("${executor.senderName} starb auf tragischer Weise.")
            }
        }
    })
}

/** `/list [uuids]`: the players on this server the sender may see. */
fun listCommand() = commandTree("list") {
    withPermission(CorePermissions.Essentials.LIST_COMMAND)
    anyExecutor { executor, _ -> sendList(executor, uuids = false) }
    literalArgument("uuids") {
        anyExecutor { executor, _ -> sendList(executor, uuids = true) }
    }
}

private fun sendList(executor: net.minestom.server.command.CommandSender, uuids: Boolean) {
    val viewer = executor.asPlayerViewer()
    val players = MinecraftServer.getConnectionManager().onlinePlayers
        .filter { PlayerVisibility.network.canSee(viewer, it.uuid) }
        .sortedBy { it.username.lowercase() }

    if (players.isEmpty()) {
        failCommand("Es sind aktuell keine Spieler online.")
    }

    executor.sendText {
        appendInfoPrefix()
        info("Es sind aktuell ")
        variableValue(players.size)
        info(" Spieler online: ")
        players.forEachIndexed { index, player ->
            if (index > 0) spacer(", ")
            variableValue(if (uuids) "${player.username} (${player.uuid})" else player.username)
        }
    }
}
