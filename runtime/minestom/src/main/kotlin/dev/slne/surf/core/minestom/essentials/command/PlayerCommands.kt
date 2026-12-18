package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.instanceArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.minestom.command.VisibleLocalPlayerArgument
import dev.slne.surf.core.minestom.essentials.config.essentialsConfig
import dev.slne.surf.core.minestom.essentials.service.LastLocationService
import dev.slne.surf.core.minestom.essentials.service.teleportTracked
import dev.slne.surf.core.minestom.essentials.util.displayName
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.core.client.essentials.logic.recordCooldown
import dev.slne.surf.core.minestom.essentials.util.requireItemInHand
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.targetPlaceholders
import dev.slne.surf.core.core.client.essentials.logic.wrapWords
import java.time.Instant
import java.time.OffsetDateTime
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
import net.minestom.server.command.CommandSender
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
        player.sendTranslated("essentials.spawn.teleporting")

        teleportTracked(player, instance, essentialsConfig.spawnOf(instance))

        player.sendTranslated("essentials.spawn.teleported")
    }

    instanceArgument("world") {
        withPermission(CorePermissions.Essentials.SPAWN_COMMAND_WORLD)
        playerExecutor { player, args ->
            val world: Instance = args.get("world")

            player.sendTranslated("essentials.spawn.teleporting-world", "world" to world.displayName)

            teleportTracked(player, world, essentialsConfig.spawnOf(world))

            player.sendTranslated("essentials.spawn.teleported-world", "world" to world.displayName)
        }
    }
}

private fun backCommand() = commandTree("back") {
    withPermission(CorePermissions.Essentials.BACK_COMMAND)
    playerExecutor { player, _ ->
        val (instance, position) = LastLocationService.lastLocation(player.uuid)
            ?: player.failTranslated("essentials.back.no-location")

        player.sendTranslated("essentials.back.teleporting")

        teleportTracked(player, instance, position)

        player.sendTranslated("essentials.back.teleported")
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
            player.failTranslated("essentials.hat.locked-self")
        }

        player.helmet = itemInHand
        player.itemInMainHand = helmet

        player.sendTranslated(if (itemInHand.isAir) "essentials.hat.removed-self" else "essentials.hat.set-self")
    }

    then(VisibleLocalPlayerArgument("player").apply {
        withPermission(CorePermissions.Essentials.HAT_COMMAND_OTHERS)
        playerExecutor { executor, args ->
            val player: Player = args.get("player")
            val itemInHand = executor.itemInMainHand
            val helmet = player.helmet

            if (!executor.hasPermission(CorePermissions.Essentials.HAT_COMMAND_BYPASS) && helmet.isPreventArmorChange()) {
                executor.failTranslated("essentials.hat.locked-other", "player" to player.username)
            }

            player.helmet = itemInHand
            executor.itemInMainHand = helmet

            val removed = itemInHand.isAir
            executor.sendTranslated(
                if (removed) "essentials.hat.removed-executor" else "essentials.hat.set-executor",
                "player" to player.username,
            )
            player.sendTranslated(if (removed) "essentials.hat.removed-target" else "essentials.hat.set-target")
        }
    })
}

private fun openTrash(player: Player) {
    player.openInventory(Inventory(InventoryType.CHEST_6_ROW, player.translate("essentials.trash.title")))
    player.playSound(Sound.sound(SoundEvent.BLOCK_BARREL_OPEN, Sound.Source.UI, 1f, 1f), Sound.Emitter.self())
}

private fun trashCommand() = commandTree("trash") {
    withPermission(CorePermissions.Essentials.TRASH_COMMAND)
    playerExecutor { player, _ ->
        openTrash(player)
        player.sendTranslated("essentials.trash.self")
    }

    then(VisibleLocalPlayerArgument("player").apply {
        withPermission(CorePermissions.Essentials.TRASH_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player = args.get("player")
            openTrash(player)

            player.sendTranslated("essentials.trash.target", "player" to executor.senderName)
            executor.sendTranslated("essentials.trash.executor", "player" to player.username)
        }
    })
}

private fun renameCommand() = commandTree("rename") {
    withPermission(CorePermissions.Essentials.RENAME_COMMAND)
    greedyStringArgument("content") {
        playerExecutor { player, args ->
            val content: String = args.get("content")
            val item = player.requireItemInHand()

            if (content.length > MAX_RENAME_LENGTH && !player.hasPermission(CorePermissions.Essentials.RENAME_COMMAND_BYPASS)) {
                player.failTranslated("essentials.rename.too-long", "max" to MAX_RENAME_LENGTH)
            }

            val displayName = if (player.hasPermission(CorePermissions.Essentials.RENAME_COMMAND_MINIMESSAGE)) {
                miniMessage.deserialize(content)
            } else {
                Component.text(content)
            }

            player.itemInMainHand = item.withCustomName(displayName.decoration(TextDecoration.ITALIC, false))

            player.sendTranslated("essentials.rename.renamed")
        }
    }
}

