# Command and permission migration

surf-core 3.0 hosts the commands of eight former projects plus surf-player. Every command and
permission node was renamed to the scheme in [command-conventions.md](command-conventions.md).
This page maps the old names to the new ones so the LuckPerms groups of the live network can be
updated (the LuckPerms migration script, kept outside this repository, implements this mapping).

| Former project | Section below |
|---|---|
| surf-player (and the 14 plugins it replaced: surf-chat, surf-clan, surf-friends, …) | Player, team and admin commands; Chat … Connection nodes |
| surf-core 2.x | Network and core commands; Network and core nodes |
| surf-essentials | Essentials commands; [essentials-permissions.md](essentials-permissions.md) |
| surf-maintenance | Maintenance (Velocity) |
| surf-premium, surf-bitmap-provider | Premium (Velocity) and bitmap (Paper, Minestom) |
| surf-commandcontrol | commandcontrol (Paper) |
| surf-whitelist (surf-freebuild-whitelist) | discord-link (Paper) |
| surf-deathmessages | Team commands (`/death`); Deathmessages nodes |
| surf-transaction | Player commands (`/balance`, `/pay`); admin commands (`/surfcore transaction …`); Transaction nodes; API section surf-transaction |

**surf-player 2.x nodes:** every `surf.player.<rest>` node became `surf.core.<rest>` without other
changes (`surf.player.command.friend.add` → `surf.core.command.friend.add`,
`surf.player.admin.*` → `surf.core.admin.*`, `surf.player.team.spy` → `surf.core.team.spy`), and
`/surfplayer …` / `/surfplayervelocity …` became `/surfcore …` / `/surfcorevelocity …`. The
tables below map the nodes of the plugins *before* surf-player directly to the 3.0 nodes.

**Arguments are English everywhere** (merge plan §5): every page argument is `[page]` (was
`[seite]`), player arguments are `<player>` (was `<spieler>`), every on/off argument accepts and
suggests only `on` and `off` (`an`/`aus` are no longer accepted), and the queue's `[prioritaet]`
is `[priority]`.

## What to do on the live network

1. Grant the default group its player commands **explicitly** (Bukkit treats unknown nodes as
   op-only, so players need them). Do **not** grant the wildcard `surf.core.command.*`: the
   essentials player root also holds the premium perks (`/anvil`, `/echest`, `/hat`, `/trash`,
   `/rename`, `/sign`, the table commands), supporter nodes (`/back`, `/spawn <world>`, `/top`,
   `/ping <player>`), the branches that act on other players (`echest.others`, `hat.others`,
   `trash.others`, `suicide.others`, `top.others`, `ping.others`) and the network actions
   (`networksend`, `networkbroadcast`, `info`, …). With the wildcard every player could open and
   empty another player's ender chest or kill them with `/suicide <player>`.

   ```
   lp group default permission set surf.core.command.hub true
   lp group default permission set surf.core.command.whereami true
   lp group default permission set surf.core.command.msg true
   lp group default permission set surf.core.command.reply true
   lp group default permission set surf.core.command.ignore true
   lp group default permission set surf.core.command.ignore.* true
   lp group default permission set surf.core.command.friend true
   lp group default permission set surf.core.command.friend.* true
   lp group default permission set surf.core.command.clan true
   lp group default permission set surf.core.command.clan.* true
   lp group default permission set surf.core.command.settings true
   lp group default permission set surf.core.command.settings.* true
   lp group default permission set surf.core.command.link true
   lp group default permission set surf.core.command.unlink true
   lp group default permission set surf.core.command.playtime true
   lp group default permission set surf.core.command.profile true
   lp group default permission set surf.core.command.premium true
   lp group default permission set surf.core.command.balance true
   lp group default permission set surf.core.command.pay true
   lp group default permission set surf.core.command.ping true
   lp group default permission set surf.core.command.list true
   ```

   A LuckPerms `x.*` does not match `x` itself, hence both lines for the commands with
   subcommands. `/spawn` (`surf.core.command.spawn`) goes to the default group only on the servers
   that had it before (keep the `server` context). The premium perks go to the premium group, the
   supporter and event nodes to those groups, and every `.others` node only to team ranks; see the
   *Groups* column of [essentials-permissions.md](essentials-permissions.md). Remove a wildcard
   `surf.core.command.*` that an earlier run of this checklist granted.

   Other perks are not below `surf.core.command` either: `surf.core.clan.color.*` and
   `surf.core.playtime.others` must still be granted to the ranks that had the old nodes.
   `/premium` is new below `surf.core.command` (`surf.core.command.premium`); before 3.0 it needed
   no permission.
2. Give staff groups `surf.core.team.<name>` for the team tools they had, and the admin groups
   `surf.core.admin` plus the `surf.core.admin.<feature>.<action>` nodes they need
   (`surf.core.admin.*` for everything). Team tools below `/surfcore` (`/surfcore chat spy`,
   `/surfcore chat slowchat`) additionally need `surf.core.admin` to see `/surfcore` at all. The
   essentials tools are top-level commands as well (`/god`, `/tpoff`, …, see "Essentials commands")
   and need only their own node; only their long form `/surfcore essentials …` needs
   `surf.core.admin`.
3. Replace every old node below with its new node, then remove the old nodes. Nodes marked
   *removed* have no successor.

## Commands

### Player commands (Paper and Minestom unless noted)

| Old command | New command |
|---|---|
| `/msg`, `/dm`, `/w`, `/whisper`, `/tell`, `/pm` | unchanged |
| `/reply`, `/r` | unchanged |
| `/ignore <player>` (toggle) | `/ignore add <player>`, `/ignore remove <player>` |
| `/ignore #list` | `/ignore list [page]` |
| `/friend`, `/f` | `/friend` (shows the help; `/f` removed) |
| `/friend add <player>`, `/fa` | `/friend add <player>` (`/fa` removed) |
| `/friend list`, `/fl` | `/friend list [page]` (`/fl` removed) |
| `/friend info <friend>` | unchanged |
| `/friend remove <friend>` | unchanged, now asks for confirmation |
| `/friend requests` | `/friend requests [page]` |
| `/friend accept <player>` | unchanged |
| `/friend decline <player>` | `/friend deny <player>` |
| `/friend revoke <player>` | unchanged |
| `/clan` | `/clan` (shows the help) |
| `/clan create <name> <tag>` | unchanged |
| `/clan disband` | `/clan delete` (asks for confirmation) |
| `/clan leave` | unchanged (asks for confirmation) |
| `/clan info [clanTag]` | `/clan info [clan]` |
| `/clan whois <player>` | unchanged |
| `/clan list` | `/clan list [page]` |
| `/clan members [clan]` | unchanged |
| `/clan setdiscord <link\|NULL>` | `/clan discord <link\|remove>` |
| `/clan invite <player>` | unchanged |
| – | `/clan revoke <player>` (new: withdraws an invitation) |
| `/clan accept <clan name>` | `/clan accept <clan>` (tag, the name still works) |
| `/clan deny <clan name>` | `/clan deny <clan>` (tag, the name still works) |
| `/clan promote/demote/kick <member>` | unchanged |
| `/clan options tagcolor foreground\|background\|shadow <color>` | `/clan color foreground\|background\|shadow <color>` (`#` optional) |
| `/clan player settings invite [bool]` | removed: setting `clan:invites` in `/settings` |
| `/clan chat <message>`, `/cc`, `/clanchat` | unchanged |
| `/playtime [player]`, `/pt` | unchanged |
| `/profile` | unchanged |
| `/settings` | unchanged (opens the menu) |
| `/settings <setting> [on\|off]` | `/settings toggle <setting> [on\|off]` |
| `/settings <setting> #info` | `/settings info <setting>` |
| – | `/settings help` |
| – | `/language <deutsch\|english\|auto>` (sets the setting `language:override`; node `surf.core.command.language`) |
| `/link [code]`, `/unlink` (Velocity) | unchanged |
| `/nick <name>`, `/nick #unnick` (Paper) | removed (nick feature removed) |
| `/balance [currency [player]]`, `/bal`, `/konto`, `/money` (former surf-transaction) | unchanged |
| `/pay <player> <amount>`, `/bezahlen`, `/überweisen` (former surf-transaction) | unchanged (bounds now from config `transaction`: `payMinimum`, `payMaximum`) |

### Team commands

| Old command | New command |
|---|---|
| `/teamchat`, `/tc` | unchanged, long form `/surfcore chat teamchat <message>` |
| `/spy <player>` (toggle) | `/surfcore chat spy add <player>`, `/surfcore chat spy remove <player>` (network-wide: any player online in the network) |
| `/spy #clear` | `/surfcore chat spy clear` |
| `/slowchat #status` | `/surfcore chat slowchat info` |
| `/slowchat <on\|off>` | `/surfcore chat slowchat toggle [on\|off]` |
| `/vanish`, `/vanish spectate` (Paper) | unchanged, new alias `/v`; long forms `/surfcore vanish toggle\|spectate` |
| `/death` (Paper, former surf-deathmessages) | `/death` (shows the help) |
| `/death last <player>` (Paper) | unchanged |
| `/death findById <deathId>` (Paper) | `/death info <deathId>` |
| `/death lookup [--player\|--time\|--radius\|--world\|--limit\|--page …]` (Paper) | unchanged (`--range` removed, use `--radius`) |
| `/death inventory <deathId>` (Paper) | unchanged |

