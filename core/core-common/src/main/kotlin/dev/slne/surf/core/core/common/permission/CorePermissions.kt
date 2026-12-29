package dev.slne.surf.core.core.common.permission

/**
 * Every permission node of surf-core, grouped per feature, the same on every platform. Each node is
 * declared through the one [SurfPermissionRegistry] ([permissionRegistry]), so the platform
 * registrars make all of them known to LuckPerms.
 *
 * Adding a feature: add a nested `object <Feature>` with `val X = create("surf.core....")`;
 * [declareAll] picks it up. See docs/command-conventions.md for the scheme.
 */
object CorePermissions : SurfPermissionRegistry by permissionRegistry() {
    private const val COMMAND = "surf.core.command"
    private const val TEAM = "surf.core.team"
    private const val ADMIN = "surf.core.admin"

    /**
     * Declares every node of every nested group. Nested objects are initialised lazily by the JVM,
     * so the platform registrars call this once at start; nodes declared later (at runtime) reach
     * them anyway.
     */
    fun declareAll() {
        for (group in CorePermissions::class.java.declaredClasses) {
            Class.forName(group.name, true, group.classLoader)
        }
    }

    /** The admin command (`/surfcore`, `/surfcorevelocity`). */
    object Admin {
        /** Needed to see the admin command at all; actions are `surf.core.admin.<feature>.<action>`. */
        val ROOT = create(ADMIN)
    }

    /** The former surf-core: `/surfcore core …` and `/surfcorevelocity core …` (formerly `/core`). */
    object Core {
        private const val ADMIN_CORE = "$ADMIN.core"

        // Paper and Minestom
        val ADMIN_RELOAD = create("$ADMIN_CORE.reload")
        val ADMIN_CLEAR_PLAYER_CACHE = create("$ADMIN_CORE.clearplayercache")
        val ADMIN_TEST_SEND = create("$ADMIN_CORE.testsend")

        // Velocity
        val ADMIN_VERSION = create("$ADMIN_CORE.version")
        val ADMIN_STATUS_MESSAGES = create("$ADMIN_CORE.statusmessages")
        val ADMIN_PLAYERS = create("$ADMIN_CORE.players")
        val ADMIN_PLAYER = create("$ADMIN_CORE.player")
        val ADMIN_SERVICES = create("$ADMIN_CORE.services")
        val ADMIN_SERVICE = create("$ADMIN_CORE.service")

        /** `service sudo`: console access to a backend, so it has a node of its own. */
        val ADMIN_SERVICE_SUDO = create("$ADMIN_CORE.service.sudo")
    }

    /** `/hub`, `/whereami`. */
    object Hub {
        val COMMAND_HUB = create("$COMMAND.hub")
        val COMMAND_WHERE_AM_I = create("$COMMAND.whereami")

        /** Gets the `/whereami` output on every join. */
        val JOIN_WHERE_AM_I = create("surf.core.whereamijoin")
    }

    /** The network commands (`/lastseen`, `/n…`). */
    object Network {
        val COMMAND_LAST_SEEN = create("$COMMAND.lastseen")
        val COMMAND_NETWORK_LIST = create("$COMMAND.networklist")
        val COMMAND_NETWORK_TELEPORT = create("$COMMAND.networkteleport")
        val COMMAND_NETWORK_SERVER = create("$COMMAND.networkserver")
        val COMMAND_NETWORK_BROADCAST = create("$COMMAND.networkbroadcast")
        val COMMAND_NETWORK_SEND = create("$COMMAND.networksend")
        val COMMAND_NETWORK_SERVER_MAX_PLAYERS = create("$COMMAND.nservermaxplayers")
        val COMMAND_INFO = create("$COMMAND.info")
        val COMMAND_INFO_PLAYER = create("$COMMAND.info.player")
        val COMMAND_INFO_SERVER = create("$COMMAND.info.server")
    }

    /** Player sessions and logins. */
    object Player {
        /** Joins full servers. */
        val BYPASS_MAX_PLAYERS = create("surf.core.bypassmaxplayers")

        /** Velocity: may log in over a blocked domain (warned instead of kicked). */
        val BYPASS_BLOCKED_DOMAIN = create("surf.core.bypass")

        /** Velocity: may log in over the team domain. */
        val TEAM_DOMAIN = create(TEAM)
    }

    /** The server registry. */
    object Server {
        /** Is told in game when servers start and stop. */
        val NOTIFY = create("surf.core.servernotify")
    }

