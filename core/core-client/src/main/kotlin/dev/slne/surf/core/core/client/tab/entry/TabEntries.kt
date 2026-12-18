package dev.slne.surf.core.core.client.tab.entry

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.tab.event.TabEntryRenderEvent
import dev.slne.surf.core.core.client.contentcreator.LiveTagRenderer
import dev.slne.surf.core.core.client.playtime.afk.AfkService
import dev.slne.surf.core.core.client.tab.hook.ClanHook
import dev.slne.surf.core.core.client.tab.hook.FriendsHook
import dev.slne.surf.core.core.client.tab.hook.LuckPermsHook
import dev.slne.surf.core.core.client.tab.platform.TabPlatform
import dev.slne.surf.core.core.client.tab.platform.TabPlayer
import dev.slne.surf.core.core.client.tab.service.UpdateCoalescer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TextReplacementConfig
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

private val log = logger()

/**
 * The tab list order of a player, as surf-tab computed it.
 */
object TabOrder {
    /**
     * Added to the order of vanished players, so viewers allowed to see them find them at the top
     * of the tab list (a higher order is listed first). Must exceed every LuckPerms weight.
     */
    const val VANISHED_ORDER_OFFSET = 1_000_000

    /**
     * The order passed to [TabEntryRenderEvent]: the LuckPerms weight [lpWeight] (negative weights
     * unchanged), plus [VANISHED_ORDER_OFFSET] if the player is [vanished].
     */
    fun of(lpWeight: Int, vanished: Boolean): Int =
        if (vanished) lpWeight + VANISHED_ORDER_OFFSET else lpWeight

    /**
     * The order a rendered entry is listed with on every platform: [order] (from
     * [TabEntryRenderEvent], possibly changed by a listener), with negative values listed as 0.
     * Paper rejects negative list orders; clamping here instead of in the Paper adapter keeps
     * groups with negative LuckPerms weights sorted the same way on Paper and Minestom.
     */
    fun listed(order: Int): Int = order.coerceAtLeast(0)
}

private val entryUpdateTimeout = 5.seconds
private val clanLookupTimeout = 2.seconds

private val afkTag = buildText {
    appendSpace()
    darkSpacer("[")
    spacer("AFK")
    darkSpacer("]")
}

private val vanishTag = buildText {
    darkSpacer("[")
    error("SPEC")
    darkSpacer("]")
    appendSpace()
}

/**
 * Manages the rendered tab list entries for players connected to this server.
 *
 * Each render creates and fires a [TabEntryRenderEvent], allowing other plugins to modify the
 * player's displayed name and ordering or take over rendering entirely by cancelling the event.
 *
 * Entries are shown with the clan tag last resolved for the player (none on their first render) so
 * they can be displayed immediately. The clan tag is then resolved asynchronously and the entry is
 * shown again only if the tag changed (see [ClanTags]).
 *
 * Optional decorations are resolved independently. A failure while resolving one decoration is
 * logged and replaced by its fallback value without preventing the remaining entry from rendering.
 *
 * The last successfully rendered state of each player is retained to avoid applying identical
 * updates, and the order is only applied when it changed. Concurrent update requests for the same
 * player are coalesced by [UpdateCoalescer]. State of a player who left is never kept: a render that
 * finishes after they left drops what it wrote.
 */
class TabEntries {

    /**
     * Stores the last entry state applied for each player to suppress unchanged updates.
     */
    private val shown = ConcurrentHashMap<UUID, ShownEntry>()

    private val clanTags = ClanTags(::resolveClan)

    @Volatile
    private var started = false

    private val updates = UpdateCoalescer<UUID>(
        runUpdates = { block -> TabPlatform.launch { block() } },
        updateTimeout = entryUpdateTimeout,
        onTimeout = { uuid, _ ->
            log.atWarning().log("Tablist entry update for %s timed out", uuid)
        },
        update = { uuid -> render(uuid) }
    )

    /**
     * Enables processing of entry update requests.
     */
    fun start() {
        started = true
    }

    /**
     * Disables processing of new entry update requests.
     *
     * Requests made through [updateEntry] while this instance is stopped are ignored.
     */
    fun stop() {
        started = false
    }

    /**
     * Requests a re-render of the tab list entry for the player identified by [uuid].
     *
     * Repeated requests for the same player may be coalesced into a single update. The request is
     * ignored while this instance is stopped.
     *
     * @param uuid the UUID of the player whose entry should be updated
     */
    fun updateEntry(uuid: UUID) {
        if (!started) return

        updates.request(uuid, uuid)
    }