### Admin commands

Paper and Minestom: `/surfcore`; Velocity: `/surfcorevelocity`. (surf-player 2.x had
`/surfplayer` and `/surfplayervelocity` with the same subcommands.)

| Old command | New command |
|---|---|
| `/surfchat reload`, `/sc reload` | `/surfcore chat reload` |
| `/surfchat lookup [query]` | `/surfcore chat lookup [--filter value ...]` (`--message` now works; filter names and values are tab-completed) |
| `/surfchat lookuphelp` | `/surfcore chat filters [page]` |
| `/surfchat functionality status` | `/surfcore chat status` |
| `/surfchat functionality change <on\|off>` | `/surfcore chat toggle <on\|off>` |
| `/surfchat functionality list [page]` | `/surfcore chat servers [page]` |
| `/clan admin reload` | `/surfcore clan reload` (Velocity: `/surfcorevelocity clan reload`) |
| `/clan admin invalidateAllCaches` | `/surfcore clan invalidatecaches` |
| `/clan admin delete <clan>` | `/surfcore clan delete <clan>` |
| – | `/surfcore clan setrole <clan> <player> <role>` (new: any role, a clan keeps at least one owner) |
| – | `/surfcore clan transferowner <clan> <player>` (new: the previous owner becomes leader) |
| – | `/surfcore clan kick <clan> <player>` (new) |
| – | `/surfcore clan add <clan> <player> [role]` (new: without an invitation) |
| – | `/surfcore clan description <set\|clear> <clan> [text]` (new) |
| – | `/surfcore clan discord <set\|clear> <clan> [link]` (new: ignores the active member threshold) |
| – | `/surfcore clan invites <clan>` (new: pending invitations of a clan) |
| – | `/surfcore clan revokeinvite <clan> <player>` (new) |
| – | `/surfcore friends cooldown clear <player> [target]` (new: deletes friend request cooldowns) |
| `/playtimeadmin reload` | `/surfcore playtime reload` |
| `/playtimeadmin streak recalculate <player>` | `/surfcore playtime recalculate <player>` |
| `/playtimeadmin streak recalculateall` | `/surfcore playtime recalculate` |
| `/playtimeadmin streakpause create <von> <bis>` | `/surfcore playtime pause create <from> <to>` |
| `/playtimeadmin streakpause delete <id>` | `/surfcore playtime pause delete <id>` |
| `/playtimeadmin streakpause list` | `/surfcore playtime pause list` |
| `/squeue list\|info\|enqueue\|dequeue\|clear\|cleanup\|fix [...]` | `/surfcore queue list\|info\|enqueue\|dequeue\|clear\|cleanup\|fix [...]` |
| `/squeue pause pause\|resume\|status [server]` | `/surfcore queue pause\|resume\|status [server]` |
| `/squeue metrics startLogging\|stopLogging\|snapshot` | `/surfcore queue metrics snapshot` (start/stop logging replaced by Prometheus, [monitoring.md](monitoring.md)) |
| – | `/surfcore queue reload` |
| `/squeue-velocity pause <server> pause\|resume\|status` | `/surfcorevelocity queue pause\|resume\|status <server>` |
| – | `/surfcorevelocity queue reload` |
| `/surfSettings refresh\|list` | `/surfcore settings refresh\|list` (Velocity: `/surfcorevelocity settings ...`) |
| `/surftab reload` | `/surfcore tab reload` |
| – | `/surfcore nametag reload` |
| `/surfcontentcreator debug live\|offline` | `/surfcore contentcreator debug live\|offline` |
| – | `/surfcore contentcreator reload` |
| `/minimapcompanion reload` | `/surfcore minimap reload` |
| `/minimapcompanion info <player>` | `/surfcore minimap info <player>` |
| `/vanish reload` | `/surfcore vanish reload` |
| `/surfsocial reload` (Velocity) | `/surfcorevelocity connection reload` |
| `/link lookup <player>` (Velocity) | `/surfcorevelocity connection lookup <player>` |
| `/transaction admin add <player> <currency> <amount>` | `/surfcore transaction add <player> <currency> <amount>` |
| `/transaction admin remove <player> <currency> <amount>` | `/surfcore transaction remove <player> <currency> <amount>` |
| `/transaction admin deposit <uuid> <currency> <amount> <reference>` (Tebex) | `/surfcore transaction deposit <uuid> <currency> <amount> <reference>` |
| `/currency admin create <name> <scale> <symbol> <minimumAmount> <displayName> <symbolDisplay>` | `/surfcore transaction currency create …` (same arguments) |
| `/currency admin list` | `/surfcore transaction currency list` |
| `/currency admin makeDefault <currency>` | `/surfcore transaction currency default <currency>` |
| `/currency admin enable\|disable <currency>` | `/surfcore transaction currency enable\|disable <currency>` |
| `/currency admin lockTransfers\|unlockTransfers <currency>` | `/surfcore transaction currency lock\|unlock <currency>` |
| – | `/surfcore transaction reload` (new: reloads config `transaction`) |
| `/account …` (declared, never registered) | removed |
| – | `/surfcore config get\|set\|reset\|export\|import …` (Velocity: `/surfcorevelocity config …`), see [config-store.md](config-store.md) |
| – | `/surfcore i18n reload\|set …` (Velocity: `/surfcorevelocity i18n …`), see [translations.md](translations.md) |
| – | `/surfcore join requirements`, `/surfcore join maxplayers <amount> [server]` (Velocity: `/surfcorevelocity join requirements`), see [join-requirements.md](join-requirements.md) |

### Essentials commands (Paper)

The team and admin tools of the former surf-essentials are actions of `/surfcore essentials` and,
since 3.3, top-level commands again under their old labels and aliases (plus the action name where
it differs, e.g. `/top`, `/tpoffline`, `/gmoffline`). A top-level command needs only its own node;
the long form additionally needs `surf.core.admin` (to see `/surfcore`). Permission nodes do not
depend on the path; the old → new node mapping is in
[essentials-permissions.md](essentials-permissions.md). Player commands (`/spawn`, `/back`,
`/ping`, `/hat`, `/trash`, `/echest`, `/rename`, `/sign`, `/suicide`, `/workbench` and the other
tables) and the vanilla overrides stay top level. On Minestom the same labels exist for the tools
Minestom has, with the long-form syntax (`/speed both <speed>`, `/skin set <name>`).

| Old command | Command (Paper) | Long form |
|---|---|---|
| `/fly [player]` | `/fly [players]` | `/surfcore essentials fly [players]` |
| `/heal [player]` | `/heal [players]` | `/surfcore essentials heal [players]` |
| `/restart [delay [reason]]` | unchanged (also `/restart schedule [delay [reason]]`) | `/surfcore essentials restart schedule [delay [reason]]` |
| `/restart #cancel` | `/restart cancel` | `/surfcore essentials restart cancel` |
| `/god [player]` | `/god [players]` | `/surfcore essentials god [players]` |
| `/speed [speed]`, `/speed walk\|fly [speed [player]]` | `/speed [speed [players]]` (both speeds), `/speed both\|walk\|fly [speed [players]]` (0–10) | `/surfcore essentials speed both\|walk\|fly [speed [players]]` |
| `/teleportrandom`, `/tpr` | unchanged | `/surfcore essentials tpr` |
| `/teleporttop`, `/tptop [player]` | `/teleporttop`, `/tptop`, `/top [players]` | `/surfcore essentials top [players]` |
| `/teleportoffline`, `/tpo`, `/tpoff <target>` | `/teleportoffline`, `/tpo`, `/tpoff`, `/tpoffline <player>` (also `to <player>`) | `/surfcore essentials tpoffline to <player>` |
| `/tpo <target> <onlineTarget>` | `/tpo <player> <target>` (also `toplayer <player> <target>`) | `/surfcore essentials tpoffline toplayer <player> <target>` |
| `/tpo <target> <location>` | `/tpo <player> <location>` (also `tolocation <player> <location>`) | `/surfcore essentials tpoffline tolocation <player> <location>` |
| `/gamemodeoffline`, `/gmo <gameMode> <target>` | `/gamemodeoffline`, `/gmo`, `/gmoffline <gamemode> <player>` | `/surfcore essentials gmoffline <gamemode> <player>` |
| `/skin <targetName> [target]` | `/skin <player> [target]` (also `set <player> [target]`) | `/surfcore essentials skin set <player> [target]` |
| `/skin reset [target]` | unchanged | `/surfcore essentials skin reset [target]` |
| `/hurt <player> <damage>` | `/hurt <targets> <amount>` (entities, amount ≥ 0) | `/surfcore essentials hurt <targets> <amount>` |
| `/damage <player> <damage>` (alias of `/hurt`) | `/damage` follows the vanilla tree: `<target> <amount> [<damageType> [at <location> \| by <entity> [from <cause>]]]` | – |
| `/strike <players>` | unchanged | `/surfcore essentials strike <players>` |
| `/itemedit displayname\|lore\|enchant …` | `/itemedit displayname <name>\|lore <line> <text>\|enchant <enchantment> <level>` (level 1–255) | `/surfcore essentials itemedit …` |
| `/tool repair\|upgrade\|downgrade` | unchanged | `/surfcore essentials tool repair\|upgrade\|downgrade` |
| `/spawner info <block>` | `/spawner info <pos>` (block position) | `/surfcore essentials spawner info <pos>` |
| `/spawner modify <block> delay\|count\|type\|range …` | `/spawner modify delay\|count\|type\|range <pos> …` (position after the property) | `/surfcore essentials spawner modify …` |
| `/world list\|join\|create\|delete\|load\|unload\|lock\|unlock …` | same verbs (world names only `[a-zA-Z0-9_-]`, at most 64 characters) | `/surfcore essentials world …` |
| `/serializeitem` | unchanged | `/surfcore essentials serializeitem` |
| `/testsound <sound> [pitch [volume]]` | `/testsound <sound> [pitch] [volume]` (any sound key incl. custom sounds; pitch 0–2, volume ≥ 0) | `/surfcore essentials testsound …` |
| `/repair [player]` | `/repair [players]` | `/surfcore essentials repair [players]` |
| `/fillstack` | unchanged | `/surfcore essentials fillstack` |
| `/knight` | unchanged | `/surfcore essentials knight` |
| `/makespecial` (not on survival servers) | unchanged (not on survival servers) | `/surfcore essentials makespecial` |
| `/suicide [player]` | `/suicide [players]` | – |
| `/changeslot <amount>` | – | `/surfcore join maxplayers <amount> [server]` |
| `/sendranks` | removed | – |

