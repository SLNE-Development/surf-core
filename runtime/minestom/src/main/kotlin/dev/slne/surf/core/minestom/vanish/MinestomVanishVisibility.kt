package dev.slne.surf.core.minestom.vanish

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.minestom.coroutine.minestomScope
import dev.slne.surf.api.minestom.event.EventRegistrar
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.api.minestom.extension.addListener
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.core.client.nametag.service.NametagService
import dev.slne.surf.core.core.client.tab.service.TablistService
import dev.slne.surf.core.core.client.vanish.HiddenPlayers
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.minestom.nametag.platform.MinestomNametagPlayer
import dev.slne.surf.redis.sync.map.SyncMapChange
import java.util.*
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerPacketOutEvent
import net.minestom.server.event.player.PlayerSkinInitEvent
import net.minestom.server.event.player.PlayerSpawnEvent
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.server.network.packet.server.play.PlayerInfoRemovePacket
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket

/**
 * Vanish on Minestom: the network-wide rule of [maySee] (`PlayerVisibility` in core-client) applied
 * to every player on this server, like Paper's `hidePlayer`.
 *
 * - **Entity:** every player gets a viewable rule ([Player.updateViewableRule]) that admits only the
 *   viewers [hidden] does not hide them from, so a hidden player is never spawned for them.
 * - **Tab list:** Minestom sends the tab list entry of a player to everybody. Outgoing player info
 *   packets ([PlayerInfoUpdatePacket], [PlayerInfoRemovePacket]) about a player hidden from the
 *   receiving viewer are dropped ([filterPlayerInfo]), so the viewer does not learn the name or uuid.
 * - **Nametags and tab names** follow through `MinestomNametagPlayer.canSee`/`MinestomTabPlayer.canSee`
 *   ([canSee]) and are sent or removed on every change ([apply]).
 *
 * The decision is taken while a player is configured and once more right before Minestom announces
 * them ([PlayerSkinInitEvent], see [decideBeforeAnnounce]), again on their first spawn, whenever
 * [VanishedPlayers] changes and whenever the permissions of a player on this server change
 * ([refreshViewer]).
 */
object MinestomVanishVisibility : EventRegistrar {
    private val log = logger()

    private val hidden = HiddenPlayers()

    /** Packets this object sends about hidden players itself, which [filterPlayerInfo] lets through. */
    private val unfiltered: MutableSet<ServerPacket> = Collections.newSetFromMap(Collections.synchronizedMap(IdentityHashMap()))

    @Volatile
    private var active = false

    private val vanishListener: (SyncMapChange<UUID, Int>) -> Unit = { refreshAll() }

    override fun register(node: EventNode<Event>) {
        node.addListener<AsyncPlayerConfigurationEvent> { event -> onConfiguration(event.player) }
        node.addListener<PlayerSkinInitEvent> { event -> decideBeforeAnnounce(event.player) }
        node.addListener<PlayerSpawnEvent> { event -> if (event.isFirstSpawn) refresh(event.player) }
        node.addListener<PlayerDisconnectEvent> { event -> hidden.forgetViewer(event.player.uuid) }
        node.addListener<PlayerPacketOutEvent>(::filterPlayerInfo)
    }

    /** Starts applying the rule; called when the vanish feature is enabled. */
    fun start() {
        active = true
        VanishedPlayers.syncMap.addListener(vanishListener)
        refreshAll()
    }

    /** Stops listening for vanish changes; the players stay as they are until they reconnect. */
    fun stop() {
        active = false
        VanishedPlayers.syncMap.removeListener(vanishListener)
    }

    /**
     * Whether [viewer] currently sees [target] on this server: what the tab list and nametags are
     * sent by, so they always agree with the entity.
     */
    fun canSee(viewer: UUID, target: UUID): Boolean = !hidden.isHidden(viewer, target)

    /**
     * While [player] is configured: installs the viewable rule and decides both directions for every
     * player already playing here. Players configured at the same time are not in
     * [ConnectionManager.onlinePlayers] yet; their pairs are decided in [decideBeforeAnnounce].
     */
    private fun onConfiguration(player: Player) {
        if (!active) return

        player.updateViewableRule { viewer -> canSee(viewer.uuid, player.uuid) }
        recordPairs(player)
    }

    /**
     * Right before Minestom announces [player]: `Player.UNSAFE_init` fires [PlayerSkinInitEvent] on
     * the tick thread, then broadcasts the player's tab list entry to everybody playing and sends
     * everybody's entries to them. Players enter the play state one after another on that thread, so
     * for two players configured at the same time the one announced second finds the other in
     * [ConnectionManager.onlinePlayers] here, and both directions are decided before either packet
     * goes out.
     */
    private fun decideBeforeAnnounce(player: Player) {
        if (!active) return
        recordPairs(player)
    }

