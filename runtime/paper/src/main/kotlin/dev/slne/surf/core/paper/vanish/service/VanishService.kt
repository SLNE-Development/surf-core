package dev.slne.surf.core.paper.vanish.service

import dev.slne.surf.core.paper.coroutine.FeatureLane
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.toObjectList
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.api.paper.glow.SurfGlowingApi
import dev.slne.surf.api.paper.scoreboard.SurfScoreboard
import dev.slne.surf.api.paper.scoreboard.SurfScoreboardApi
import dev.slne.surf.api.paper.util.forEachPlayerInRegion
import dev.slne.surf.core.api.vanish.event.PlayerReappearEvent
import dev.slne.surf.core.api.vanish.event.PlayerVanishEvent
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.config.isChatConfigLoaded
import dev.slne.surf.core.core.client.chat.message.format.buildConnectionMessage
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.chat.listener.alwaysShowsConnectionMessages
import dev.slne.surf.core.paper.chat.listener.receivesConnectionMessage
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.vanish.config.vanishConfig
import dev.slne.surf.core.paper.vanish.listener.HotkeyListener
import dev.slne.surf.core.paper.vanish.util.*
import dev.slne.surf.redis.sync.map.SyncMap
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Mob
import org.bukkit.entity.Player

/** The color a spectating player sees their current target glowing in. */
val VANISH_GLOW_COLOR: NamedTextColor = NamedTextColor.GREEN

/** Vanish announcements run in order on a lane of their own (vanish, reappear, joins). */
internal val vanishLane = FeatureLane()

object VanishService {
    /** Vanished players and the priority each one is hidden with, see [VanishedPlayers]. */
    private lateinit var vanishedPlayers: SyncMap<UUID, Int>
    private var actionbarTask: ScheduledTask? = null

    private val playerQueues = ConcurrentHashMap<UUID, AuditableQueue>()
    private val scoreboards = ConcurrentHashMap<UUID, SurfScoreboard>()
    private val spectateModePlayers = ConcurrentHashMap.newKeySet<UUID>()
    private val playerFlyStates = ConcurrentHashMap<UUID, Boolean>()

    /**
     * Binds the network wide map of vanished players. Must run before
     * [SurfCoreClient.connectRedis].
     */
    fun registerRedis() {
        // Created by SurfCoreClient.load on every platform; this feature is the only writer.
        vanishedPlayers = VanishedPlayers.syncMap
    }

    fun vanish(player: Player) {
        if (vanishedPlayers.put(player.uniqueId, player.targetVanishPriority()) != null) {
            return
        }

        playerQueues[player.uniqueId] = AuditableQueue()

        player.setMetaVanished(true)
        applyWorldState(player, vanished = true)

        if (isSpectating(player.uniqueId)) {
            createAndShowScoreboard(player)
        }

        val spoofMessage = spoofedConnectionMessage(player, joined = false)

        vanishLane.launch(plugin) {
            forEachPlayerInRegion(plugin, { onlinePlayer ->
                if (onlinePlayer.uniqueId == player.uniqueId) {
                    return@forEachPlayerInRegion
                }

                if (!onlinePlayer.canVanishSee(player)) {
                    if (onlinePlayer.canSee(player)) {
                        onlinePlayer.hidePlayer(plugin, player)
                    }

                    spoofMessage?.sendTo(onlinePlayer)
                } else {
                    onlinePlayer.sendTranslated("vanish.notify.vanished", "player" to player.name)
                }
            }, true)
        }

        PlayerVanishEvent(player.uniqueId).call()
    }

    fun reappear(player: Player) {
        if (vanishedPlayers.remove(player.uniqueId) == null) {
            return
        }

        current(player)?.player?.let { currentPlayer ->
            SurfGlowingApi.removeGlowing(currentPlayer, player)
        }

        player.sendActionBar(Component.empty())
        player.setMetaVanished(false)
        applyWorldState(player, vanished = false)

        playerQueues.remove(player.uniqueId)

        hideAndDeleteScoreboard(player)

        val spoofMessage = spoofedConnectionMessage(player, joined = true)

        vanishLane.launch(plugin) {
            forEachPlayerInRegion(plugin, { onlinePlayer ->
                if (onlinePlayer.uniqueId == player.uniqueId) {
                    return@forEachPlayerInRegion
                }

                if (!onlinePlayer.canVanishSee(player)) {
                    if (!onlinePlayer.canSee(player)) {
                        onlinePlayer.showPlayer(plugin, player)
                    }

                    spoofMessage?.sendTo(onlinePlayer)
                } else {
                    onlinePlayer.sendTranslated("vanish.notify.reappeared", "player" to player.name)
                }
            }, true)
        }

        PlayerReappearEvent(player.uniqueId).call()
    }

