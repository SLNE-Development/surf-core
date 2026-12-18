package dev.slne.surf.core.paper.clan.command

import com.github.shynixn.mccoroutine.folia.scope
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.api.paper.command.args.SuspendCustomArgument
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.clan.command.*
import dev.slne.surf.core.core.client.clan.services.ClientClanService
import dev.slne.surf.core.core.client.clan.command.ClanCommands
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.plugin
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.future
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * Suggests what [names] returns for the player running the command, nothing for other senders.
 */
private fun playerSuggestions(names: suspend (UUID) -> Collection<String>) =
    ArgumentSuggestions.stringCollectionAsync<CommandSender> { info ->
        plugin.scope.future {
            val player = info.sender as? Player ?: return@future emptyList()
            names(player.uniqueId)
        }
    }

private fun CustomArgument.CustomArgumentInfo<String>.playerUuid(): UUID =
    (sender as? Player)?.uniqueId ?: failCommand(sender.translate("common.command.players-only"))

/** Fails the command when the sender is in no clan. */
private suspend fun CustomArgument.CustomArgumentInfo<String>.requireClan(player: UUID) {
    SurfClanApi.findClanByPlayer(player) ?: failCommand(sender.translate("clan.common.not-in-clan"))
}

/** Any clan, given by its tag. */
class ClanByTagArgument(nodeName: String) : SuspendCustomArgument<Clan, String>(StringArgument(nodeName)) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
            plugin.scope.future { ClientClanService.computeTagSuggestions(info.currentArg) }
        })
    }

    override suspend fun CoroutineScope.parse(info: CustomArgumentInfo<String>): Clan =
        SurfClanApi.findClanByTag(info.currentInput)
            ?: failCommand(info.sender.translate("clan.argument.unknown-clan", "tag" to info.currentInput))
}

/**
 * The pending invitation of the sender to a clan, given by the clan's tag (or name). With
 * [rejectClanMembers] (`/clan accept`) a sender who already is in a clan is told so, whether or
 * not an invitation exists.
 */
class ClanInviteArgument(
    nodeName: String,
    private val rejectClanMembers: Boolean = false,
) : SuspendCustomArgument<ClanInvite, String>(StringArgument(nodeName)) {
    init {
        replaceSuggestions(playerSuggestions(::invitedClanTags))
    }

    override suspend fun CoroutineScope.parse(info: CustomArgumentInfo<String>): ClanInvite {
        val player = info.playerUuid()
        if (rejectClanMembers) {
            ClanCommands.alreadyInClan(player, info.sender.language())?.let { failCommand(it.message) }
        }

        return findClanInviteByTagOrName(player, info.currentInput)
            ?: failCommand(info.sender.translate("clan.argument.no-invite-from-clan", "clan" to info.currentInput))
    }
}

/** A member of the sender's clan, given by name. */
class ClanMemberArgument(nodeName: String) : SuspendCustomArgument<ClanMember, String>(StringArgument(nodeName)) {
    init {
        replaceSuggestions(playerSuggestions(::clanMemberNames))
    }

    override suspend fun CoroutineScope.parse(info: CustomArgumentInfo<String>): ClanMember {
        val player = info.playerUuid()
        info.requireClan(player)

        return findClanMember(player, info.currentInput)
            ?: failCommand(info.sender.translate("clan.argument.unknown-member", "name" to info.currentInput))
    }
}

/** A player the sender's clan has invited, given by name. */
class PendingClanInviteArgument(nodeName: String) : SuspendCustomArgument<ClanInvite, String>(StringArgument(nodeName)) {
    init {
        replaceSuggestions(playerSuggestions(::pendingInviteeNames))
    }

    override suspend fun CoroutineScope.parse(info: CustomArgumentInfo<String>): ClanInvite {
        val player = info.playerUuid()
        info.requireClan(player)

        return findPendingInvite(player, info.currentInput)
            ?: failCommand(info.sender.translate("clan.argument.no-invite-for-player", "player" to info.currentInput))
    }
}

/**
 * Suggests the names [names] returns for the clan tag typed into the [clanNode] argument before,
 * narrowed to the ones that start with what is typed.
 */
private fun clanScopedSuggestions(clanNode: String, names: suspend (tag: String?) -> Collection<String>) =
    ArgumentSuggestions.stringCollectionAsync<CommandSender> { info ->
        plugin.scope.future {
            names(info.previousArgs().getRaw(clanNode))
                .filter { it.startsWith(info.currentArg(), ignoreCase = true) }
        }
    }

/**
 * The name or uuid of a member of the clan named by the [clanNode] argument, suggested from that
 * clan. Unlike [ClanMemberArgument], this does not resolve the member: the admin actions resolve
 * it within the chosen clan.
 */
class ClanMemberNameArgument(nodeName: String, clanNode: String) : StringArgument(nodeName) {
    init {
        replaceSuggestions(clanScopedSuggestions(clanNode) { tag -> memberNamesOfTag(tag) })
    }
}

/**
 * The name or uuid of a player with a pending invitation into the clan named by the [clanNode]
 * argument, suggested from that clan's invitations.
 */
class ClanInviteeNameArgument(nodeName: String, clanNode: String) : StringArgument(nodeName) {
    init {
        replaceSuggestions(clanScopedSuggestions(clanNode) { tag -> pendingInviteeNamesOfTag(tag) })
    }
}

/** A clan role, written as its name in any case. */
class ClanRoleArgument(nodeName: String) : CustomArgument<ClanMemberRole, String>(StringArgument(nodeName), { info ->
    parseClanRole(info.currentInput())
        ?: throw CustomArgument.CustomArgumentException.fromAdventureComponent(
            info.sender().translate(
                "clan.admin.error.unknown-role",
                "input" to info.currentInput(), "roles" to CLAN_ROLE_NAMES.joinToString()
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
    suggestions: Collection<String>,
    factory: (String) -> T?,
) : CustomArgument<T, String>(GreedyStringArgument(nodeName), { info ->
    val input = info.currentInput().trim()
    normalizeHexColor(input, length)?.let(factory)
        ?: throw CustomArgument.CustomArgumentException.fromAdventureComponent(
            invalidHexColorMessage(info.sender().language(), input, length)
        )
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
