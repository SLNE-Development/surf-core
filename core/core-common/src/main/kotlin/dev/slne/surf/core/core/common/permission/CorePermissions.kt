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

    /** The former surf-core: `/surfcore core …` and Velocity's `/core`. */
    object Core {
        /** `/surfcore core …` on Paper and Minestom. */
        val COMMAND_CORE = create("$COMMAND.core")

        // Velocity /core
        val VELOCITY_COMMAND = create(COMMAND)
        val VELOCITY_COMMAND_PLAYER = create("$COMMAND.player")
        val VELOCITY_COMMAND_SERVICE = create("$COMMAND.service")
        val VELOCITY_COMMAND_TOGGLE_SERVICE_STATUS_MESSAGES = create("$COMMAND.togglecoreservicestatusmessages")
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

        /** Lets `/playtime <spieler>` show the playtime of other players. */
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
}