    object Chat {
        private const val ADMIN_CHAT = "$ADMIN.chat"
        private const val PREFIX = "surf.core.chat"

        // Player commands
        val COMMAND_MSG = create("$COMMAND.msg")
        val COMMAND_REPLY = create("$COMMAND.reply")
        val COMMAND_IGNORE = create("$COMMAND.ignore")
        val COMMAND_IGNORE_ADD = create("$COMMAND.ignore.add")
        val COMMAND_IGNORE_REMOVE = create("$COMMAND.ignore.remove")
        val COMMAND_IGNORE_LIST = create("$COMMAND.ignore.list")

        // Team commands
        val TEAM_TEAMCHAT = create("$TEAM.teamchat")
        val TEAM_SPY = create("$TEAM.spy")
        val TEAM_SLOWCHAT = create("$TEAM.slowchat")

        // Admin actions (/surfcore chat ...)
        val ADMIN_RELOAD = create("$ADMIN_CHAT.reload")
        val ADMIN_LOOKUP = create("$ADMIN_CHAT.lookup")
        val ADMIN_STATUS = create("$ADMIN_CHAT.status")
        val ADMIN_TOGGLE = create("$ADMIN_CHAT.toggle")
        val ADMIN_SERVERS = create("$ADMIN_CHAT.servers")

        // Bypasses
        val BYPASS_FILTER = create("$PREFIX.bypass.filter")
        val BYPASS_DISABLING = create("$PREFIX.bypass.disabling")
        val BYPASS_FUNCTIONALITY = create("$PREFIX.bypass.functionality")
        val BYPASS_SPY = create("$PREFIX.bypass.spy")
        val SLOW_CHAT_BYPASS = create("$PREFIX.bypass.slowchat")

        /**
         * Team members: cannot be ignored. `/ignore add` refuses them, and their messages, private
         * messages and friend requests reach players who ignored them before.
         */
        val IGNORE_EXEMPT = create("$PREFIX.ignore.exempt")

        // Extra visibility
        /**
         * Sees every join and quit message: also with the setting `connection-messages` off, with
         * connection messages disabled in the config and, if allowed to see vanished players, those
         * of vanished players.
         */
        val CONNECTION_MESSAGE_ALWAYS_SHOW = create("$PREFIX.connection.always-show")
        val SLOW_CHAT_NOTIFY = create("$PREFIX.notify.slowchat")
        val TEAM_NOTIFY_FUNCTIONALITY = create("$PREFIX.notify.functionality")
        val TEAM_NOTIFY_DELETION = create("$PREFIX.notify.deletion")
        val TEAM_NOTIFY_MODERATION = create("$PREFIX.notify.moderation")

        // Buttons on chat messages
        val DELETE_MESSAGE = create("$PREFIX.delete")
        val TELEPORT = create("$PREFIX.teleport")
    }

    object Clan {
        private const val COMMAND_CLAN_ROOT = "$COMMAND.clan"
        private const val ADMIN_CLAN = "$ADMIN.clan"
        private const val PREFIX = "surf.core.clan"

        // Player commands (/clan ..., /cc)
        val COMMAND_CLAN = create(COMMAND_CLAN_ROOT)
        val COMMAND_CREATE = create("$COMMAND_CLAN_ROOT.create")
        val COMMAND_DELETE = create("$COMMAND_CLAN_ROOT.delete")
        val COMMAND_LEAVE = create("$COMMAND_CLAN_ROOT.leave")
        val COMMAND_INFO = create("$COMMAND_CLAN_ROOT.info")
        val COMMAND_WHOIS = create("$COMMAND_CLAN_ROOT.whois")
        val COMMAND_LIST = create("$COMMAND_CLAN_ROOT.list")
        val COMMAND_MEMBERS = create("$COMMAND_CLAN_ROOT.members")
        val COMMAND_INVITE = create("$COMMAND_CLAN_ROOT.invite")
        val COMMAND_REVOKE = create("$COMMAND_CLAN_ROOT.revoke")
        val COMMAND_ACCEPT = create("$COMMAND_CLAN_ROOT.accept")
        val COMMAND_DENY = create("$COMMAND_CLAN_ROOT.deny")
        val COMMAND_PROMOTE = create("$COMMAND_CLAN_ROOT.promote")
        val COMMAND_DEMOTE = create("$COMMAND_CLAN_ROOT.demote")
        val COMMAND_KICK = create("$COMMAND_CLAN_ROOT.kick")
        val COMMAND_DISCORD = create("$COMMAND_CLAN_ROOT.discord")
        val COMMAND_COLOR = create("$COMMAND_CLAN_ROOT.color")
        val COMMAND_CHAT = create("$COMMAND_CLAN_ROOT.chat")

