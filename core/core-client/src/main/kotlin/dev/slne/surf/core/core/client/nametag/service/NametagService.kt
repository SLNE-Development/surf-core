package dev.slne.surf.core.core.client.nametag.service

import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.nametag.nametag.Nametag
import dev.slne.surf.core.api.nametag.nametag.NametagVisibility
import dev.slne.surf.core.api.nametag.nametag.nametag
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.contentcreator.LiveTagRenderer
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.hook.ClanHook
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.core.client.nametag.platform.NametagPlayer
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import net.kyori.adventure.text.Component

private val log = logger()

/** How long a nametag render waits for the clan tag before it keeps the last known one. */
private val clanLookupTimeout = 2.seconds

/**
 * Renders the nametags of the players on this server and sends them to every viewer as a team of
 * that viewer's own (see [teamName]).
 *
 * What each viewer holds is tracked in [NametagViews], so teams are created before they are updated,
 * unchanged nametags are not sent again and a slower, older render never overwrites a newer one.
 * The last render of each player is kept, so a joining viewer gets everybody's nametag without a
 * clan lookup per player.
 *
 * A player whose nametag updates are prevented ([preventUpdates]) is skipped in both directions:
 * their nametag is not sent to anyone and they are not sent anyone else's, so another plugin can
 * manage the teams of that player. [allowUpdates] sends everything that was skipped meanwhile.
 */
object NametagService {
    private val preventNametagUpdateUuids = ConcurrentHashMap.newKeySet<UUID>()
    private val visibilityOverrides = ConcurrentHashMap<UUID, NametagVisibility>()

    private val views = NametagViews()

    /** Orders renders: taken before a render reads any data, so a later render is always newer. */
    private val generations = AtomicLong()

    private class Rendered(val nametag: Nametag, val clanTag: Component, val generation: Long)

    /** The last render of every player on this server. */
    private val rendered = ConcurrentHashMap<UUID, Rendered>()

    private val clanTagSpacer by lazy { NametagPlatform.shift(4) }

    private fun isPrevented(player: NametagPlayer) = player.uuid in preventNametagUpdateUuids

    /**
     * Stops sending the nametag of [uuid] to anyone and anyone's nametag to [uuid]; the teams already
     * sent stay as they are.
     */
    fun preventUpdates(uuid: UUID) {
        preventNametagUpdateUuids.add(uuid)
    }

    /**
     * Sends nametags of and to [uuid] again, and catches up on everything skipped since
     * [preventUpdates]: their current nametag goes to every viewer and every nametag to them.
     */
    fun allowUpdates(uuid: UUID) {
        if (!preventNametagUpdateUuids.remove(uuid)) return

        val player = NametagPlatform.player(uuid) ?: return
        NametagPlatform.launch { catchUp(player) }
    }

    /**
     * Shows the nametag of [uuid] with [visibility] to every viewer until [resetVisibility] or the
     * player leaves; viewers who already see it are updated asynchronously.
     */
    fun overrideVisibility(uuid: UUID, visibility: NametagVisibility) {
        if (visibilityOverrides.put(uuid, visibility) != visibility) refresh(uuid)
    }

    /**
     * Removes the visibility override of [uuid], if any, and updates every viewer asynchronously.
     */
    fun resetVisibility(uuid: UUID) {
        if (visibilityOverrides.remove(uuid) != null) refresh(uuid)
    }

    init {
        SettingsService.onPlayerSettingsChanged { viewerUuid, settingNames ->
            if (SettingKeys.SHOW_NAMETAGS.name in settingNames) refreshViewer(viewerUuid)
        }
    }

    /**
     * The config the nametag of [uuid] is rendered with: [config] with the visibility override applied.
     */
    fun configFor(uuid: UUID, config: NametagConfig): NametagConfig {
        return visibilityOverrides[uuid]?.let { config.copy(nameTagVisibility = it) } ?: config
    }