private const val MAX_RENAME_LENGTH = 32
private const val MAX_SIGN_TEXT_LENGTH = 50

/** The item lore does not know who views it, so the signature is in the fallback language (as on Paper). */
private const val SIGN_LORE_LANGUAGE = Languages.FALLBACK
private val SIGN_COOLDOWN = 30.minutes

/** The last signature time per player; entries older than [SIGN_COOLDOWN] are dropped on every write. */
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
    val signedAtFormatted = OffsetDateTime.ofInstant(Instant.ofEpochMilli(signedAt), ZoneId.systemDefault())
        .formatDateTime(SIGN_LORE_LANGUAGE)

    val signature = buildList {
        add(Component.space())
        add(signLoreLine("essentials.sign-lore.signed-by", "signer" to miniMessage.deserialize(signerName)))
        add(signLoreLine("essentials.sign-lore.signed-at", "date" to signedAtFormatted))

        if (text != null) {
            add(Component.empty())
            add(signLoreLine("essentials.sign-lore.description"))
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

/** A signature lore line of [key]: text without a colour tag is white, never italic. */
private fun signLoreLine(key: String, vararg placeholders: Pair<String, Any?>): Component =
    Component.text()
        .color(Colors.WHITE)
        .decoration(TextDecoration.ITALIC, false)
        .append(SurfTranslations.translate(SIGN_LORE_LANGUAGE, key, *placeholders))
        .build()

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
        player.sendTranslated("essentials.sign.too-long", "max" to MAX_SIGN_TEXT_LENGTH, "length" to textLength)
        return
    }

    val now = System.currentTimeMillis()
    val lastSigned = signCooldowns[player.uuid]
    if (lastSigned != null && now - lastSigned < SIGN_COOLDOWN.inWholeMilliseconds &&
        !player.hasPermission(CorePermissions.Essentials.SIGN_COMMAND_BYPASS)
    ) {
        player.failTranslated("essentials.sign.cooldown")
    }

    val prefix = runCatching {
        LuckPermsProvider.get().userManager.getUser(player.uuid)?.cachedData?.metaData?.prefix
    }.getOrNull() ?: ""

    player.itemInMainHand = item.signed("$prefix${player.username}", text)

    player.sendTranslated("essentials.sign.signed")

    signCooldowns.recordCooldown(player.uuid, now, SIGN_COOLDOWN.inWholeMilliseconds)
}

private fun suicideCommand() = commandTree("suicide") {
    withPermission(CorePermissions.Essentials.SUICIDE_COMMAND)
    playerExecutor { player, _ ->
        player.inventory.clear()
        player.exp = 0f
        player.level = 0
        player.kill()

        player.sendTranslated("essentials.suicide.self")
    }

    then(VisibleLocalPlayerArgument("player").apply {
        withPermission(CorePermissions.Essentials.SUICIDE_COMMAND_OTHERS)
        anyExecutor { executor, args ->
            val player: Player = args.get("player")
            player.inventory.clear()
            player.exp = 0f
            player.level = 0
            player.kill()

            // As on Paper: the target learns who did it, the executor gets a summary (unless they
            // picked themselves, then it is the self message).
            if (executor === player) {
                player.sendTranslated("essentials.suicide.self")
            } else {
                player.sendTranslated("essentials.suicide.target", "sender" to executor.senderName)
                executor.sendTranslated(
                    "essentials.suicide.summary",
                    *targetPlaceholders(executor.language(), listOf(player)),
                )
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

private fun sendList(executor: CommandSender, uuids: Boolean) {
    val viewer = executor.asPlayerViewer()
    val players = MinecraftServer.getConnectionManager().onlinePlayers
        .filter { PlayerVisibility.network.canSee(viewer, it.uuid) }
        .sortedBy { it.username.lowercase() }

    if (players.isEmpty()) {
        executor.failTranslated("essentials.list.none-online")
    }

    val names = players.joinToComponent { player ->
        if (uuids) {
            executor.translate("essentials.list.entry-uuid", "player" to player.username, "uuid" to player.uuid.toString())
        } else {
            executor.translate("essentials.list.entry", "player" to player.username)
        }
    }
    executor.sendTranslated("essentials.list.online", "count" to players.size, "players" to names)
}