        // Perks: which parts of the clan tag the clan owner may colour
        val TAG_COLOR_FOREGROUND = create("$PREFIX.color.foreground")
        val TAG_COLOR_BACKGROUND = create("$PREFIX.color.background")
        val TAG_COLOR_SHADOW = create("$PREFIX.color.shadow")

        // Admin actions (/surfcore clan ...)
        val ADMIN_RELOAD = create("$ADMIN_CLAN.reload")
        val ADMIN_INVALIDATE_CACHES = create("$ADMIN_CLAN.invalidatecaches")
        val ADMIN_DELETE = create("$ADMIN_CLAN.delete")
        val ADMIN_SET_ROLE = create("$ADMIN_CLAN.setrole")
        val ADMIN_TRANSFER_OWNER = create("$ADMIN_CLAN.transferowner")
        val ADMIN_KICK = create("$ADMIN_CLAN.kick")
        val ADMIN_ADD = create("$ADMIN_CLAN.add")
        val ADMIN_DESCRIPTION = create("$ADMIN_CLAN.description")
        val ADMIN_DISCORD = create("$ADMIN_CLAN.discord")
        val ADMIN_INVITES = create("$ADMIN_CLAN.invites")
        val ADMIN_REVOKE_INVITE = create("$ADMIN_CLAN.revokeinvite")
    }

    /** The config store, the same on Paper, Minestom and Velocity. */
    object Config {
        private const val ADMIN_CONFIG = "$ADMIN.config"

        // Admin actions (/surfcore config ..., /surfcorevelocity config ...)
        val ADMIN_GET = create("$ADMIN_CONFIG.get")
        val ADMIN_SET = create("$ADMIN_CONFIG.set")
        val ADMIN_RESET = create("$ADMIN_CONFIG.reset")
        val ADMIN_EXPORT = create("$ADMIN_CONFIG.export")
        val ADMIN_IMPORT = create("$ADMIN_CONFIG.import")
    }

    /** Discord/Twitch account linking. */
    object Connection {
        // Player commands (/link, /unlink)
        val COMMAND_LINK = create("$COMMAND.link")
        val COMMAND_UNLINK = create("$COMMAND.unlink")

        // Admin actions (/surfcorevelocity connection ...)
        val ADMIN_RELOAD = create("$ADMIN.connection.reload")
        val ADMIN_LOOKUP = create("$ADMIN.connection.lookup")
    }

    object ContentCreator {
        // Admin actions (/surfcore contentcreator ...)
        val ADMIN_RELOAD = create("$ADMIN.contentcreator.reload")
        val ADMIN_DEBUG = create("$ADMIN.contentcreator.debug")
    }

    object Friends {
        private const val COMMAND_FRIEND_ROOT = "$COMMAND.friend"

        // Player commands (/friend ...)
        val COMMAND_FRIEND = create(COMMAND_FRIEND_ROOT)
        val COMMAND_ADD = create("$COMMAND_FRIEND_ROOT.add")
        val COMMAND_REMOVE = create("$COMMAND_FRIEND_ROOT.remove")
        val COMMAND_LIST = create("$COMMAND_FRIEND_ROOT.list")
        val COMMAND_INFO = create("$COMMAND_FRIEND_ROOT.info")
        val COMMAND_REQUESTS = create("$COMMAND_FRIEND_ROOT.requests")
        val COMMAND_ACCEPT = create("$COMMAND_FRIEND_ROOT.accept")
        val COMMAND_DENY = create("$COMMAND_FRIEND_ROOT.deny")
        val COMMAND_REVOKE = create("$COMMAND_FRIEND_ROOT.revoke")

        // Admin actions (/surfcore friends ...)
        val ADMIN_COOLDOWN = create("$ADMIN.friends.cooldown")

        /** Staff: friend requests of the holder are never on cooldown. */
        val COOLDOWN_BYPASS = create("surf.core.friends.cooldown.bypass")
    }