    /**
     * The config [viewerUuid] sees the nametag of [uuid] with: [configFor], hidden entirely if the
     * viewer turned off [SettingKeys.SHOW_NAMETAGS]. Every viewer sees each nametag through a team
     * of their own, so this only affects that viewer. Their own nametag is never hidden.
     */
    fun configFor(uuid: UUID, viewerUuid: UUID, config: NametagConfig): NametagConfig {
        val playerConfig = configFor(uuid, config)
        if (viewerUuid == uuid || showsNametags(viewerUuid)) return playerConfig

        return playerConfig.copy(nameTagVisibility = NametagVisibility.NEVER)
    }

    private fun showsNametags(viewerUuid: UUID) =
        SurfSettingsApi.getSettingValue(viewerUuid, SettingKeys.SHOW_NAMETAGS)

    /** Re-renders the nametag of every online player for every viewer, after the config changed. */
    fun refreshAll() {
        for (player in NametagPlatform.onlinePlayers()) {
            NametagPlatform.launch { handleDataUpdate(player) }
        }
    }

    private fun refresh(uuid: UUID) {
        val player = NametagPlatform.player(uuid) ?: return
        NametagPlatform.launch { handleDataUpdate(player) }
    }

    /** Re-sends every nametag [viewerUuid] sees, after their [SettingKeys.SHOW_NAMETAGS] changed. */
    private fun refreshViewer(viewerUuid: UUID) {
        val viewer = NametagPlatform.player(viewerUuid) ?: return

        NametagPlatform.launch {
            if (isPrevented(viewer)) return@launch
            val config = NametagConfig.getConfig()

            for (player in NametagPlatform.onlinePlayers()) {
                if (player.uuid == viewerUuid || isPrevented(player)) continue

                val render = lastOrRender(player)
                if (!viewer.isOnline) return@launch

                sendTo(viewer, player, render, config)
            }
        }
    }