    /** How far around a player who vanishes mobs forget them as their target. */
    private const val TARGET_RESET_RADIUS = 64.0

    /**
     * The traces of [player] in the world besides being seen: while vanished they do not count for
     * skipping the night, do not make mobs spawn, cannot be pushed or block arrows, and mobs already
     * after them lose them as their target (new targets are refused by `SilencePlayerListener`).
     * Called on vanish, reappear and when a vanished player joins (the state is per server); must
     * run on the player's own thread.
     */
    fun applyWorldState(player: Player, vanished: Boolean) {
        player.isSleepingIgnored = vanished
        player.affectsSpawning = !vanished
        player.isCollidable = !vanished

        if (vanished) {
            player.getNearbyEntities(TARGET_RESET_RADIUS, TARGET_RESET_RADIUS, TARGET_RESET_RADIUS)
                .filterIsInstance<Mob>()
                .filter { it.target == player }
                .forEach { it.target = null }
        }
    }


    /**
     * The fake quit ([joined] `false`) or join message other players get when [player] vanishes or
     * reappears, so it looks like they left or came back: the same message, to the same viewers, as
     * a real one (the chat feature's format and its `chat:connection-messages` setting and config
     * switch; the vanilla message where the chat feature is off). `null` if spoofing is off or no
     * real message would be sent.
     */
    private fun spoofedConnectionMessage(player: Player, joined: Boolean): SpoofedConnectionMessage? {
        if (!vanishConfig.spoofConnectionMessages) {
            return null
        }

        if (!isChatConfigLoaded) {
            val key = if (joined) "multiplayer.player.joined" else "multiplayer.player.left"
            return SpoofedConnectionMessage(
                Component.translatable(key, NamedTextColor.YELLOW, player.displayName()),
                alwaysShow = true
            )
        }

        if (!chatConfig.connectionMessageConfig.enabled) {
            return null
        }

        return SpoofedConnectionMessage(
            buildConnectionMessage(player.name, luckPermsPrefix(player.uniqueId), joined),
            alwaysShow = alwaysShowsConnectionMessages(player)
        )
    }

    private class SpoofedConnectionMessage(private val message: Component, private val alwaysShow: Boolean) {
        fun sendTo(viewer: Player) {
            if (receivesConnectionMessage(alwaysShow, viewer)) {
                viewer.sendMessage(message)
            }
        }
    }

    fun isVanished(playerUuid: UUID) = vanishedPlayers.containsKey(playerUuid)

    /**
     * Stores the current priority of the vanished [player] again, e.g. when they join a server, so
     * permission changes since they vanished take effect. Does nothing if they are not vanished.
     */
    fun refreshPriority(player: Player) {
        val priority = player.targetVanishPriority()
        val stored = vanishedPlayers[player.uniqueId] ?: return

        if (stored != priority) {
            vanishedPlayers[player.uniqueId] = priority
        }
    }

    fun all(): ObjectSet<UUID> = vanishedPlayers.snapshot().keys.toObjectSet()

    fun allOnline(): ObjectSet<Player> =
        vanishedPlayers.snapshot().keys.mapNotNull { Bukkit.getPlayer(it) }.toObjectSet()

    fun previous(player: Player): OfflinePlayer? {
        return playerQueues[player.uniqueId]?.back()?.let {
            Bukkit.getOfflinePlayer(it)
        }
    }

    fun next(player: Player): OfflinePlayer? {
        current(player)?.player?.let { currentPlayer ->
            SurfGlowingApi.removeGlowing(currentPlayer, player)
        }

        val next = playerQueues[player.uniqueId]?.next(
            Bukkit.getOnlinePlayers()
                .filter { it.uniqueId != player.uniqueId && player.canVanishSee(it) }
                .map { it.uniqueId }
                .toObjectList()
        )?.let {
            Bukkit.getOfflinePlayer(it)
        }

        next?.player?.let { nextPlayer ->
            SurfGlowingApi.makeGlowing(nextPlayer, player, VANISH_GLOW_COLOR)
        }

        return next
    }

    fun current(player: Player) =
        playerQueues[player.uniqueId]?.current?.let {
            Bukkit.getOfflinePlayer(it)
        }