    object Minimap {
        // Admin actions (/surfcore minimap ...)
        val ADMIN_RELOAD = create("$ADMIN.minimap.reload")
        val ADMIN_INFO = create("$ADMIN.minimap.info")
    }

    object Nametag {
        // Admin actions (/surfcore nametag ...)
        val ADMIN_RELOAD = create("$ADMIN.nametag.reload")
    }

    object Playtime {
        // Player commands (/playtime, /pt)
        val COMMAND_PLAYTIME = create("$COMMAND.playtime")

        /** Lets `/playtime <player>` show the playtime of other players. */
        val OTHERS = create("surf.core.playtime.others")

        // Admin actions (/surfcore playtime ...)
        val ADMIN_RELOAD = create("$ADMIN.playtime.reload")
        val ADMIN_RECALCULATE = create("$ADMIN.playtime.recalculate")
        val ADMIN_PAUSE = create("$ADMIN.playtime.pause")
    }

    object Profile {
        // Player commands (/profile)
        val COMMAND_PROFILE = create("$COMMAND.profile")
    }

    /** The queue, the same on Paper, Minestom and Velocity. */
    object Queue {
        private const val ADMIN_QUEUE = "$ADMIN.queue"

        // Admin actions (/surfcore queue ..., /surfcorevelocity queue ...)
        val ADMIN_RELOAD = create("$ADMIN_QUEUE.reload")
        val ADMIN_LIST = create("$ADMIN_QUEUE.list")
        val ADMIN_INFO = create("$ADMIN_QUEUE.info")
        val ADMIN_ENQUEUE = create("$ADMIN_QUEUE.enqueue")
        val ADMIN_DEQUEUE = create("$ADMIN_QUEUE.dequeue")
        val ADMIN_CLEAR = create("$ADMIN_QUEUE.clear")
        val ADMIN_CLEANUP = create("$ADMIN_QUEUE.cleanup")
        val ADMIN_FIX = create("$ADMIN_QUEUE.fix")
        val ADMIN_PAUSE = create("$ADMIN_QUEUE.pause")
        val ADMIN_RESUME = create("$ADMIN_QUEUE.resume")
        val ADMIN_STATUS = create("$ADMIN_QUEUE.status")
        val ADMIN_METRICS = create("$ADMIN_QUEUE.metrics")
    }

    /** Translations (docs/translations.md): `/surfcore i18n …`, `/surfcorevelocity i18n …`. */
    object I18n {
        /** Every server loads all texts again. */
        val ADMIN_RELOAD = create("$ADMIN.i18n.reload")

        /** Changes a text on every server. */
        val ADMIN_SET = create("$ADMIN.i18n.set")
    }

    object Settings {
        private const val COMMAND_SETTINGS_ROOT = "$COMMAND.settings"

        // Player commands (/settings ...)
        val COMMAND_SETTINGS = create(COMMAND_SETTINGS_ROOT)
        val COMMAND_TOGGLE = create("$COMMAND_SETTINGS_ROOT.toggle")
        val COMMAND_INFO = create("$COMMAND_SETTINGS_ROOT.info")

        // Player command (/language ...)
        val COMMAND_LANGUAGE = create("$COMMAND.language")

        // Admin actions (/surfcore settings ...)
        val ADMIN_REFRESH = create("$ADMIN.settings.refresh")
        val ADMIN_LIST = create("$ADMIN.settings.list")
    }

    object Tab {
        // Admin actions (/surfcore tab ...)
        val ADMIN_RELOAD = create("$ADMIN.tab.reload")
    }

    object Vanish {
        // Team commands (/vanish, /vanish spectate)
        val TEAM_VANISH = create("$TEAM.vanish")

        // Admin actions (/surfcore vanish ...)
        val ADMIN_RELOAD = create("$ADMIN.vanish.reload")

        /** Sees every vanished player regardless of their priority. */
        val VANISH_BYPASS = create("surf.core.vanish.bypass")

        /** Keeps the fly state when vanishing and reappearing. */
        val VANISH_SAVE_FLY_STATE = create("surf.core.vanish.save-fly-state")

        /**
         * Prefix of `surf.core.vanish.priority.<n>`: players see vanished players up to their own
         * priority. Not a node itself (the numbers are open-ended), so it is not declared.
         */
        const val VANISH_PRIORITY = "surf.core.vanish.priority"
    }