    private fun recordPairs(player: Player) {
        for (other in ConnectionManager.onlinePlayers) {
            if (other.uuid == player.uuid) continue
            // Nothing was sent yet in either direction, so only the decision is recorded.
            hidden.update(other.uuid, player.uuid, other.maySee(player.uuid))
            hidden.update(player.uuid, other.uuid, player.maySee(other.uuid))
        }
    }

    /** Evaluates the rule again for every pair of players on this server. */
    fun refreshAll() {
        if (!active) return
        minestomScope.launch {
            for (player in ConnectionManager.onlinePlayers) refreshPairs(player)
        }
    }

    /** Evaluates the rule again for [player] as viewer and as target, e.g. after a join. */
    fun refresh(player: Player) {
        if (!active) return
        minestomScope.launch { refreshPairs(player) }
    }

    /** Evaluates the rule again for the player identified by [uuid], after their permissions changed. */
    fun refreshViewer(uuid: UUID) {
        ConnectionManager.getOnlinePlayerByUuid(uuid)?.let(::refresh)
    }

    private fun refreshPairs(player: Player) {
        for (other in ConnectionManager.onlinePlayers) {
            if (other.uuid == player.uuid) continue
            apply(viewer = other, target = player)
            apply(viewer = player, target = other)
        }
    }

    /** Brings what [viewer] is sent about [target] in line with the rule. */
    private fun apply(viewer: Player, target: Player) {
        when (hidden.update(viewer.uuid, target.uuid, viewer.maySee(target.uuid))) {
            HiddenPlayers.Change.HIDE -> {
                target.updateViewableRule()
                sendUnfiltered(viewer, PlayerInfoRemovePacket(target.uuid))
                if (SurfFeatures.isEnabled("nametag")) {
                    NametagService.handleLeave(MinestomNametagPlayer(target), MinestomNametagPlayer(viewer))
                }
            }

            HiddenPlayers.Change.SHOW -> {
                viewer.sendPacket(PlayerInfoUpdatePacket(EnumSet.allOf(PlayerInfoUpdatePacket.Action::class.java), infoEntry(target)))
                target.updateViewableRule()
                if (SurfFeatures.isEnabled("tab")) TablistService.refreshEntryFor(viewer.uuid, target.uuid)
                if (SurfFeatures.isEnabled("nametag")) {
                    minestomScope.launch {
                        NametagService.handleJoin(MinestomNametagPlayer(target), MinestomNametagPlayer(viewer))
                    }
                }
            }

            null -> Unit
        }
    }

    private fun sendUnfiltered(viewer: Player, packet: ServerPacket) {
        unfiltered += packet
        viewer.sendPacket(packet)
    }

    /** The tab list entry Minestom itself sends for [player] (`Player.getAddPlayerToList`). */
    private fun infoEntry(player: Player): PlayerInfoUpdatePacket.Entry {
        val skin = player.skin
        val properties = if (skin != null) {
            listOf(PlayerInfoUpdatePacket.Property("textures", skin.textures(), skin.signature()))
        } else {
            emptyList()
        }
        return PlayerInfoUpdatePacket.Entry(
            player.uuid, player.username, properties, player.isListed, player.latency, player.gameMode,
            player.displayName, null, player.listOrder, true,
        )
    }

    /**
     * Drops the player info entries of players hidden from the receiving viewer. Minestom sends one
     * entry per packet, so a packet is dropped as a whole; a packet mixing hidden and shown players
     * is sent again without the hidden ones.
     */
    private fun filterPlayerInfo(event: PlayerPacketOutEvent) {
        val packet = event.packet
        if (packet !is PlayerInfoUpdatePacket && packet !is PlayerInfoRemovePacket) return
        if (unfiltered.remove(packet)) return

        val viewer = event.player.uuid
        if (!hidden.hidesAny(viewer)) return

        when (packet) {
            is PlayerInfoUpdatePacket -> {
                val shown = packet.entries.filter { canSee(viewer, it.uuid) }
                if (shown.size == packet.entries.size) return
                event.isCancelled = true
                if (shown.isNotEmpty()) resend(event.player, PlayerInfoUpdatePacket(packet.actions, shown))
            }

            is PlayerInfoRemovePacket -> {
                val shown = packet.uuids.filter { canSee(viewer, it) }
                if (shown.size == packet.uuids.size) return
                event.isCancelled = true
                if (shown.isNotEmpty()) resend(event.player, PlayerInfoRemovePacket(shown))
            }
        }
    }

    private fun resend(viewer: Player, packet: ServerPacket) {
        log.atFine().log("Resending a player info packet to %s without the players hidden from them", viewer.username)
        sendUnfiltered(viewer, packet)
    }
}
