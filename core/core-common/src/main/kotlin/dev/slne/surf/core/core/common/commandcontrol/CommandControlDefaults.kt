package dev.slne.surf.core.core.common.commandcontrol

import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The groups a fresh network starts with (seeded globally by the microservice, author
 * [CommandGroup.DEFAULT_AUTHOR]): every command of surf-core, each opened to the holders of its
 * own permission, so a player sees exactly the surf-core commands their LuckPerms group allows.
 * Commands of vanilla and other plugins stay hidden until a group opens them.
 *
 * Seeded groups that nobody edited follow changes of this list in newer versions; edited ones are
 * never touched (see `docs/commandcontrol.md`).
 */
object CommandControlDefaults {
    val groups: List<CommandGroup> by lazy {
        listOf(
            // Player commands
            group("friend", CorePermissions.Friends.COMMAND_FRIEND, "friend"),
            group("clan", CorePermissions.Clan.COMMAND_CLAN, "clan"),
            group("clanchat", CorePermissions.Clan.COMMAND_CHAT, "cc", "clanchat"),
            group("msg", CorePermissions.Chat.COMMAND_MSG, "msg", "dm", "w", "whisper", "tell", "pm"),
            group("reply", CorePermissions.Chat.COMMAND_REPLY, "reply", "r"),
            group("ignore", CorePermissions.Chat.COMMAND_IGNORE, "ignore"),
            group("playtime", CorePermissions.Playtime.COMMAND_PLAYTIME, "playtime", "pt"),
            group("settings", CorePermissions.Settings.COMMAND_SETTINGS, "settings"),
            group("profile", CorePermissions.Profile.COMMAND_PROFILE, "profile"),
            group("hub", CorePermissions.Hub.COMMAND_HUB, "hub", "lobby", "l"),
            group("whereami", CorePermissions.Hub.COMMAND_WHERE_AM_I, "whereami"),
            group("lastseen", CorePermissions.Network.COMMAND_LAST_SEEN, "lastseen"),
            group("balance", CorePermissions.Transaction.COMMAND_BALANCE, "balance", "bal", "konto", "money"),
            group("pay", CorePermissions.Transaction.COMMAND_PAY, "pay", "bezahlen", "überweisen"),

            // Essentials player commands
            group("spawn", CorePermissions.Essentials.SPAWN_COMMAND, "spawn"),
            group("ping", CorePermissions.Essentials.PING_COMMAND, "ping"),
            group("back", CorePermissions.Essentials.BACK_COMMAND, "back"),
            group("top", CorePermissions.Essentials.TELEPORT_TOP_COMMAND, "top"),
            group("anvil", CorePermissions.Essentials.ANVIL_COMMAND, "anvil"),
            group("cartographytable", CorePermissions.Essentials.CARTOGRAPHY_TABLE_COMMAND, "cartographytable"),
            group("grindstone", CorePermissions.Essentials.GRINDSTONE_COMMAND, "grindstone"),
            group("loom", CorePermissions.Essentials.LOOM_COMMAND, "loom"),
            group("smithingtable", CorePermissions.Essentials.SMITHING_TABLE_COMMAND, "smithingtable"),
            group("stonecutter", CorePermissions.Essentials.STONE_CUTTER_COMMAND, "stonecutter"),
            group("workbench", CorePermissions.Essentials.WORKBENCH_COMMAND, "workbench", "wb"),
            group("echest", CorePermissions.Essentials.ECHEST_COMMAND, "echest"),
            group("hat", CorePermissions.Essentials.HAT_COMMAND, "hat"),
            group("trash", CorePermissions.Essentials.TRASH_COMMAND, "trash"),
            group("rename", CorePermissions.Essentials.RENAME_COMMAND, "rename"),
            group("sign", CorePermissions.Essentials.SIGN_COMMAND, "sign"),
            group("suicide", CorePermissions.Essentials.SUICIDE_COMMAND, "suicide"),
            group("list", CorePermissions.Essentials.LIST_COMMAND, "list"),

            // Team commands
            group("vanish", CorePermissions.Vanish.TEAM_VANISH, "vanish"),
            group("teamchat", CorePermissions.Chat.TEAM_TEAMCHAT, "teamchat", "tc"),
            group("spy", CorePermissions.Chat.TEAM_SPY, "spy"),
            group("slowchat", CorePermissions.Chat.TEAM_SLOWCHAT, "slowchat"),
            group("death", CorePermissions.DeathMessages.TEAM_DEATH, "death"),
            group("gamemode", CorePermissions.Essentials.GAME_MODE_COMMAND, "gamemode", "gm"),
            group("fly", CorePermissions.Essentials.FLY_COMMAND, "fly"),
            group("god", CorePermissions.Essentials.GOD_COMMAND, "god"),
            group("heal", CorePermissions.Essentials.HEAL_COMMAND, "heal"),
            group("speed", CorePermissions.Essentials.SPEED_COMMAND, "speed"),
            group("teleport", CorePermissions.Essentials.TELEPORT_COMMAND, "teleport", "tp"),
            group("spectate", CorePermissions.Essentials.SPECTATE_COMMAND, "spectate"),
            group("clear", CorePermissions.Essentials.CLEAR_COMMAND, "clear"),

            // Administration
            group("surfcore", CorePermissions.Admin.ROOT, "surfcore"),
        )
    }

    /** The names of [groups]. */
    val names: Set<String> by lazy { groups.mapTo(linkedSetOf()) { it.name } }

    private fun group(name: String, permission: String, vararg commands: String) =
        CommandGroup(ConfigScope.Global.key, name, permission, commands.toList())
}