    /**
     * The former surf-essentials (docs/essentials-permissions.md). Player commands are
     * `surf.core.command.*`, staff tools `surf.core.team.*`, administration and the vanilla
     * overrides `surf.core.admin.<command>[.<branch>]`, other checks `surf.core.essentials.*`.
     */
    object Essentials {
        private const val CHECK = "surf.core.essentials"

        // Player commands
        val SPAWN_COMMAND = create("$COMMAND.spawn")
        val SPAWN_COMMAND_WORLD = create("$COMMAND.spawn.world")
        val PING_COMMAND = create("$COMMAND.ping")
        val PING_COMMAND_OTHER = create("$COMMAND.ping.others")
        val BACK_COMMAND = create("$COMMAND.back")
        val TELEPORT_TOP_COMMAND = create("$COMMAND.top")
        val TELEPORT_TOP_COMMAND_OTHERS = create("$COMMAND.top.others")
        val ANVIL_COMMAND = create("$COMMAND.anvil")
        val CARTOGRAPHY_TABLE_COMMAND = create("$COMMAND.cartographytable")
        val GRINDSTONE_COMMAND = create("$COMMAND.grindstone")
        val LOOM_COMMAND = create("$COMMAND.loom")
        val SMITHING_TABLE_COMMAND = create("$COMMAND.smithingtable")
        val STONE_CUTTER_COMMAND = create("$COMMAND.stonecutter")
        val WORKBENCH_COMMAND = create("$COMMAND.workbench")
        val ECHEST_COMMAND = create("$COMMAND.echest")
        val ECHEST_COMMAND_OTHERS = create("$COMMAND.echest.others")
        val HAT_COMMAND = create("$COMMAND.hat")
        val HAT_COMMAND_OTHERS = create("$COMMAND.hat.others")
        val HAT_COMMAND_BYPASS = create("$CHECK.hat.bypass")
        val TRASH_COMMAND = create("$COMMAND.trash")
        val TRASH_COMMAND_OTHERS = create("$COMMAND.trash.others")
        val RENAME_COMMAND = create("$COMMAND.rename")
        val RENAME_COMMAND_BYPASS = create("$CHECK.rename.bypass.length")
        val RENAME_COMMAND_MINIMESSAGE = create("$CHECK.rename.minimessage")
        val SIGN_COMMAND = create("$COMMAND.sign")
        val SIGN_COMMAND_BYPASS = create("$CHECK.sign.bypass.cooldown")
        val SIGN_COMMAND_BYPASS_LENGTH = create("$CHECK.sign.bypass.length")
        val SUICIDE_COMMAND = create("$COMMAND.suicide")
        val SUICIDE_COMMAND_OTHERS = create("$COMMAND.suicide.others")
        val LIST_COMMAND = create("$COMMAND.list")
        val LIST_COMMAND_WORLD = create("$COMMAND.list.server")

        // Team commands
        val GAME_MODE_COMMAND = create("$TEAM.gamemode")
        val GAME_MODE_COMMAND_OTHERS = create("$TEAM.gamemode.others")
        val GAME_MODE_COMMAND_OFFLINE = create("$TEAM.gamemode.offline")
        val GAME_MODE_SURVIVAL = create("$TEAM.gamemode.survival")
        val GAME_MODE_CREATIVE = create("$TEAM.gamemode.creative")
        val GAME_MODE_ADVENTURE = create("$TEAM.gamemode.adventure")
        val GAME_MODE_SPECTATOR = create("$TEAM.gamemode.spectator")
        val GAME_MODE_SWITCHER = create("$CHECK.gamemode.switcher")
        val FLY_COMMAND = create("$TEAM.fly")
        val FLY_COMMAND_OTHERS = create("$TEAM.fly.others")
        val GOD_COMMAND = create("$TEAM.god")
        val GOD_COMMAND_OTHER = create("$TEAM.god.others")
        val HEAL_COMMAND = create("$TEAM.heal")
        val HEAL_COMMAND_OTHERS = create("$TEAM.heal.others")
        val SPEED_COMMAND = create("$TEAM.speed")
        val SPEED_COMMAND_WALK = create("$TEAM.speed.walk")
        val SPEED_COMMAND_WALK_OTHERS = create("$TEAM.speed.walk.others")
        val SPEED_COMMAND_FLY = create("$TEAM.speed.fly")
        val SPEED_COMMAND_FLY_OTHERS = create("$TEAM.speed.fly.others")
        val TELEPORT_COMMAND = create("$TEAM.teleport")
        val TELEPORT_COMMAND_OTHERS = create("$TEAM.teleport.others")
        val TELEPORT_COMMAND_MANY = create("$TEAM.teleport.many")
        val TELEPORT_COMMAND_OFFLINE = create("$TEAM.teleport.offline")
        val TELEPORT_COMMAND_OFFLINE_OTHERS = create("$TEAM.teleport.offline.others")
        val TELEPORT_RANDOM_COMMAND = create("$TEAM.teleportrandom")
        val TELEPORT_RANDOM_BYPASS = create("$CHECK.teleportrandom.bypass")
        val SPECTATE_COMMAND = create("$TEAM.spectate")
        val SPECTATE_COMMAND_OTHERS = create("$TEAM.spectate.others")
        val INFO_COMMAND = create("$TEAM.info")
        val CLEAR_COMMAND = create("$TEAM.clear")
        val CLEAR_COMMAND_OTHERS = create("$TEAM.clear.others")
        val SKIN_CHANGE_COMMAND = create("$TEAM.skin")
        val SKIN_CHANGE_COMMAND_OTHERS = create("$TEAM.skin.others")