The `/restart` announcements on Paper (`halving-above-seconds`, `countdown-steps`) are in the config
store, feature `essentials`, section `restart`. The `/spawn` positions on Minestom (`spawn`,
`instances`) are in `essentials/config.yml` on each server; `/surfcore essentials reload`
(`surf.core.admin.essentials.reload`) reads it again. All essentials texts, including the
unknown-command message, are translation keys `essentials.*` (`/surfcore i18n set …`).

### Premium (Velocity) and bitmap (Paper, Minestom)

| Old command | New command |
|---|---|
| `/premium [player]` | unchanged; needs `surf.core.command.premium` now (grant it to the default group), `[player]` needs `surf.core.team.premium.others` |
| `/lettergen translate <foregroundColorInput> <shadowColorInput> <backgroundColorInput> <affixAmount> <input>` | `/surfcore bitmap translate <foreground> <shadow> <background> <affix> <text>` |
| `/lettergen head <playerName> [scale]` | `/surfcore bitmap head <player> [scale]` |

| Old node | New node |
|---|---|
| – | `surf.core.command.premium` |
| `surf.premium.command.others` | `surf.core.team.premium.others` |
| `surf.bitmap.provider.command.generator` | removed (`surf.core.admin` shows `/surfcore`) |
| `surf.bitmap.provider.command.generator.translate` | `surf.core.admin.bitmap.translate` |
| `surf.bitmap.provider.command.generator.head` | `surf.core.admin.bitmap.head` |

Premium's shop link, group names and Tebex source name are in the config store (feature
`premium`: `shop-url`, `premium-group`, `priority-group`, `tebex-source`).

### Maintenance (Velocity, former surf-maintenance)

Maintenance is a join requirement now ([join-requirements.md](join-requirements.md)); its
settings and texts are in the config store (feature `maintenance`) and the translations.

| Old command | New command |
|---|---|
| `/maintenance enable [countdown]` | `/surfcorevelocity maintenance enable [countdown]` |
| `/maintenance disable` | `/surfcorevelocity maintenance disable` |
| `/maintenance status` | `/surfcorevelocity maintenance status` |
| `/maintenance kick` | `/surfcorevelocity maintenance kick` |
| `/maintenance #cancel` | `/surfcorevelocity maintenance cancel` |
| `/maintenance reload` | removed: edits in the config store apply by themselves (`/surfcorevelocity config set maintenance …`) |
| `/maintenance server <server> enable [countdown]` | `/surfcorevelocity maintenance server enable <server> [countdown]` |
| `/maintenance server <server> disable\|status\|kick\|#cancel` | `/surfcorevelocity maintenance server disable\|status\|kick\|cancel <server>` |

| Old node | New node |
|---|---|
| `surf.maintenance.command` | `surf.core.admin` plus `surf.core.admin.maintenance.enable`, `.disable`, `.status`, `.kick`, `.cancel`, `.server` |
| `surf.maintenance.bypass` | `surf.core.maintenance.bypass` |

### discord-link (Paper, former surf-whitelist / surf-freebuild-whitelist)

The former whitelist plugin (players need a linked Discord account, optionally Discord server
membership) is the feature `discord-link`, a join requirement switched per server.

| Old command / node | New command / node |
|---|---|
| `/fwhitelist-toggle <true\|false>` | `/surfcore discord-link enable\|disable` (this server) |
| – | `/surfcore discord-link membership <on\|off>`, `/surfcore discord-link status`, `/surfcore discord-link reload` |
| `surf.freebuild.whitelist.toggle` | `surf.core.admin.discordlink.enable`, `surf.core.admin.discordlink.disable` (plus `surf.core.admin`) |
| – | `surf.core.admin.discordlink.membership`, `surf.core.admin.discordlink.status`, `surf.core.admin.discordlink.reload` |
| `surf.freebuild.whitelist.bypass` | `surf.core.discordlink.bypass` |

The vanilla `/whitelist` (essentials override, `surf.core.admin.whitelist`) is a separate join
requirement, see [essentials-permissions.md](essentials-permissions.md).

### Network and core commands (former surf-core)

Team and admin commands of the former surf-core moved below the admin command
(`/surfcore` on Paper and Minestom, `/surfcorevelocity` on Velocity). Senders need `surf.core.admin`
to see the admin command at all. `/hub` (`/lobby`, `/l`) and `/whereami` stay player commands.
Since 3.3 the network commands are top-level commands again under their old names (`/nlist`,
`/ninfo`, `/nsend`, `/nserver`, `/nmaxplayers`, `/lastseen`, `/nbroadcast`, `/ntp`, Paper and
Minestom) with the syntax of the long form; they need only their own node.

| Old command | New command |
|---|---|
| `/nlist` | unchanged, long form `/surfcore network list` |
| `/ninfo`, `/ninfo player <target>`, `/ninfo server <server>` | `/ninfo [player <player>\|server <server>]`, long form `/surfcore network info …` |
| `/nsend player\|server\|all\|current …` | `/nsend player <player> <server>\|server <server> <target>\|all <target>\|current <target>`, long form `/surfcore network send …` |
| `/nserver <server>` | unchanged, long form `/surfcore network server <server>` |
| `/nmaxplayers <backend> <maxPlayers>` (Minestom) | `/nmaxplayers <server> <max>` (Paper and Minestom), long form `/surfcore network maxplayers …` |
| `/lastseen <player>` | unchanged, long form `/surfcore network lastseen <player>` |
| `/nbroadcast <message>` | unchanged, long form `/surfcore network broadcast <message>` |
| `/ntp <target>` | `/ntp <player>`, long form `/surfcore network teleport <player>` (Paper's `/tp <name>` reaches other servers as well) |
| `/surfcore core reload` | only checks `config.yml` and lists the changed fields: it is the server's identity and takes effect on the next restart |
| `/surfcore core clearinternalplayercache` | `/surfcore core clearplayercache` (only asks the proxies to resynchronise; it no longer clears the network-wide session map) |
| `/surfcore core testawaitingsend server\|proxy <ziel>` | `/surfcore core testsend server\|proxy <target>` |
| `/core` (Velocity) | `/surfcorevelocity core version` |
| `/core togglecoreservicestatusmessages` | `/surfcorevelocity core statusmessages` |
| `/core player #list` | `/surfcorevelocity core players` |
| `/core player <target> find\|info` | `/surfcorevelocity core player find\|info <player>` |
| `/core player <target> notify <message> [--moderation\|--system\|--warn]` | `/surfcorevelocity core player notify <player> <message> [--moderation\|--system\|--warn]` |
| `/core service #list` | `/surfcorevelocity core services` |
| `/core service <service> info\|shutdown [reason]\|sudo <command>` | `/surfcorevelocity core service info\|shutdown\|sudo <service> [reason\|command]` |

`service sudo` runs the line as the backend's console (any command, every run is logged on the
proxy with sender, server and command). Only permission commands are refused (`lp`, `luckperms`,
`perm(s)`, `permission(s)`, `op`, `deop`, also with a `namespace:` prefix or after `execute … run`).
`service sudo` and `service shutdown` need `SURF_CORE_REMOTE_COMMAND_SECRET` on the proxy and the
target ([deployment-checklist.md](deployment-checklist.md) §6).


## Permission nodes

### Network and core (former surf-core)

The network actions keep their nodes (`surf.core.command.networklist`, `…networksend`,
`…networkserver`, `…nservermaxplayers`, `…networkbroadcast`, `…networkteleport`, `…lastseen`,
`…info`, `…info.player`, `…info.server`). The core actions got admin nodes:

| Old node | New node |
|---|---|
| `surf.core.command.core` (`/surfcore core …`) | `surf.core.admin.core.reload`, `surf.core.admin.core.clearplayercache`, `surf.core.admin.core.testsend` |
| `surf.core.command` (Velocity `/core`) | `surf.core.admin.core.version` |
| `surf.core.command.togglecoreservicestatusmessages` | `surf.core.admin.core.statusmessages` |
| `surf.core.command.player` | `surf.core.admin.core.players`, `surf.core.admin.core.player` |
| `surf.core.command.service` | `surf.core.admin.core.services`, `surf.core.admin.core.service`; `service sudo` additionally needs `surf.core.admin.core.service.sudo` |

### Admin root

| Old node | New node |
|---|---|
| – | `surf.core.admin` (needed to see `/surfcore` and `/surfcorevelocity`) |
| `surf.player.admin` (surf-player 2.x) | `surf.core.admin` |

### Chat

| Old node | New node |
|---|---|
| `surf.chat.command.msg` | `surf.core.command.msg` |
| `surf.chat.command.reply` | `surf.core.command.reply` |
| `surf.chat.command.ignore` | `surf.core.command.ignore`, `surf.core.command.ignore.add`, `surf.core.command.ignore.remove` |
| `surf.chat.command.ignore.list` | `surf.core.command.ignore.list` |
| `surf.chat.command.teamchat` | `surf.core.team.teamchat` (also receives team chat) |
| `surf.chat.command.direct-spy` | `surf.core.team.spy` |
| `surf.chat.command.direct-spy.clear` | `surf.core.team.spy` |
| `surf.chat.slowchat.command` | `surf.core.team.slowchat` |
| `surf.chat.command.surfchat` | `surf.core.admin` |
| `surf.chat.command.surfchat.reload` | `surf.core.admin.chat.reload` |
| `surf.chat.command.surfchat.lookup` | `surf.core.admin.chat.lookup` |
| `surf.chat.command.surfchat.lookup.help` | `surf.core.admin.chat.lookup` |
| `surf.chat.command.surfchat.functionality` | removed (the three actions below have their own nodes) |
| `surf.chat.command.surfchat.functionality.status` | `surf.core.admin.chat.status` |
| `surf.chat.command.surfchat.functionality.toggle` | `surf.core.admin.chat.toggle` |
| `surf.chat.command.surfchat.functionality.list` | `surf.core.admin.chat.servers` |
| `surf.chat.command.surfchat.delete` | `surf.core.chat.delete` (delete button on messages) |
| `surf.chat.command.surfchat.teleport` | `surf.core.chat.teleport` (`[TP]` button in front of the sender's name in chat and in the PM spy; clicking a name now suggests `/msg <name>` for everyone) |
| `surf.chat.bypass.filter` | `surf.core.chat.bypass.filter` |
| `surf.chat.disabling.bypass` | `surf.core.chat.bypass.disabling` |
| `surf.chat.bypass.functionality` | `surf.core.chat.bypass.functionality` |
| `surf.chat.bypass.spy` | `surf.core.chat.bypass.spy` |
| `surf.chat.slowchat.bypass` | `surf.core.chat.bypass.slowchat` |
| `surf.chat.slowchat.notify` | `surf.core.chat.notify.slowchat` |
| `surf.chat.team.notify.functionality` | `surf.core.chat.notify.functionality` |
| `surf.chat.team.notify.deletion` | `surf.core.chat.notify.deletion` |
| `surf.chat.team` (AI moderation notices) | `surf.core.chat.notify.moderation` |
| `surf.chat.connection.always-show` | `surf.core.chat.connection.always-show` (unchanged: the holder's join/quit message reaches every player, despite their setting) |
| – | `surf.core.chat.ignore.exempt` (new, team: cannot be ignored; messages, private messages and friend requests get through older ignores) |

### Clan

| Old node | New node |
|---|---|
| `surf.clan.command.clan` | `surf.core.command.clan` |
| `surf.clan.command.clan.create` | `surf.core.command.clan.create` |
| `surf.clan.command.clan.disband` | `surf.core.command.clan.delete` |
| `surf.clan.command.clan.leave` | `surf.core.command.clan.leave` |
| `surf.clan.command.clan.info` | `surf.core.command.clan.info` |
| `surf.clan.command.clan.whois` | `surf.core.command.clan.whois` |
| `surf.clan.command.clan.setDiscord` | `surf.core.command.clan.discord` |
| `surf.clan.command.clan.invite` | `surf.core.command.clan.invite` |
| – | `surf.core.command.clan.revoke` |
| `surf.clan.command.clan.acceptInvite` | `surf.core.command.clan.accept` |
| `surf.clan.command.clan.denyInvite` | `surf.core.command.clan.deny` |
| `surf.clan.command.clan.promoteMember` | `surf.core.command.clan.promote` |
| `surf.clan.command.clan.demoteMember` | `surf.core.command.clan.demote` |
| `surf.clan.command.clan.kickMember` | `surf.core.command.clan.kick` |
| `surf.clan.command.clan.viewMembers` | `surf.core.command.clan.members` |
| `surf.clan.list` | `surf.core.command.clan.list` |
| `surf.clan.chat` | `surf.core.command.clan.chat` |
| `surf.clan.command.options` | `surf.core.command.clan.color` |
| `surf.clan.command.options.tagColor` | `surf.core.command.clan.color` |
| `surf.clan.command.options.tagColor.foreground` | `surf.core.clan.color.foreground` (perk, also checked for the clan owner on join) |
| `surf.clan.command.options.tagColor.background` | `surf.core.clan.color.background` (perk) |
| `surf.clan.command.options.tagColor.shadow` | `surf.core.clan.color.shadow` (perk) |
| `surf.clan.player` | removed |
| `surf.clan.player.settings` | removed |
| `surf.clan.player.settings.invite` | removed (setting `clan:invites` in `/settings`) |
| `surf.clan.admin` | `surf.core.admin` |
| `surf.clan.admin.reload` | `surf.core.admin.clan.reload` |
| `surf.clan.admin.invalidateCache` | `surf.core.admin.clan.invalidatecaches` |
| `surf.clan.admin.delete` | `surf.core.admin.clan.delete` |
| – | `surf.core.admin.clan.setrole` |
| – | `surf.core.admin.clan.transferowner` |
| – | `surf.core.admin.clan.kick` |
| – | `surf.core.admin.clan.add` |
| – | `surf.core.admin.clan.description` |
| – | `surf.core.admin.clan.discord` |
| – | `surf.core.admin.clan.invites` |
| – | `surf.core.admin.clan.revokeinvite` |

### Friends

| Old node | New node |
|---|---|
| `surf.friends.command` | `surf.core.command.friend` |
| `surf.friends.command.request.send` | `surf.core.command.friend.add` |
| `surf.friends.command.list` | `surf.core.command.friend.list` |
| `surf.friends.command.info` | `surf.core.command.friend.info` |
| `surf.friends.command.remove` | `surf.core.command.friend.remove` |
| `surf.friends.command.request.list` | `surf.core.command.friend.requests` |
| `surf.friends.command.request.accept` | `surf.core.command.friend.accept` |
| `surf.friends.command.request.decline` | `surf.core.command.friend.deny` |
| `surf.friends.command.request.revoke` | `surf.core.command.friend.revoke` |
| `surf.friends.command.jump` | removed (was never used) |
| – | `surf.core.friends.cooldown.bypass` (new, staff: friend requests ignore cooldowns) |
| – | `surf.core.admin.friends.cooldown` (new: `/surfcore friends cooldown clear`) |

### Playtime

| Old node | New node |
|---|---|
| `surf.playtime.command` | `surf.core.command.playtime` |
| `surf.playtime.command.others` | `surf.core.playtime.others` (perk) |
| `surf.playtime.command.admin` | `surf.core.admin.playtime.reload`, `surf.core.admin.playtime.recalculate`, `surf.core.admin.playtime.pause` |

### Profile

| Old node | New node |
|---|---|
| `surf.profile.command.profile` | `surf.core.command.profile` |

### Settings

| Old node | New node |
|---|---|
| `surf.settings.command.settings` | `surf.core.command.settings`, `surf.core.command.settings.toggle`, `surf.core.command.settings.info` |
| `surf.settings.command.surfsettings` | `surf.core.admin` |
| `surf.settings.command.surfsettings.refresh` | `surf.core.admin.settings.refresh` |
| `surf.settings.command.surfsettings.list` | `surf.core.admin.settings.list` |

### Queue

| Old node | New node |
|---|---|
| `surf.queue.command.queue` (Paper, Minestom, Velocity) | `surf.core.admin` |
| `surf.queue.command.queue.list` | `surf.core.admin.queue.list` |
| `surf.queue.command.queue.info` | `surf.core.admin.queue.info` |
| `surf.queue.command.queue.enqueue` | `surf.core.admin.queue.enqueue` |
| `surf.queue.command.queue.dequeue` | `surf.core.admin.queue.dequeue` |
| `surf.queue.command.queue.clear` | `surf.core.admin.queue.clear` |
| `surf.queue.command.queue.cleanup` | `surf.core.admin.queue.cleanup` |
| `surf.queue.command.queue.fix` | `surf.core.admin.queue.fix` |
| `surf.queue.command.queue.pause` (Paper, Minestom) | `surf.core.admin.queue.pause`, `surf.core.admin.queue.resume`, `surf.core.admin.queue.status` |
| `surf.queue.command.pause` (Velocity) | `surf.core.admin.queue.pause`, `surf.core.admin.queue.resume`, `surf.core.admin.queue.status` |
| `surf.queue.command.metrics` | `surf.core.admin.queue.metrics` |
| – | `surf.core.admin.queue.reload` |

### Tab, nametag, content creator, minimap

| Old node | New node |
|---|---|
| `surf.tab.command.surftab` | `surf.core.admin.tab.reload` |
| – | `surf.core.admin.nametag.reload` |
| `surf.contentcreator.command` | `surf.core.admin.contentcreator.debug` |
| – | `surf.core.admin.contentcreator.reload` |
| `surf.minimapcompanion.command` | `surf.core.admin` |
| `surf.minimapcompanion.command.reload` | `surf.core.admin.minimap.reload` |
| `surf.minimapcompanion.command.info` | `surf.core.admin.minimap.info` |

### Vanish

| Old node | New node |
|---|---|
| `surf.vanish.command` | `surf.core.team.vanish` (`/vanish` and `/vanish spectate`) |
| `surf.vanish.command.reload` | `surf.core.admin.vanish.reload` |
| `surf.vanish.command.nick` | removed (nick feature removed) |
| `surf.vanish.bypass` | `surf.core.vanish.bypass` (also shows vanished friends as online in `/friend list`) |
| `surf.vanish.save-fly-state` | `surf.core.vanish.save-fly-state` |
| `surf.vanish.priority.<n>` | `surf.core.vanish.priority.<n>` |

### Connection (Velocity)

| Old node | New node |
|---|---|
| `surf.social.command.link` | `surf.core.command.link` |
| `surf.social.command.unlink` | `surf.core.command.unlink` |
| `surf.social.command.link.lookup` | `surf.core.admin.connection.lookup` |
| `surf.social.command.surfsocial` | `surf.core.admin.connection.reload` |

### Deathmessages (Paper)

| Old node | New node |
|---|---|
| `surf.deathmessages.command.generic` | `surf.core.team.death` (needed for `/death` at all) |
| `surf.deathmessages.command.lookup` | `surf.core.team.death.last`, `surf.core.team.death.lookup` |
| `surf.deathmessages.command.findById` | `surf.core.team.death.info`, `surf.core.team.death.inventory` |
| `surf.deathmessages.interaction.takeitems` | `surf.core.deathmessages.takeitems` (declared; the inventory view is read-only) |

### Transaction (Paper, Minestom)

| Old node | New node |
|---|---|
| `surf.transaction.command.balance` | `surf.core.command.balance` |
| `surf.transaction.command.balance.other` | `surf.core.team.balance.others` |
| `surf.transaction.command.pay` | `surf.core.command.pay` |
| `surf.transaction.command.transaction`, `….transaction.admin` | removed (the subcommands need `surf.core.admin` to see `/surfcore`) |
| `surf.transaction.command.transaction.admin.add` | `surf.core.admin.transaction.add` |
| `surf.transaction.command.transaction.admin.remove` | `surf.core.admin.transaction.remove` |
| `surf.transaction.command.transaction.admin.deposit` | `surf.core.admin.transaction.deposit` |
| `surf.transaction.command.transaction.admin.<currency>` | `surf.core.transaction.currency.<currency>` (still required for add/remove/deposit in that currency) |
| `surf.transaction.command.currency`, `….currency.admin` | `surf.core.admin.transaction.currency` (also lets the holder see and use disabled currencies, as `….currency.admin` did) |
| `surf.transaction.command.currency.admin.create` | `surf.core.admin.transaction.currency.create` |
| `surf.transaction.command.currency.admin.list` | `surf.core.admin.transaction.currency.list` |
| `surf.transaction.command.currency.admin.make-default` | `surf.core.admin.transaction.currency.default` |
| `surf.transaction.command.currency.admin.enable` / `.disable` | `surf.core.admin.transaction.currency.enable` / `.disable` |
| `surf.transaction.command.currency.admin.lock-transfers` / `.unlock-transfers` | `surf.core.admin.transaction.currency.lock` / `.unlock` |
| – | `surf.core.admin.transaction.reload` |
| `surf.transaction.command.account.*` | removed (`/account` was never registered) |

### commandcontrol (Paper)

Groups live in the database now ([commandcontrol.md](commandcontrol.md)); each server's
`commandcontrol/config.yml` is migrated once on start.

| Old command / node | New command / node |
|---|---|
| `/commandcontrol`, `/commandhide` (reload the file) | `/surfcore commandcontrol reload` (`surf.core.admin.commandcontrol.reload`); edits reload by themselves |
| – (edit `config.yml`) | `/surfcore commandcontrol list\|set\|add\|remove\|delete … [--server <s>\|--category <c>\|--global]` (`surf.core.admin.commandcontrol.<action>`) |
| `surf.commandcontrol.bypass` (or the file's `bypass-permission`) | `surf.core.commandcontrol.bypass` |
| group permissions from `allowed-commands.<group>.permission` | unchanged, stored per group |

## Behaviour changes

Deliberate differences from the 14 original plugins that are kept (from the parity audit). One
line each; everything not listed behaves as before.

### Chat

- Caps filter: `spamConfig.maxUppercaseCharsInRow` is the maximum *allowed* run of capitals. With
  the default 5, "HALLO" is allowed and 6 capitals in a row are blocked (surf-chat blocked 5).
- Spam filter: `spamConfig.amount` messages are allowed per `interval`; the next one is blocked.
  Blocked messages no longer count towards the limit, and the repeat check runs before the rate check.
- AI moderation only runs with `enabled: true` **and** a non-blank API key; `passAutoMod` honours
  `enabled` as well.
- `/surfcore chat lookup` with an unknown `--sender`, `--receiver` or `--deletedBy` name aborts
  with "player not found" instead of silently dropping that filter.
- The chat-disabled rejection reads "Der Chat ist auf diesem Server derzeit deaktiviert." (was
  "Der Chat ist vorübergehend deaktiviert.").
- Paper join/quit messages: as in surf-chat, a message another plugin removed (set to `null`) is
  left alone, and `PlayerJoinMessageEvent`/`PlayerQuitMessageEvent` and the chat MOTD only follow a
  public announcement (connection messages enabled, player not vanished, event not cancelled).
  Vanished players and disabled connection messages produce no message for anyone. Minestom sends
  the MOTD on every join, as before.
- MiniPlaceholders is required on Paper (surf-chat had a plain-MiniMessage fallback); see the
  deployment checklist.

### Clan

- Clicking a clan in `/clan list` runs `/clan info <tag>`, so it needs
  `surf.core.command.clan.info` (surf-clan rendered the info through a callback).
- Clan invite opt-outs live in the setting `clan:invites`; the microservice copies the old
  `accepts_clan_invites = false` values once on startup (see the deployment checklist).

### Friends

- The join greeting counts friends online anywhere in the network (minus vanished friends the
  player may not see), not only on the same server.

### Settings

- The settings menu marks the selected value with "»" (was a "▪" marker with the value in bold).
- The menu label of `friend:request-notifications` is "Freundschaftsanfrage-Benachrichtigungen"
  (was "Freundschaftsanfragen"), to tell it apart from the new `friend:requests` setting.
- `deleteSetting` / `DeleteSettingRequestPacket` are gone; settings are deleted with SQL (see the
  deployment checklist).
- `/surfcore settings list` shows the settings this server declares and, separately, those
  only known from the database (created by plugins on other servers). Every server knows every
  stored setting, as surf-settings did.

### Nametag

- The setting `nametag:show-nametags` now works: with `false` the viewer sees no nametags of other
  players. surf-nametag never read it, so players who switched it off earlier see no nametags after
  the switch; the stored values are kept (see the deployment checklist).

### Vanish

- Spectate hotkeys: "Zurück" needs the sneak key held while pressing swap-offhand; a double sneak
  counts only key presses (surf-vanish used swap-offhand within 1 s after a sneak packet).
- A vanished player who joins no longer gets the "hat den Server unsichtbar betreten" notice about
  themself.
- Death messages (Paper) name a vanished player only to players who may see them, whoever the
  death credits: the killer, a projectile's shooter, the player who lit the TNT, the last attacker
  of a fall or fire death. Everybody else gets the message without the vanilla hover (which would
  name them), by the cause of death when the vanished player is the killer of the text; the dead
  player's death screen follows the same rule.

### Playtime

- Your own `/playtime` loads the streak from the microservice (10 s timeout) instead of reading
  only the cache.
- `AfkStateChangeEvent` is fired on the global region thread on Paper, as surf-playtime did.

### Queue

- `/surfcore queue clear` removes the entries but keeps a paused queue paused; resume it with
  `/surfcore queue resume` (surf-queue's clear also resumed it).
- surf-queue's bStats integration was dead code (never started) and was removed.

### Messages

- Replies for "nothing found" or an empty list use the info prefix instead of the error prefix
  (command conventions §4): empty ignore list, chat lookup without results, no streak pauses,
  no sessions found, empty queue, no settings, no friend request cooldowns to delete.

### Other

- Permission nodes are no longer registered with Bukkit through surf-api `PermissionRegistry`;
  grant them explicitly (see "What to do on the live network"). Since surf-core 3.0 every node
  is declared in one registry (`CorePermissions`) and made known to LuckPerms on every platform
  again (Paper: Bukkit permissions, Velocity/Minestom: one check on the `default` group), so
  LuckPerms suggests them. Grants are unchanged (on Paper the Bukkit default is op, as with
  surf-api's registry).
- surf-social's unused `encryptUuid` helper was removed; `encryptionSecret` in the Velocity
  `SocialConfig` is no longer read.

## API changes for dependent plugins

The 14 plugin APIs and surf-core's API are now one artifact, `dev.slne.surf.core:surf-core-api-common`
(plus `surf-core-api-paper`, `-velocity`, `-minestom` for platform conveniences such as command
arguments), under `dev.slne.surf.core.api.<feature>`. surf-player 2.x users replace
`dev.slne.surf.player:surf-player-api` and the package prefix `dev.slne.surf.player.api` with
`dev.slne.surf.core.api`; the members are unchanged apart from the player type (last section).
The APIs of the seven plugins: bitmap moved to `dev.slne.surf.core.api.bitmap`
(`surf-bitmap-provider-common` is no longer published); essentials, maintenance, premium,
commandcontrol, whitelist and deathmessages had no public API for other plugins; join gates are
the new `dev.slne.surf.core.api.join` ([join-requirements.md](join-requirements.md)).

For the plugins before surf-player: most code only needs new imports, following the package table
and the general rules below. The tables after that list every public member that has no 1:1
counterpart with the same simple name in its new package. surf-shrieker only changed its package,
so it has no table. There are no deprecated aliases or typealiases in the new API, so everything
below is a hard break.

### Package mapping

| Repo | Old package | New package |
|---|---|---|
| surf-chat | `dev.slne.surf.chat.api.*` | `dev.slne.surf.core.api.chat.*` |
| surf-clan | `dev.slne.clan.api.*` | `dev.slne.surf.core.api.clan.*` (e.g. `clan.api.clan.Clan` → `core.api.clan.clan.Clan`) |
| surf-content-creator | `dev.slne.surf.content.creator.api.*` | `dev.slne.surf.core.api.contentcreator.*` |
| surf-friends | `dev.slne.surf.friends.api.*` | `dev.slne.surf.core.api.friends.*` |
| surf-minimap-companion | `dev.slne.surf.minimapcompanion.api` | `dev.slne.surf.core.api.minimap` |
| surf-nametag | `dev.slne.surf.nametag.api.*` | `dev.slne.surf.core.api.nametag.*` |
| surf-playtime | `dev.slne.surf.playtime.api.common.*` | `dev.slne.surf.core.api.playtime.*` |
| surf-playtime (events) | `dev.slne.surf.playtime.api.paper.event` / `.api.minestom.event` | `dev.slne.surf.core.api.playtime.event` |
| surf-profile | `dev.slne.surf.profile.api` | `dev.slne.surf.core.api.profile` |
| surf-queue | `dev.slne.surf.queue.api.*` | `dev.slne.surf.core.api.queue.*` |
| surf-settings | `dev.slne.surf.settings.api.*` | `dev.slne.surf.core.api.settings.*` |
| surf-shrieker | `dev.slne.surf.shrieker.api.*` | `dev.slne.surf.core.api.shrieker.*` |
| surf-social | `dev.slne.surf.social.api.*` | `dev.slne.surf.core.api.connection.*` |
| surf-tab | `dev.slne.surf.tab.api.*` | `dev.slne.surf.core.api.tab.*` |
| surf-vanish | `dev.slne.surf.vanish.api.*` | `dev.slne.surf.core.api.vanish.*` |
| surf-transaction | `dev.slne.surf.transaction.api.*` | `dev.slne.surf.core.api.transaction.*` |

### General rules

See [api-conventions.md](api-conventions.md) for the full rules.

1. **One entry point per feature:** `Surf<Feature>Api`, used as `SurfXApi.member(...)` (and
   `SurfXApi.INSTANCE` to pass it around). Gone: top-level instance vals (`surfVanishApi`,
   `surfProfileApi`, `surfPlaytimeApi`, `chatProcessorRegistry`), extra services (`ClanService`,
   `ClanMemberService`, `ClanInviteService`, `ClanPlayerService`, `FriendsPlayerManager`,
   `SurfQueueService`), static helpers on domain types (`Clan.byTag`, `SurfQueue.byServer`, …) and
   the opt-in annotations `@InternalClanApi`, `@InternalSurfQueueApi`.
2. **One capability per feature:** per-player types (`FriendsPlayer`, `ClanPlayer`) are removed;
   their members are on `<Feature>Capability`, implemented by `SurfPlayer`
   (`SurfCoreApi.player(uuid)` or `SurfPlayer(uuid)`). Player-specific entry-point
   functions take the player's `UUID` as first parameter.
3. **No platform types:** the API takes and returns UUIDs only, never Bukkit or Minestom
   `Player`/`OfflinePlayer`.
4. **Events are surf-api events** (`SurfSyncEvent`/`SurfAsyncEvent`): listen with
   `@SurfEventHandler` (`dev.slne.surf.api.core.event.SurfEventHandler`), not Bukkit
   `@EventHandler` or a Minestom event node. `handlerList`/`getHandlers()` and the `player` getters
   are gone; use `playerUuid`.
5. **Sealed results gained variants** (listed per repo): an exhaustive `when` needs a new branch.

### surf-chat

| Old API | Replacement |
|---|---|
| `SurfChatApi.getCachedIgnoreList(uuid)` | `SurfChatApi.cachedIgnoreList(uuid)` / `ChatCapability.cachedIgnoreList` |
| `SurfChatApi.getIgnoreList(uuid)` | `SurfChatApi.ignoreList(uuid)` / `ChatCapability.ignoreList()` |
| `SurfChatApi.sendSignedMessage(signedMessage, senderUuid, targetUuid, content)` | `SurfChatApi.sendSignedMessage(senderUuid, targetUuid, signedMessage, content)` (parameter order changed) / `ChatCapability.sendSignedMessage(targetUuid, signedMessage, content)` |
| `MessageRedirectorRegistry` (`register`, `clear`, `redirectors`) | `SurfChatApi.registerMessageRedirector(redirector)`; the registry is internal |
| `ChatProcessorRegistry` class + top-level `chatProcessorRegistry` | `SurfChatApi.registerChatProcessor(PreChatProcessor / PostChatProcessor)`; the registry is internal |
| `MessageValidationResult.MessageValidationError` (nested) | top-level `chat.message.MessageValidationError` |
| `MessageValidationError.DenylistedWord`, `.BadLink`, `.BadCharacters`, `.TooOften` | removed — these checks no longer exist (remaining: `EmptyContent`, `TooManyCaps`, `AutoDisabled`, `ChatDisabled`) |
| `MessageValidationError.errorMessage` (German component) | `errorMessage(audience)` / `errorMessage(language)` or `SurfTranslationsApi.translate(language, error.translationKey)` (3.0.3; the property still works and renders the German text, now with the error prefix) |
| `MessageValidationError.name` (German, e.g. "Zu viele Großbuchstaben") | `id` (stable, English: `empty-content`, `too-many-caps`, `auto-disabled`, `chat-disabled`); `name` is deprecated and returns `id` since 3.0.3 |
| `MessageValidationResult.isSuccess()` | `!isFailure()` or `is MessageValidationResult.Success` |
| `MessageValidationResult.getErrorOrNull()` | `(result as? MessageValidationResult.Failure)?.error` |
| package `api.denylist` (`DenylistEntry`, `DenylistAction`, `DenylistActionType`) | removed — the denylist feature was dropped |

### surf-clan

| Old API | Replacement |
|---|---|
| `Clan.registerListener(l)` / `Clan.unregisterListener(l)` | `SurfClanApi.registerListener(l)` / `SurfClanApi.unregisterListener(l)` |
| `Clan.byPlayer(uuid)`, `UUID.findClanByPlayer()` | `SurfClanApi.findClanByPlayer(uuid)` / `ClanCapability.clan()` |
| `Clan.byUuid(uuid)`, `UUID.findClanByUuid()` | `SurfClanApi.findClanByUuid(clanUuid)` |
| `Clan.byTag(tag)` | `SurfClanApi.findClanByTag(tag)` |
| `Clan.validateClanNameAndTag(name, tag)` | `SurfClanApi.validateClanNameAndTag(name, tag)` |
| `Clan.createClan(name, tag, owner) { }` | `SurfClanApi.createClan(owner, name, tag) { }` (parameter order changed) / `ClanCapability.createClan(name, tag) { }` |
| `Clan.changeClanTagColor(update: ClanTagColor.Update)` | `Clan.changeClanTagColor(update: ClanTagColorUpdate)`; the lambda overload is unchanged except for the receiver type |
| `ClanTagColor.Update` | top-level `ClanTagColorUpdate` (still built with `ClanTagColor.update { }`) |
| `ClanTagColor.Update.Builder` | top-level `ClanTagColorUpdateBuilder` |
| `ClanTagColor.withDefaultsAsFallback(fg, bg, shadow)` | `ClanTagColor(fg ?: Clan.DEFAULT_CLAN_TAG_FOREGROUND_COLOR, bg ?: Clan.DEFAULT_CLAN_TAG_BACKGROUND_COLOR, shadow ?: Clan.DEFAULT_CLAN_TAG_SHADOW_COLOR)` |
| `ClanTagColor?.update { ... }` (lambda overload) | `colorOrNull.update(ClanTagColor.update { ... })` |
| `ClanService`, `ClanInviteService`, `ClanMemberService` (internal) | `SurfClanApi` |
| `ClanInvite.pendingInvitesByPlayer(uuid)` | `SurfClanApi.findClanInvites(uuid)` / `ClanCapability.clanInvites()` |
| `ClanInvite.pendingInviteByPlayerAndClanName(uuid, clanName)` | `SurfClanApi.findClanInvite(uuid, clanName)` / `ClanCapability.clanInvite(clanName)` |
| `ClanInviteAcceptResult` (exhaustive `when`) | new variant `ClanInviteAcceptResult.InviteNotFound` |
| `ClanMember.registerListener(l)` / `unregisterListener(l)` | `SurfClanApi.registerListener(l: ClanMemberListener)` / `unregisterListener(l)` |
| `ClanMember.byUuid(uuid)` | `SurfClanApi.findClanMember(uuid)` / `ClanCapability.clanMember()` |
| `ClanMember.byName(name)` | `SurfClanApi.findClanMemberByName(name)` |
| `ClanPlayer` / `ClanPlayer.byUuid(uuid)` | removed — use `SurfPlayer(uuid)` |
| `ClanPlayer.acceptsClanInvites` | `SettingsCapability.setting(SettingKeys.CLAN_INVITES)` |
| `ClanPlayer.setAcceptsClanInvites(value)` | `SettingsCapability.saveSetting(SettingKeys.CLAN_INVITES, value)` (returns `Unit`, not `Boolean`) |
| `ClanPlayerService` (internal) | removed — see `ClanPlayer` |
| `@InternalClanApi` (`api.util`) | removed — the internal services it marked no longer exist |

### surf-content-creator

| Old API | Replacement |
|---|---|
| `ContentCreatorApi` (incl. `INSTANCE`) | `SurfContentCreatorApi` |
| `ContentCreatorApi.renderLiveTag(uuid, space)` | `SurfContentCreatorApi.liveTag(uuid, space)` / `ContentCreatorCapability.liveTag(space)` |
| `ContentCreatorPlatform` | `StreamingPlatform` |
| `ContentCreatorPlatform.plattform` | `StreamingPlatform.type` |
| `PlatformType.toPlattform(name, state)` | `PlatformType.toStreamingPlatform(name, state)` |
| `ContentCreator.getPlatform(type)` | `ContentCreator.getStreamingPlatform(type)` |
| `StateChangeListener.onStateChanged(uuid, contentCreatorPlatform: ContentCreatorPlatform, newState)` | `onStateChanged(uuid, streamingPlatform: StreamingPlatform, newState)` (now a `fun interface`) |

### surf-friends

| Old API | Replacement |
|---|---|
| `FriendsPlayer` / `FriendsPlayer[uuid]` | `FriendsCapability` / `SurfPlayer(uuid)`, or `SurfFriendsApi.<member>(uuid, ...)` |
| `FriendsPlayer.surfPlayer()` | `uuid.toSurfPlayer()` (`api.friends.utils`) |
| `FriendsPlayer.sendFriendRequest(target: FriendsPlayer)` (and `revokeFriendRequest`, `acceptFriendRequest`, `declineFriendRequest`, `hasSentFriendRequest`, `hasReceivedFriendRequest`, `findFriendship`, `hasFriendship`, `removeFriendship`) | same names on `FriendsCapability`/`SurfFriendsApi`, taking a `UUID` instead of a `FriendsPlayer` |
| `FriendsPlayer.notificationsEnabled` | `FriendsCapability.friendNotificationsEnabled` / `SurfFriendsApi.friendNotificationsEnabled(uuid)` |
| `FriendsPlayer.soundsEnabled` | `FriendsCapability.friendSoundsEnabled` / `SurfFriendsApi.friendSoundsEnabled(uuid)` |
| `FriendsPlayerManager.findPlayer(uuid)` | `SurfPlayer(uuid)` |
| `FriendsPlayerManager.players` | removed — no per-player cache; use `SurfPlayer(uuid)` |
| `FriendsPlayerManager.invalidatePlayer(uuid)` | removed — internal cache handling |
| `SurfPlayer.friendPlayer()` | `SurfPlayer(surfPlayer.uuid)` |
| `FriendRequest.sender` / `.target`, `Friendship.player` / `.friend` | still there; type changed from `FriendsPlayer` to `SurfPlayer` |
| `FriendRequestCreateResult` (exhaustive `when`) | new variants `OnCooldown(targetUuid, remaining)`, `Blocked(targetUuid)`, `RequestsDisabled(targetUuid)` |

### surf-minimap-companion

| Old API | Replacement |
|---|---|
| `SurfMinimapCompanionApi` | `SurfMinimapApi` |
| `SurfMinimapCompanionApi.levelId(playerUuid: UUID)` | `SurfMinimapApi.minimapLevelId(playerUuid)` / `MinimapCapability.minimapLevelId()` |

### surf-nametag

| Old API | Replacement |
|---|---|
| `SurfNametagApi.preventNametagUpdate(uuid): Boolean` | `SurfNametagApi.preventNametagUpdates(uuid)` (returns `Unit`) / `NametagCapability.preventNametagUpdates()` |
| `SurfNametagApi.allowNametagUpdate(uuid): Boolean` | `SurfNametagApi.allowNametagUpdates(uuid)` (returns `Unit`) / `NametagCapability.allowNametagUpdates()` |

### surf-playtime

| Old API | Replacement |
|---|---|
| top-level `surfPlaytimeApi` | `SurfPlaytimeApi` (companion) / `SurfPlaytimeApi.INSTANCE` |
| `SurfPlaytimeApi.getTotalPlaytime(uuid): Long?` | now returns `Long` (non-null) / `PlaytimeCapability.totalPlaytime()` |
| `PlaytimeStreak.SimpleStreak` | removed — use `PlaytimeStreak` (`SurfPlaytimeApi.getLoginStreak(uuid)` / `PlaytimeCapability.loginStreak()`) |
| `playtime.api.paper.event.AfkStateChangeEvent` (Bukkit `Event`, `handlerList`) | `playtime.event.AfkStateChangeEvent(playerUuid, isAfk)`, a `SurfSyncEvent` fired on the global region thread; listen with `@SurfEventHandler` |
| `playtime.api.minestom.event.AfkStateChangeEvent(player: Player, isAfk)` (Minestom `PlayerEvent`) | the same `playtime.event.AfkStateChangeEvent`, UUID-based (`playerUuid`); listen with `@SurfEventHandler` |

### surf-profile

| Old API | Replacement |
|---|---|
| top-level `surfProfileApi` | `SurfProfileApi` (companion) / `SurfProfileApi.INSTANCE`; `openOwnProfileMenu(uuid)` unchanged, also `ProfileCapability.openProfileMenu()` |

### surf-queue

| Old API | Replacement |
|---|---|
| `SurfQueue.byServer(serverName)` / `SurfQueue.byServer(server)` | `SurfQueueApi.queue(serverName)` / `SurfQueueApi.queue(server)` |
| `SurfServer.queue()` (extension) | `SurfQueueApi.queue(server)` |
| `SurfQueueAvailableSlotsProvider.set(provider)` / `.get()` | `SurfQueueApi.availableSlotsProvider = provider` / `SurfQueueApi.availableSlotsProvider` |
| `SurfQueueService` (`api.service`, internal) | `SurfQueueApi` |
| `@InternalSurfQueueApi` | removed — the internal service it marked no longer exists |

### surf-settings

| Old API | Replacement |
|---|---|
| `SurfSettingsApi.getPlayerSettings(uuid)` (deprecated) | removed — read each value with `getSettingValue(uuid, key)` / `SettingsCapability.setting(key)` |
| `SurfSettingsApi.getPlayerSetting(uuid, name)` (deprecated) | `getSettingValue(uuid, key: SettingKey<T>)` / `SettingsCapability.setting(key)` |
| `SurfSettingsApi.createSetting(name, defaultValue)` (deprecated) | `createSetting(SettingKey.ofBoolean/ofInt/ofDouble/ofString(key, default))` |
| `SurfSettingsApi.saveSetting(uuid, playerSetting: PlayerSetting)` (deprecated) | `saveSetting(uuid, key, value)` / `SettingsCapability.saveSetting(key, value)` |
| `SurfSettingsApi.saveSetting(uuid, settingName, settingValue: String)` (deprecated) | `saveSetting(uuid, key, value)` (typed value) |
| `SurfSettingsApi.getSetting(name: String)` (deprecated) | `getSetting(key: SettingKey<T>)` or `getSettings().find { it.name == name }` |
| `SettingKeys.SHOW_SCOREBOARD` (`scoreboard:show-scoreboard`) | removed — the setting was dropped |

`PlayerSetting` still exists in the API, but no public member returns or accepts it any more. A
setting created by a plugin on another server is known on every server (lookups, `/settings`, the
menu), as in surf-settings.

### surf-social → connection

| Old API | Replacement |
|---|---|
| `SurfSocialApi` | `SurfConnectionApi` |
| `SurfSocialApi.findConnection(connectionClass, minecraftUuid)` | `SurfConnectionApi.findConnection(uuid, connectionClass)` (parameter order swapped) / `ConnectionCapability.socialConnection(connectionClass)` |
| `SurfSocialApi.findConnection<T>(minecraftUuid)` (reified extension) | `SurfPlayer(uuid).socialConnection<T>()`, or `SurfConnectionApi.findDiscordConnection(uuid)` / `findTwitchConnection(uuid)` |

### surf-tab

| Old API | Replacement |
|---|---|
| `SurfTabApi.instance` (lowercase) | `SurfTabApi.INSTANCE` |
| `SurfTabApi.updateEntry(uuid)` | `SurfTabApi.updateTabEntry(playerUuid)` / `TabCapability.updateTabEntry()` |
| `SurfTabApi.broadcastEntryUpdate(uuid)` | `SurfTabApi.broadcastTabEntryUpdate(playerUuid)` / `TabCapability.broadcastTabEntryUpdate()` |
| `api.redis.TabEntryUpdateRedisEvent` | removed from the API (internal now) — call `SurfTabApi.broadcastTabEntryUpdate(uuid)` |

`TabEntryRenderEvent.order` keeps surf-tab's meaning: the LuckPerms weight, plus 1,000,000 for a
vanished player (higher is listed first).

### surf-vanish

| Old API | Replacement |
|---|---|
| top-level `surfVanishApi` (deprecated) | `SurfVanishApi` / `SurfVanishApi.INSTANCE` |
| `SurfVanishApi.isVanished(player: OfflinePlayer)` | `SurfVanishApi.isVanished(uuid)` / `VanishCapability.isVanished` |
| `SurfVanishApi.vanishedPlayers(): ObjectSet<OfflinePlayer>` | `SurfVanishApi.vanishedPlayers(): ObjectSet<UUID>` |
| `SurfVanishApi.onlineVanishedPlayersUuid()` | `SurfVanishApi.onlineVanishedPlayers()` |
| `PlayerVanishEvent` / `PlayerReappearEvent` (Bukkit `Event`, `player`, `handlerList`) | same names in `api.vanish.event`, now `SurfSyncEvent(playerUuid)`; listen with `@SurfEventHandler`; use `Bukkit.getPlayer(event.playerUuid)` instead of `event.player` |
| `PlayerNickEvent`, `PlayerUnNickEvent` | removed — the nick feature was dropped |

### surf-transaction

Since 3.0.1 the API follows [api-conventions.md](api-conventions.md): `SurfTransactionApi` plus
`TransactionCapability` on `SurfPlayer`. The full old → new table is in
[transaction-api.md](transaction-api.md); the package is `dev.slne.surf.core.api.transaction`.

| Old API | Replacement |
|---|---|
| dependency `dev.slne.surf.transaction:surf-transaction-api` | `surf-core-api-common` (already on the classpath of every surf-core consumer) |
| `@OptIn(InternalTransactionApi::class)` (`dev.slne.surf.transaction.api.util`) | removed; nothing needs an opt-in |
| `TransactionUser.byUuid(uuid)` | `SurfPlayer(uuid)` (`TransactionCapability`: `balance`, `deposit`, `withdraw`, `transfer`, `withPending*`, …) |
| `Currency.default()` / `Currency.byName(name)` | `SurfTransactionApi.defaultCurrency` / `SurfTransactionApi.findCurrency(name)` |
| plugin dependency `surf-transaction-paper` / `-velocity` / `-minestom` | depend on `surf-core` instead; the API works only where feature `transaction` is switched on (`requiredFeatureService`) |
| Redis events `dev.slne.surf.transaction.paper.redis.events.*` (internal) | `dev.slne.surf.core.core.client.transaction.redis.events.*`; every server must run 3.0 at once |
| PlaceholderAPI `%surf-transaction_…%` | unchanged |

### surf-core 3.0: one player type (surf-core and surf-player)

surf-core's player API and surf-player's community player are merged into one type,
`dev.slne.surf.core.api.player.SurfPlayer`: a value class around the uuid, free to create, never
cached, online and offline alike. It implements every capability: the feature capabilities above
plus `PresenceCapability` (online state, non-suspending) and `HistoryCapability` (stored records,
suspending). Its data now comes from the capabilities, never from fields.

| Old API | Replacement |
|---|---|
| `SurfCommunityPlayer(uuid)`, `SurfPlayerApi.player(uuid)` (surf-player 2.x) | `SurfPlayer(uuid)` / `SurfCoreApi.player(uuid)` |
| `SurfPlayerApi.<feature>` (`.chat`, `.clans`, `.friends`, …) | `SurfCoreApi.<feature>` (same names) |
| `SurfCoreApi.getPlayer(uuid)` (online player or `null`) | `SurfCoreApi.player(uuid).takeIf { it.isOnline }` |
| `SurfCoreApi.getPlayer(name)` | `SurfCoreApi.onlinePlayer(name)` |
| `SurfCoreApi.getOfflinePlayer(uuid)` | `SurfCoreApi.player(uuid)` (every uuid is a player; `firstSeen()` is `null` for one that never joined) |
| `SurfCoreApi.getOfflinePlayer(name)` | `suspend SurfCoreApi.player(name)` (online → player records → Mojang) |
| `SurfCoreApi.getOnlinePlayers(): ObjectSet<SurfPlayer>` | `SurfCoreApi.onlinePlayers(): List<SurfPlayer>`; `onlinePlayers(viewer)` leaves out players the viewer may not see (vanish) |
| `SurfCoreApi.sendText(player, text)`, `api.util.sendText {}` | `player.sendText(text)`, `player.sendText { … }` (`dev.slne.surf.core.api.player.sendText`) |
| `SurfCoreApi.sendPlayerAwaiting(player, server\|proxy)`, `SurfPlayer.sendAwaiting(…)` | `player.send(server\|proxy)` (suspend) |
| `/ntp <target>` dispatched as a command (no API) | `suspend player.teleportTo(target)` / `SurfPresenceApi.teleport(uuid, targetUuid)`: moves the player to the target's server if needed, then teleports them there; returns `SurfTeleportResult` (`Teleported`, `Requested`, `PlayerOffline`, `TargetOffline`, `TargetNotHere`, `TransferFailed(result)`). `/surfcore network teleport` uses the same path |
| `SurfCoreApi.loadOfflinePlayerNameEntries()`, `OfflinePlayerNameCache.findByPrefix` | `SurfCoreApi.knownPlayerNames(prefix, limit)` (cached, non-suspending) |
| `SurfPlayer.lastKnownName`, `.username` | `player.name` (online, `null` otherwise) or `suspend player.lastKnownName()` (any player) |
| `SurfPlayer.isOnline()` | `player.isOnline` |
| `SurfPlayer.currentServer`, `.currentProxy` | same names (`null` while offline); names via `currentServer?.name` |
| `SurfPlayer.currentServerName`, `.currentProxyName` | `player.currentServer?.name`, `player.currentProxy?.name` |
| `SurfPlayer.firstSeen`, `.lastSeen` | `suspend player.firstSeen()`, `suspend player.lastSeen()` |
| — | `player.connectedSince` (when the current session started) |
| `SurfPlayerIp/Name/TextureHistoryService.get…History(uuid)` | `suspend player.ipHistory()`, `nameHistory()`, `textureHistory()` |
| `SurfPlayer.lastKnownIpAddress`, `.transferred`, `.connectionSessionId` | internal (session state of the core) |
| `SurfPlayerConnectEvent(player)`, `SurfPlayerDisconnectEvent(player)` | also carry `name` (and `lastServer` on disconnect): the session may be gone while the event is handled |
| `CommonSurfServer.getPlayers(): ObjectSet<SurfPlayer>` | `List<SurfPlayer>` |
| `SurfServerConnectResult.Status`, `SurfProxyServerConnectionResult.Status` | new value `NO_PROXY`: the server runs standalone (no proxy) |
| `api.friends.utils.toSurfPlayer()`, `SurfPlayer?.displayName()` | removed — `SurfCoreApi.player(uuid)`, `player.name` / `lastKnownName()` |
| top-level `surfCoreApi` (deprecated) | `SurfCoreApi` |
| `CorePlayerStatusAccess`, `PlayerAccessHandler` (Paper) | removed — visibility is part of the core: `SurfCoreApi.canSee(viewer, player)` with a `PlayerViewer` (`CommandSender.asPlayerViewer()` on Paper, `CommandSource.asPlayerViewer()` on Velocity, `CommandSender.asPlayerViewer()` on Minestom) |
| `SurfPlayerArgument`, `SurfOfflinePlayerArgument`, `surfPlayerArgument(…)`, `surfOfflinePlayerArgument(…)` (all platforms) | `playerArgument(…)` (online in the network, vanish-aware) and `offlinePlayerArgument(…)` (any known player, `Deferred<SurfPlayer?>`; a vanished player only appears like an offline one), in `dev.slne.surf.core.api.<platform>.command.argument` |
| `Player.toSurfPlayer()` (threw when the player had no session) | `Player.surfPlayer` (never throws; the value is the uuid) |
| `SurfPlayer.toPlayer()` | `SurfPlayer.bukkitPlayer` / `velocityPlayer` / `minestomPlayer` (`null` when not on this server/proxy) |

`SurfCoreApi.isStandalone` tells whether the server runs without a proxy (see
[deployment-checklist.md](deployment-checklist.md)).