    /**
     * Requests a re-render of every currently online player's tab list entry.
     */
    fun updateAll() {
        for (player in TabPlatform.onlinePlayers()) {
            updateEntry(player.uuid)
        }
    }

    /**
     * Forgets the previously rendered state associated with [uuid].
     *
     * This should be called when a player leaves so a later entry for the same UUID is not compared
     * against stale state.
     *
     * @param uuid the UUID of the player whose cached state should be removed
     */
    fun forget(uuid: UUID) {
        shown.remove(uuid)
        clanTags.forget(uuid)
    }

    /**
     * Calls [forget] for [uuid] if they are no longer on this server. Called a moment after a quit,
     * for a render that wrote its state while the quit event still listed the player.
     */
    fun forgetIfGone(uuid: UUID) {
        if (TabPlatform.player(uuid) == null) forget(uuid)
    }

    /**
     * Whether the session [player] belongs to is still on this server: the player is listed with the
     * same audience, not gone and not reconnected in the meantime.
     */
    private fun stillHere(player: TabPlayer): Boolean =
        TabPlatform.player(player.uuid)?.audience === player.audience

    private suspend fun render(uuid: UUID) {
        val player = TabPlatform.player(uuid) ?: return
        val vanished = TabPlatform.isVanished(uuid)

        val event = TabEntryRenderEvent(
            uuid,
            name = if (vanished) {
                player.baseNameSnapshot().darkenColors()
            } else {
                player.baseNameSnapshot()
            },
            // Higher orders are listed first: vanished players at the top, as in surf-tab. Negative
            // orders are listed as 0 on every platform, see TabOrder.listed.
            order = part("order", uuid, 0) {
                TabOrder.of(LuckPermsHook.getWeight(uuid), vanished)
            }
        )

        if (!event.call()) {
            return
        }

        if (!event.decorate) {
            show(
                player,
                event.name,
                event.order,
                event.name.styleUsername(player.username, TextDecoration.BOLD),
                event.name.styleUsername(player.username, TextDecoration.UNDERLINED)
            )
            return
        }

        clanTags.render(uuid, stillHere = { stillHere(player) }) { clan ->
            val decorated = decorate(event.name, player.username, uuid, clan)
            show(player, decorated.name, event.order, decorated.boldName, decorated.underlinedName)
        }
    }

    private suspend fun show(
        player: TabPlayer,
        name: Component,
        eventOrder: Int,
        boldName: Component,
        underlinedName: Component
    ) {
        val order = TabOrder.listed(eventOrder)
        val next = ShownEntry(player.audience, name, order, boldName, underlinedName)
        val previous = shown.put(player.uuid, next)

        if (previous?.sameAs(next) == true) return

        // The render suspended since it looked the player up; if they left meanwhile, forget() has
        // already run and this entry would stay behind until the same UUID joins and quits again.
        if (!stillHere(player)) {
            shown.remove(player.uuid, next)
            return
        }

        if (next.changesOrderOf(previous)) {
            player.showTabOrder(order)
        }

        for (viewer in TabPlatform.onlinePlayers()) {
            showTo(viewer, player, next)
        }
    }

    /**
     * Shows [entry] of [target] to [viewer]: the entry in the viewer's friend highlight style if
     * the viewer highlights [target] as a friend, otherwise [ShownEntry.name]. Nothing is sent to
     * viewers who do not have [target] in their tab list.
     *
     * The name is never broadcast, so each viewer gets exactly one packet and no intermediate name.
     */
    private suspend fun showTo(viewer: TabPlayer, target: TabPlayer, entry: ShownEntry) {
        if (!viewer.canSee(target)) return

        val name = entry.nameFor(FriendsHook.highlightStyle(viewer.uuid, target.uuid))

        part("tab entry", target.uuid, Unit) { viewer.showTabEntryOf(target, name) }
    }

    /**
     * Shows every online player's entry as last rendered to the player identified by [viewerUuid].
     *
     * Needed whenever what the viewer sees changes outside of a re-render of the shown player: the
     * viewer joined, toggled the highlighting or gained or lost a friend.
     */
    fun refreshViewer(viewerUuid: UUID) {
        if (!started) return

        TabPlatform.launch {
            val viewer = TabPlatform.player(viewerUuid) ?: return@launch

            for (target in TabPlatform.onlinePlayers()) {
                val entry = shown[target.uuid] ?: continue

                showTo(viewer, target, entry)
            }
        }
    }