        // Administration, vanilla overrides, cheat and debug tools
        val BROADCAST_COMMAND = create("$ADMIN.broadcast")
        val STOP_COMMAND = create("$ADMIN.stop")
        val STOP_NOTIFY = create("$CHECK.stop.notify")
        val RESTART_COMMAND = create("$ADMIN.restart")
        val RESTART_NOTIFY = create("$CHECK.restart.notify")
        val RELOAD_COMMAND = create("$ADMIN.reload")

        /** `/surfcore essentials reload` (Minestom): only the config file, unlike [RELOAD_COMMAND]. */
        val CONFIG_RELOAD = create("$ADMIN.essentials.reload")
        val OP_COMMAND = create("$ADMIN.op")
        val DEOP_COMMAND = create("$ADMIN.deop")
        val WHITELIST_COMMAND = create("$ADMIN.whitelist")
        val GAME_MODE_COMMAND_DEFAULT = create("$ADMIN.defaultgamemode")
        val DIFFICULTY_COMMAND = create("$ADMIN.difficulty")
        val GAMERULE_COMMAND = create("$ADMIN.gamerule")
        val FUNCTION_COMMAND = create("$ADMIN.function")
        val ADVANCEMENT_COMMAND = create("$ADMIN.advancement")
        val ATTRIBUTE_COMMAND = create("$ADMIN.attribute")
        val EXECUTE_AS_SERVER = create("$ADMIN.execute.asserver")
        val SEED_COMMAND = create("$ADMIN.seed")
        val SET_WORLD_SPAWN_COMMAND = create("$ADMIN.setworldspawn")
        val PLAYER_IDLE_TIMEOUT_COMMAND = create("$ADMIN.setidletimeout")
        val TIME_COMMAND = create("$ADMIN.time")
        val WEATHER_COMMAND = create("$ADMIN.weather")
        val GIVE_COMMAND = create("$ADMIN.give")
        val ENCHANTMENT_COMMAND = create("$ADMIN.enchantment")
        val EXPERIENCE_COMMAND = create("$ADMIN.experience")
        val EFFECT_COMMAND = create("$ADMIN.effect")
        val KILL_COMMAND = create("$ADMIN.kill")
        val KILL_COMMAND_OTHERS = create("$ADMIN.kill.others")
        val KILL_COMMAND_MANY = create("$ADMIN.kill.many")
        val KILL_COMMAND_HASHTAG = create("$ADMIN.kill.hashtag")
        val HURT_COMMAND = create("$ADMIN.hurt")
        val STRIKE_COMMAND = create("$ADMIN.strike")
        val SUMMON_COMMAND = create("$ADMIN.summon")
        val RIDE_COMMAND = create("$ADMIN.ride")
        val SOUND_COMMAND = create("$ADMIN.sound")
        val TEST_SOUND_COMMAND = create("$ADMIN.testsound")
        val REPAIR_COMMAND = create("$ADMIN.repair")
        val REPAIR_COMMAND_OTHERS = create("$ADMIN.repair.others")
        val FILLSTACK_COMMAND = create("$ADMIN.fillstack")
        val ITEM_EDIT_COMMAND = create("$ADMIN.itemedit")
        val ITEM_EDIT_COMMAND_NAME = create("$ADMIN.itemedit.name")
        val ITEM_EDIT_COMMAND_LORE = create("$ADMIN.itemedit.lore")
        val ITEM_EDIT_COMMAND_ENCHANT = create("$ADMIN.itemedit.enchant")
        val TOOL_COMMAND = create("$ADMIN.tool")
        val TOOL_COMMAND_UPGRADE = create("$ADMIN.tool.upgrade")
        val TOOL_COMMAND_DOWNGRADE = create("$ADMIN.tool.downgrade")
        val MAKE_SPECIAL_COMMAND = create("$ADMIN.makespecial")
        val KNIGHT_COMMAND = create("$ADMIN.knight")
        val SPAWNER_COMMAND = create("$ADMIN.spawner")
        val SERIALIZE_ITEM_COMMAND = create("$ADMIN.serializeitem")
        val WORLD_COMMAND = create("$ADMIN.world")
        val WORLD_COMMAND_LIST = create("$ADMIN.world.list")
        val WORLD_COMMAND_JOIN = create("$ADMIN.world.join")
        val WORLD_COMMAND_CREATE = create("$ADMIN.world.create")
        val WORLD_COMMAND_DELETE = create("$ADMIN.world.delete")
        val WORLD_COMMAND_LOAD = create("$ADMIN.world.load")
        val WORLD_COMMAND_UNLOAD = create("$ADMIN.world.unload")
        val WORLD_COMMAND_LOCK = create("$ADMIN.world.lock")
        val WORLD_COMMAND_UNLOCK = create("$ADMIN.world.unlock")
        val WORLD_BYPASS = create("$CHECK.world.bypass")