    /**
     * The spectate scoreboard of [player], in their language (it has a single viewer). Replaces
     * (and disables) one they already have, so its updater does not keep running unreachable.
     */
    fun createAndShowScoreboard(player: Player) {
        hideAndDeleteScoreboard(player)

        val language = player.language()
        fun text(key: String, vararg placeholders: Pair<String, Any?>) =
            SurfTranslations.translate(language, key, *placeholders)
        val unknown by lazy { SurfTranslations.translator.raw("vanish.scoreboard.unknown", language) }

        scoreboards[player.uniqueId] = SurfScoreboardApi.createScoreboard(text("vanish.scoreboard.title"))
            .addLine(text("vanish.scoreboard.player"))
            .addUpdatableLine {
                val name = player.currentTarget?.player?.name ?: return@addUpdatableLine text("vanish.scoreboard.no-player")
                buildText { spacer(name.toSmallCaps()) }
            }
            .addEmptyLine()
            .addLine(text("vanish.scoreboard.health"))
            .addUpdatableLine {
                val target = player.currentTarget?.player
                buildText {
                    spacer("${target?.health?.toInt() ?: unknown}".toSmallCaps() + "/" + "${target?.healthScale?.toInt() ?: unknown}".toSmallCaps())
                }
            }
            .addEmptyLine()
            .addLine(text("vanish.scoreboard.distance"))
            .addUpdatableLine {
                val distance = player.currentTarget?.player?.location?.distance(player.location)?.toInt()
                text("vanish.scoreboard.distance-value", "distance" to (distance?.toString() ?: unknown))
            }
            .addEmptyLine()
            .addLine(text("vanish.scoreboard.ping"))
            .addUpdatableLine {
                buildText {
                    spacer("${player.currentTarget?.player?.ping ?: "$unknown "}ms".toSmallCaps())
                }
            }
            .buildAutoUpdatable()

        scoreboards[player.uniqueId]?.enable()
        scoreboards[player.uniqueId]?.addViewer(player)
    }

    fun hideAndDeleteScoreboard(player: Player) {
        scoreboards.remove(player.uniqueId)?.disable()
    }

    fun setFlyState(uuid: UUID, canFly: Boolean) {
        playerFlyStates[uuid] = canFly
    }

    fun getFlyState(uuid: UUID): Boolean {
        return playerFlyStates[uuid] ?: false
    }

    fun forgetFlyState(uuid: UUID) {
        playerFlyStates.remove(uuid)
    }

    /**
     * Brings the spectate queue of [player] in line with their vanish state on join: a vanished
     * player keeps the queue they had here (or gets one, if they vanished on another server), a
     * visible one loses the queue left behind when they left here vanished and reappeared elsewhere.
     */
    fun syncQueue(player: Player) {
        if (isVanished(player.uniqueId)) {
            playerQueues.putIfAbsent(player.uniqueId, AuditableQueue())
        } else {
            playerQueues.remove(player.uniqueId)
        }
    }

    /**
     * Brings the local state of a joining [player] in line with the network wide vanish state, as
     * [vanish] would have set it on this server: a vanished player who lost the permission to
     * vanish (demoted while vanished or offline) becomes visible, otherwise they get their spectate
     * queue and the `vanished` metadata other plugins check. Returns whether they stay vanished.
     */
    fun restoreOnJoin(player: Player): Boolean {
        if (isVanished(player.uniqueId) && !player.hasPermission(CorePermissions.Vanish.TEAM_VANISH)) {
            vanishedPlayers.remove(player.uniqueId)
        }

        syncQueue(player)

        val vanished = isVanished(player.uniqueId)
        player.setMetaVanished(vanished)
        return vanished
    }

    fun isSpectating(playerUuid: UUID) = spectateModePlayers.contains(playerUuid)

    fun startSpectateMode(player: Player) {
        spectateModePlayers.add(player.uniqueId)

        createAndShowScoreboard(player)

        val language = player.language()
        val sneak = keyComponent("sneak")
        player.sendMessage(
            SurfTranslations.translate(
                language, "vanish.spectate.controls",
                "sneak" to sneak,
                "swap" to keyComponent("swapOffhand"),
                "teleport" to SurfTranslations.translate(language, "vanish.spectate.teleport-key", "sneak" to sneak)
                    .color(Colors.WHITE),
            )
        )
    }

    fun stopSpectateMode(player: Player) {
        spectateModePlayers.remove(player.uniqueId)
        HotkeyListener.forget(player.uniqueId)

        hideAndDeleteScoreboard(player)
    }

    fun startActionbarTask() {
        if (actionbarTask?.isCancelled == false) {
            return
        }

        actionbarTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, {
            allOnline().forEach {
                it.sendActionBar(it.translate("vanish.actionbar"))
            }
        }, 0L, 1, TimeUnit.SECONDS)
    }

    fun stopActionbarTask() {
        actionbarTask?.cancel()
        actionbarTask = null
    }
}
