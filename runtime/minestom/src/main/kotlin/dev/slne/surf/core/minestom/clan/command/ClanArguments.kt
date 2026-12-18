package dev.slne.surf.core.minestom.clan.command

import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.GreedyStringArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.clan.command.*
import dev.slne.surf.core.core.client.clan.services.ClientClanService
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.minestom.command.PlayerLookupArgument
import dev.slne.surf.core.minestom.command.commandArgumentScope
import dev.slne.surf.core.minestom.command.failCommand
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

/** Any clan, given by its tag; resolves to `null` for an unknown tag. */
class ClanByTagArgument(nodeName: String) : CustomArgument<Deferred<Clan?>, String>(StringArgument(nodeName), { info ->
    val tag = info.currentInput
    commandArgumentScope.async { SurfClanApi.findClanByTag(tag) }
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
            ClientClanService.computeTagSuggestions(info.currentArg)
        })
    }
}

/** The pending invitation of the sender to a clan, given by the clan's tag (or name). */
fun clanInviteArgument(nodeName: String) =
    PlayerLookupArgument(nodeName, ::findClanInviteByTagOrName) { player -> invitedClanTags(player) }

/** A member of the sender's clan, given by name. */
fun clanMemberArgument(nodeName: String) =
    PlayerLookupArgument(nodeName, ::findClanMember) { player -> clanMemberNames(player) }

/** A player the sender's clan has invited, given by name. */
fun pendingClanInviteArgument(nodeName: String) =
    PlayerLookupArgument(nodeName, ::findPendingInvite) { player -> pendingInviteeNames(player) }

/** The clan the [node] argument names, `null` when it was left out; errors go to [sender]. */
suspend fun CommandArguments.optionalClan(node: String, sender: CommandSender): Clan? {
    if (node !in this) return null
    return get<Deferred<Clan?>>(node).await() ?: failUnknownClan(node, sender)
}

suspend fun CommandArguments.clan(node: String, sender: CommandSender): Clan =
    optionalClan(node, sender) ?: failUnknownClan(node, sender)

private fun CommandArguments.failUnknownClan(node: String, sender: CommandSender): Nothing =
    failCommand(sender.translate("clan.argument.unknown-clan", "tag" to getRaw(node).orEmpty()))

suspend fun CommandArguments.clanInvite(node: String, player: Player): ClanInvite =
    get<Deferred<ClanInvite?>>(node).await()
        ?: failCommand(player.translate("clan.argument.no-invite-from-clan", "clan" to getRaw(node).orEmpty()))

suspend fun CommandArguments.clanMember(node: String, player: Player): ClanMember {
    requireClan(player)
    return get<Deferred<ClanMember?>>(node).await()
        ?: failCommand(player.translate("clan.argument.unknown-member", "name" to getRaw(node).orEmpty()))
}

suspend fun CommandArguments.pendingInvite(node: String, player: Player): ClanInvite {
    requireClan(player)
    return get<Deferred<ClanInvite?>>(node).await()
        ?: failCommand(player.translate("clan.argument.no-invite-for-player", "player" to getRaw(node).orEmpty()))
}

private suspend fun requireClan(player: Player) {
    SurfClanApi.findClanByPlayer(player.uuid) ?: failCommand(player.translate("clan.common.not-in-clan"))
}

/**
 * The name or uuid of a member of the clan named by the [clanNode] argument, suggested from that
 * clan. Unlike [clanMemberArgument], this does not resolve the member: the admin actions resolve
 * it within the chosen clan.
 */
class ClanMemberNameArgument(nodeName: String, clanNode: String) :
    CustomArgument<String, String>(StringArgument(nodeName), { info -> info.currentInput }) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
            memberNamesOfTag(info.previousArgs.getRaw(clanNode))
        })
    }
}

/**
 * The name or uuid of a player with a pending invitation into the clan named by the [clanNode]
 * argument, suggested from that clan's invitations.
 */
class ClanInviteeNameArgument(nodeName: String, clanNode: String) :
    CustomArgument<String, String>(StringArgument(nodeName), { info -> info.currentInput }) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
            pendingInviteeNamesOfTag(info.previousArgs.getRaw(clanNode))
        })
    }
}

/** A clan role, written as its name in any case. */
class ClanRoleArgument(nodeName: String) : CustomArgument<ClanMemberRole, String>(StringArgument(nodeName), { info ->
    parseClanRole(info.currentInput) ?: failCommand(
        info.sender.translate(
            "clan.admin.error.unknown-role",
            "input" to info.currentInput, "roles" to CLAN_ROLE_NAMES.joinToString()
        )
    )
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings(CLAN_ROLE_NAMES))
    }
}

/**
 * A hex color of [length] digits, with or without a leading `#`. Greedy, since a `#` cannot be
 * typed into a plain string argument.
 */
abstract class HexColorArgument<T>(
    nodeName: String,
    length: Int,
    suggestions: List<String>,
    factory: (String) -> T?,
) : CustomArgument<T, String>(GreedyStringArgument(nodeName), { info ->
    val input = info.currentInput.trim()
    normalizeHexColor(input, length)?.let(factory)
        ?: failCommand(invalidHexColorMessage(info.sender.language(), input, length))
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings(suggestions))
    }
}

class ClanTagColorArgument(nodeName: String) : HexColorArgument<TextColor>(
    nodeName, CLAN_TAG_COLOR_LENGTH, CLAN_TAG_COLOR_SUGGESTIONS, { TextColor.fromHexString("#$it") }
)

class ClanTagShadowColorArgument(nodeName: String) : HexColorArgument<ShadowColor>(
    nodeName, CLAN_TAG_SHADOW_COLOR_LENGTH, CLAN_TAG_SHADOW_COLOR_SUGGESTIONS, { ShadowColor.fromHexString("#$it") }
)