        /** The node of one game mode, used by `/gamemode` and the F3+F4 switcher alike. */
        fun gameMode(name: String) = when (name.lowercase()) {
            "survival" -> GAME_MODE_SURVIVAL
            "creative" -> GAME_MODE_CREATIVE
            "adventure" -> GAME_MODE_ADVENTURE
            "spectator" -> GAME_MODE_SPECTATOR
            else -> throw IllegalArgumentException("Unknown game mode $name")
        }
    }

    /** The join gates ([dev.slne.surf.core.api.join.JoinRequirements]) and `/surfcore join …`. */
    object Join {
        // Admin actions (/surfcore join ..., /surfcorevelocity join ...)
        /**
         * `/surfcore join maxplayers <amount> [server]`, replaces `/changeslot` and Paper's
         * `/nmaxplayers`; node as decided in docs/essentials-permissions.md.
         */
        val ADMIN_MAX_PLAYERS = create("$ADMIN.maxplayers")
        val ADMIN_REQUIREMENTS = create("$ADMIN.join.requirements")
    }

    /** The former surf-maintenance: the `maintenance` join gate and `/surfcorevelocity maintenance …`. */
    object Maintenance {
        /** Joins the network and servers in maintenance and is not kicked by it. */
        val BYPASS = create("surf.core.maintenance.bypass")

        // Admin actions (/surfcorevelocity maintenance ...)
        val ADMIN_ENABLE = create("$ADMIN.maintenance.enable")
        val ADMIN_DISABLE = create("$ADMIN.maintenance.disable")
        val ADMIN_STATUS = create("$ADMIN.maintenance.status")
        val ADMIN_KICK = create("$ADMIN.maintenance.kick")
        val ADMIN_CANCEL = create("$ADMIN.maintenance.cancel")
        val ADMIN_SERVER = create("$ADMIN.maintenance.server")
    }

    /** The former surf-premium: `/premium` (Velocity). */
    object Premium {
        /** `/premium`: the holder's own premium and priority benefits. */
        val COMMAND_PREMIUM = create("$COMMAND.premium")

        /** `/premium <player>`: the benefits of another player. */
        val COMMAND_PREMIUM_OTHERS = create("$TEAM.premium.others")
    }

    /** The former surf-bitmap-provider: `/surfcore bitmap …` (formerly `/lettergen`). */
    object Bitmap {
        // Admin actions (/surfcore bitmap ...)
        val ADMIN_TRANSLATE = create("$ADMIN.bitmap.translate")
        val ADMIN_HEAD = create("$ADMIN.bitmap.head")
    }

    /** The former surf-whitelist: the `discord-link` join gate and `/surfcore discord-link …`. */
    object DiscordLink {
        /** Joins without a linked Discord account or Discord membership. */
        val BYPASS = create("surf.core.discordlink.bypass")