    /**
     * Shows the last rendered entry of [targetUuid] to [viewerUuid] again, for when the server has
     * resent [targetUuid]'s tab list entry to that viewer with its own display name, for example
     * after the viewer was allowed to see [targetUuid] again. A re-render would not help here: it
     * produces the same entry and is suppressed as unchanged.
     */
    fun refreshEntryFor(viewerUuid: UUID, targetUuid: UUID) {
        if (!started) return

        TabPlatform.launch {
            val viewer = TabPlatform.player(viewerUuid) ?: return@launch
            val target = TabPlatform.player(targetUuid) ?: return@launch
            val entry = shown[targetUuid] ?: return@launch

            showTo(viewer, target, entry)
        }
    }

    private class Decorated(val name: Component, val boldName: Component, val underlinedName: Component)

    private fun decorate(name: Component, username: String, uuid: UUID, clan: Component?): Decorated {
        val vanish = part("vanish", uuid, Component.empty()) { vanishTag(uuid) }
        val live = part("live", uuid, Component.empty()) { liveTag(uuid) }
        val afk = part("afk", uuid, Component.empty()) { afkTag(uuid) }

        fun build(name: Component) = buildText {
            append(vanish)
            append(name)
            clan?.let { append(it) }
            append(live)
            append(afk)
        }

        return Decorated(
            build(name),
            build(name.styleUsername(username, TextDecoration.BOLD)),
            build(name.styleUsername(username, TextDecoration.UNDERLINED))
        )
    }

    /**
     * Applies [decoration] to only [username], never the whole name: rank prefixes are bitmap
     * glyphs laid out with negative-space characters, and bold widens every glyph by a pixel,
     * which stretches the prefix background and shifts its letters (an underline would run
     * through the prefix as well). If [username] is not one piece of text within the name, the
     * name stays as it is.
     */
    private fun Component.styleUsername(username: String, decoration: TextDecoration): Component = replaceText(
        TextReplacementConfig.builder()
            .matchLiteral(username)
            .once()
            .replacement { match: TextComponent.Builder -> match.decorate(decoration) }
            .build()
    )

    private suspend fun resolveClan(uuid: UUID): ClanLookup = try {
        withTimeout(clanLookupTimeout) {
            ClanLookup.Resolved(
                ClanHook.getClanTag(uuid)?.let { tag ->
                    buildText {
                        appendSpace()
                        append(tag)
                    }
                }
            )
        }
    } catch (timeout: TimeoutCancellationException) {
        log.atWarning().withCause(timeout).log("Clan lookup for tablist entry %s timed out", uuid)
        ClanLookup.Failed
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        log.atWarning().withCause(throwable)
            .log("Failed to resolve clan tag for tablist entry %s", uuid)
        ClanLookup.Failed
    }

    private fun vanishTag(uuid: UUID): TextComponent {
        return if (TabPlatform.isVanished(uuid)) vanishTag else Component.empty()
    }

    private fun liveTag(uuid: UUID): Component = LiveTagRenderer.render(uuid, space = true)

    private fun afkTag(uuid: UUID): TextComponent {
        return if (AfkService.isAfk(uuid)) afkTag else Component.empty()
    }

    /**
     * Resolves an optional part of a tab list entry while isolating failures from the remaining
     * render operation.
     *
     * Non-cancellation failures are logged and result in [fallback]. Coroutine cancellation is
     * propagated unchanged.
     *
     * @param what a human-readable identifier used when logging resolution failures
     * @param uuid the UUID of the entry being rendered
     * @param fallback the value returned when [value] fails
     * @param value resolves the requested entry part
     * @return the resolved value, or [fallback] if resolution fails
     */
    private inline fun <R> part(what: String, uuid: UUID, fallback: R, value: () -> R): R = try {
        value()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        log.atWarning().withCause(throwable)
            .log("Failed to resolve tablist part %s for entry %s", what, uuid)
        fallback
    }

    // factor: higher = lighter, lower = darker
    private fun Component.darkenColors(factor: Double = 0.6): Component {
        val color = style().color()
        val newColor = color?.let {
            TextColor.color(
                (it.red() * factor).toInt(),
                (it.green() * factor).toInt(),
                (it.blue() * factor).toInt()
            )
        }

        return children(
            children().map { it.darkenColors(factor) }
        ).style(
            style().color(newColor)
        )
    }
}