    /**
     * The clan tag of [player], or the one of their last render (none on the first) if the lookup
     * fails or takes longer than [clanLookupTimeout], so a hanging clan service cannot hold up a join.
     */
    private suspend fun clanTag(player: NametagPlayer): Component = try {
        withTimeout(clanLookupTimeout) { ClanHook.getClanTag(player.uuid) }
    } catch (timeout: TimeoutCancellationException) {
        log.atWarning().log("Clan lookup for the nametag of %s timed out", player.uuid)
        rendered[player.uuid]?.clanTag ?: Component.empty()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (exception: Exception) {
        log.atWarning().withCause(exception).log("Failed to resolve the clan tag of %s", player.uuid)
        rendered[player.uuid]?.clanTag ?: Component.empty()
    }

    private fun createNameTag(player: NametagPlayer, clanTag: Component): Nametag {
        val playerUuid = player.uuid
        val prefixText = luckPermsPrefix(playerUuid)

        return nametag {
            prefix {
                if (prefixText.isNotEmpty()) {
                    append(miniMessage.deserialize(prefixText))
                }
            }

            playerName(player.name)

            suffix {
                spacer(clanTagSpacer)
                append(clanTag)
                appendSpace()
                append(LiveTagRenderer.render(playerUuid, space = true))
            }
        }
    }

    /**
     * Renders the nametag of [player] from their current data and remembers it, unless a newer render
     * was remembered meanwhile.
     */
    private suspend fun render(player: NametagPlayer): Rendered {
        val generation = generations.incrementAndGet()
        val clanTag = clanTag(player)
        val render = Rendered(createNameTag(player, clanTag), clanTag, generation)

        rendered.merge(player.uuid, render) { old, new -> if (new.generation > old.generation) new else old }
        // A render that finished after the player left must not stay behind.
        if (!player.isOnline) rendered.remove(player.uuid, render)

        return render
    }

    private suspend fun lastOrRender(player: NametagPlayer): Rendered = rendered[player.uuid] ?: render(player)

    /** Every send goes through here: nothing reaches a [viewer] who may not see [player] (vanish). */
    private fun sendTo(viewer: NametagPlayer, player: NametagPlayer, render: Rendered, config: NametagConfig) {
        views.showIfVisible(
            viewer,
            player,
            render.nametag,
            configFor(player.uuid, viewer.uuid, config),
            render.generation
        )
    }

    /**
     * [player] joined: their client holds no team yet, so whatever was remembered for them as a viewer
     * (a send that raced their previous quit) is dropped, then [catchUp] sends everything.
     */
    suspend fun handleJoin(player: NametagPlayer) {
        views.forgetViewer(player.uuid)
        catchUp(player)
    }

    /**
     * Sends the current nametag of [player] to every viewer (themselves included) and every other
     * player's nametag to [player], as far as they do not hold it already.
     */
    private suspend fun catchUp(player: NametagPlayer) {
        if (isPrevented(player) || !player.isOnline) {
            return
        }

        val playerNametag = render(player)
        val config = NametagConfig.getConfig()

        for (viewer in NametagPlatform.onlinePlayers()) {
            if (!player.isOnline) {
                return
            }

            if (isPrevented(viewer)) {
                continue
            }

            sendTo(viewer, player, playerNametag, config)

            if (viewer.uuid != player.uuid) {
                // The last render of everybody else, without a clan lookup per player.
                val viewerNametag = lastOrRender(viewer)

                if (viewer.isOnline) {
                    sendTo(player, viewer, viewerNametag, config)
                }
            }
        }
    }

    /** Sends the nametag of [player] to [viewer], who can see them again. */
    suspend fun handleJoin(player: NametagPlayer, viewer: NametagPlayer) {
        if (isPrevented(player) || isPrevented(viewer)) {
            return
        }

        val nameTag = lastOrRender(player)

        if (!player.isOnline) {
            return
        }

        sendTo(viewer, player, nameTag, NametagConfig.getConfig())
    }

    /** Renders the nametag of [player] again and sends it to every viewer it changed for. */
    suspend fun handleDataUpdate(player: NametagPlayer) {
        if (isPrevented(player)) {
            return
        }

        val nameTag = render(player)

        if (!player.isOnline) {
            return
        }

        val config = NametagConfig.getConfig()

        for (viewer in NametagPlatform.onlinePlayers()) {
            if (isPrevented(viewer)) {
                continue
            }

            sendTo(viewer, player, nameTag, config)
        }
    }

    /**
     * Removes the nametag of [player], who left, from every viewer holding it - also while their
     * updates are prevented - and forgets everything about them.
     */
    fun handleLeave(player: NametagPlayer) {
        val playerName = player.name

        for (viewer in NametagPlatform.onlinePlayers()) {
            if (viewer.uuid == player.uuid) continue
            views.hide(viewer, teamName(playerName, viewer.name))
        }

        views.forgetViewer(player.uuid)
        rendered.remove(player.uuid)
        preventNametagUpdateUuids.remove(player.uuid)
        visibilityOverrides.remove(player.uuid)
    }

    /** Removes the nametag of [player] from [viewer], who can no longer see them. */
    fun handleLeave(player: NametagPlayer, viewer: NametagPlayer) {
        if (isPrevented(player) || isPrevented(viewer)) {
            return
        }

        views.hide(viewer, teamName(player.name, viewer.name))
    }

    /**
     * A packet putting [players] into [team] is about to reach the viewer [viewerUuid]: if it is
     * another plugin's team, they lose their nametag there until [handleTeamReleased].
     */
    fun handleTeamTaken(viewerUuid: UUID, viewerName: String, team: String, players: Collection<String>) =
        views.takenBy(team, players, viewerUuid, viewerName)

    /**
     * A packet removing [players] from [team], or [team] as a whole ([players] is `null`), is about to
     * reach the viewer [viewerUuid].
     *
     * @return the players who have to be put back into their nametag team ([teamName]) instead,
     * because the viewer holds their nametag and [team] is not one of ours
     */
    fun handleTeamReleased(
        viewerUuid: UUID,
        viewerName: String,
        team: String,
        players: Collection<String>?,
    ): List<String> = views.releasedBy(team, players, viewerUuid, viewerName)
}

/**
 * The name of the team [viewerName] sees the nametag of [playerName] under.
 *
 * Nametags are scoped to a single viewer, so the pair of names has to be part of the team name.
 */
fun teamName(playerName: String, viewerName: String) = "$playerName-$viewerName"

/**
 * The display name [teamName] is registered under.
 */
fun teamDisplayName(teamName: String): Component = Component.text("surf-nametag-${teamName}")