        // Admin actions (/surfcore discord-link ...)
        val ADMIN_ENABLE = create("$ADMIN.discordlink.enable")
        val ADMIN_DISABLE = create("$ADMIN.discordlink.disable")
        val ADMIN_STATUS = create("$ADMIN.discordlink.status")
        val ADMIN_MEMBERSHIP = create("$ADMIN.discordlink.membership")
        val ADMIN_RELOAD = create("$ADMIN.discordlink.reload")
    }

    /**
     * The former surf-commandcontrol: which commands players see and may run on Paper
     * (docs/commandcontrol.md). The permissions of the groups themselves are declared at runtime
     * when the groups load.
     */
    object CommandControl {
        /** Sees and runs every command; commandcontrol does not filter anything. */
        val BYPASS = create("surf.core.commandcontrol.bypass")

        // Admin actions (/surfcore commandcontrol ...)
        val ADMIN_LIST = create("$ADMIN.commandcontrol.list")
        val ADMIN_SET = create("$ADMIN.commandcontrol.set")
        val ADMIN_ADD = create("$ADMIN.commandcontrol.add")
        val ADMIN_REMOVE = create("$ADMIN.commandcontrol.remove")
        val ADMIN_DELETE = create("$ADMIN.commandcontrol.delete")
        val ADMIN_RELOAD = create("$ADMIN.commandcontrol.reload")
    }

    /** The former surf-deathmessages: the team command `/death` (Paper). */
    object DeathMessages {
        // Team commands (/death last|info|lookup|inventory)
        val TEAM_DEATH = create("$TEAM.death")
        val TEAM_DEATH_LAST = create("$TEAM.death.last")
        val TEAM_DEATH_INFO = create("$TEAM.death.info")
        val TEAM_DEATH_LOOKUP = create("$TEAM.death.lookup")
        val TEAM_DEATH_INVENTORY = create("$TEAM.death.inventory")

        /** Taking the lost items out of the death inventory view (not offered yet: the view is read-only). */
        val TAKE_ITEMS = create("surf.core.deathmessages.takeitems")
    }

    /**
     * The former surf-transaction: `/balance`, `/pay` (Paper, Minestom) and
     * `/surfcore transaction …`.
     */
    object Transaction {
        private const val ADMIN_TRANSACTION = "$ADMIN.transaction"
        private const val ADMIN_CURRENCY = "$ADMIN_TRANSACTION.currency"
        private const val CURRENCY_PREFIX = "surf.core.transaction.currency"

        // Player commands
        val COMMAND_BALANCE = create("$COMMAND.balance")
        val COMMAND_PAY = create("$COMMAND.pay")

        // Team: the balance of other players
        val TEAM_BALANCE_OTHERS = create("$TEAM.balance.others")

        // /surfcore transaction add|remove|deposit|reload
        val ADMIN_ADD = create("$ADMIN_TRANSACTION.add")
        val ADMIN_REMOVE = create("$ADMIN_TRANSACTION.remove")
        val ADMIN_DEPOSIT = create("$ADMIN_TRANSACTION.deposit")
        val ADMIN_RELOAD = create("$ADMIN_TRANSACTION.reload")

        // /surfcore transaction currency …; ADMIN_CURRENCY also shows disabled currencies
        val ADMIN_CURRENCY_ROOT = create(ADMIN_CURRENCY)
        val ADMIN_CURRENCY_CREATE = create("$ADMIN_CURRENCY.create")
        val ADMIN_CURRENCY_LIST = create("$ADMIN_CURRENCY.list")
        val ADMIN_CURRENCY_DEFAULT = create("$ADMIN_CURRENCY.default")
        val ADMIN_CURRENCY_ENABLE = create("$ADMIN_CURRENCY.enable")
        val ADMIN_CURRENCY_DISABLE = create("$ADMIN_CURRENCY.disable")
        val ADMIN_CURRENCY_LOCK = create("$ADMIN_CURRENCY.lock")
        val ADMIN_CURRENCY_UNLOCK = create("$ADMIN_CURRENCY.unlock")

        /**
         * Needed in addition to add/remove/deposit for transactions in the currency [currencyName]
         * (`surf.core.transaction.currency.<name>`); declared when the currencies are loaded.
         */
        fun currency(currencyName: String) = create("$CURRENCY_PREFIX.${currencyName.lowercase()}")
    }
}
