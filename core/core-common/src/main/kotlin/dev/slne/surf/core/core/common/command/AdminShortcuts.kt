package dev.slne.surf.core.core.common.command

import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * An action of `/surfcore <feature>` that is also a top-level command: [label] and [aliases] are
 * the names it had before surf-core 3.0 (plus the action name where that helps), [permission] is
 * the action's own node. The top-level form needs no `surf.core.admin`. [group] names the
 * commandcontrol default group that opens the labels; groups that existed in 3.0/3.1 (`fly`, `god`,
 * `heal`, `speed`, `top`, `lastseen`) keep their name, which is the key of their stored row.
 */
data class AdminShortcut(
    val feature: String,
    val action: String,
    val permission: String,
    val label: String,
    val aliases: List<String> = emptyList(),
    val group: String = action,
) {
    /** [label] followed by [aliases]. */
    val labels: List<String> get() = listOf(label) + aliases
}

/**
 * The top-level commands of admin actions: the essentials team and admin tools (the former
 * surf-essentials commands) and the network commands (the former `/n…` commands of surf-core 2.x).
 * Paper and Minestom register them from this table, and
 * [dev.slne.surf.core.core.common.commandcontrol.CommandControlDefaults] opens their labels, so a
 * label registered from it cannot be missing from the commandcontrol defaults.
 */
object AdminShortcuts {
    const val ESSENTIALS = "essentials"
    const val NETWORK = "network"

    val all: List<AdminShortcut> by lazy {
        listOf(
            essentials("fly", CorePermissions.Essentials.FLY_COMMAND, "fly"),
            essentials("heal", CorePermissions.Essentials.HEAL_COMMAND, "heal"),
            essentials("restart", CorePermissions.Essentials.RESTART_COMMAND, "restart"),
            essentials("god", CorePermissions.Essentials.GOD_COMMAND, "god"),
            essentials("speed", CorePermissions.Essentials.SPEED_COMMAND, "speed"),
            essentials("tpr", CorePermissions.Essentials.TELEPORT_RANDOM_COMMAND, "teleportrandom", "tpr"),
            essentials("top", CorePermissions.Essentials.TELEPORT_TOP_COMMAND, "teleporttop", "tptop", "top"),
            essentials(
                "tpoffline", CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE, "teleportoffline",
                "tpo", "tpoff", "tpoffline",
            ),
            essentials("gmoffline", CorePermissions.Essentials.GAME_MODE_COMMAND_OFFLINE, "gamemodeoffline", "gmo", "gmoffline"),
            essentials("skin", CorePermissions.Essentials.SKIN_CHANGE_COMMAND, "skin"),
            essentials("hurt", CorePermissions.Essentials.HURT_COMMAND, "hurt"),
            essentials("strike", CorePermissions.Essentials.STRIKE_COMMAND, "strike"),
            essentials("itemedit", CorePermissions.Essentials.ITEM_EDIT_COMMAND, "itemedit"),
            essentials("tool", CorePermissions.Essentials.TOOL_COMMAND, "tool"),
            essentials("spawner", CorePermissions.Essentials.SPAWNER_COMMAND, "spawner"),
            essentials("world", CorePermissions.Essentials.WORLD_COMMAND, "world"),
            essentials("serializeitem", CorePermissions.Essentials.SERIALIZE_ITEM_COMMAND, "serializeitem"),
            essentials("testsound", CorePermissions.Essentials.TEST_SOUND_COMMAND, "testsound"),
            essentials("repair", CorePermissions.Essentials.REPAIR_COMMAND, "repair"),
            essentials("fillstack", CorePermissions.Essentials.FILLSTACK_COMMAND, "fillstack"),
            essentials("knight", CorePermissions.Essentials.KNIGHT_COMMAND, "knight"),
            essentials("makespecial", CorePermissions.Essentials.MAKE_SPECIAL_COMMAND, "makespecial"),

            // Grouped by label: the action names `list` and `teleport` are taken by essentials groups.
            network("list", CorePermissions.Network.COMMAND_NETWORK_LIST, "nlist"),
            network("info", CorePermissions.Network.COMMAND_INFO, "ninfo"),
            network("send", CorePermissions.Network.COMMAND_NETWORK_SEND, "nsend"),
            network("server", CorePermissions.Network.COMMAND_NETWORK_SERVER, "nserver"),
            network("maxplayers", CorePermissions.Network.COMMAND_NETWORK_SERVER_MAX_PLAYERS, "nmaxplayers"),
            network("lastseen", CorePermissions.Network.COMMAND_LAST_SEEN, "lastseen"),
            network("broadcast", CorePermissions.Network.COMMAND_NETWORK_BROADCAST, "nbroadcast"),
            network("teleport", CorePermissions.Network.COMMAND_NETWORK_TELEPORT, "ntp"),
        )
    }

    private val byAction by lazy { all.associateBy { it.feature to it.action } }

    /** The shortcut of the action [action] of `/surfcore <feature>`, or `null` if it has none. */
    fun forAction(feature: String, action: String): AdminShortcut? = byAction[feature to action]

    private fun essentials(action: String, permission: String, label: String, vararg aliases: String) =
        AdminShortcut(ESSENTIALS, action, permission, label, aliases.toList())

    private fun network(action: String, permission: String, label: String) =
        AdminShortcut(NETWORK, action, permission, label, group = label)
}
