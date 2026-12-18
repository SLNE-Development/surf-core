# surf-essentials permissions in surf-core

Decided (accepted as proposed; additionally the default group gets `/list` and every staff group
gets the stop/restart notifications). See [surf-core-merge-plan.md](surf-core-merge-plan.md) §3, §8 and
[command-conventions.md](command-conventions.md)). Source: `EssentialsPermissionRegistry` plus every
`hasPermission` check in surf-essentials (121 nodes incl. two that are checked but not declared).

## Rules used

- `surf.core.command.<cmd>[.<sub>]` – player commands (also former premium perks).
- `surf.core.team.<cmd>[.<sub>]` – staff tools used while playing (gamemode, fly, tp, god, …).
- `surf.core.admin.<cmd>[.<action>]` – server/world administration and cheat/debug tools. Exception
  to the conventions: the vanilla overrides (`/stop`, `/whitelist`, `/give`, `/time`, …) keep their
  own roots (plan §3 "no command is removed"), so `<feature>` is the command name, not a
  `/surfcore` subtree.
- Sub-nodes that gate a **branch** of the command stay below the command node (`.others`, `.many`,
  `.hashtag`, `.world`, `.offline`, per gamemode, `.walk`/`.fly`, world/itemedit/tool actions).
- Checks that are **not** a branch (bypasses, notifications, MiniMessage, gamemode switcher) become
  `surf.core.essentials.<cmd>.<name>` (conventions §5: other checks are `surf.core.<feature>.<name>`).
- Singular `other` becomes `.others` everywhere; camelCase disappears (`gameMode` → `gamemode`).
- Groups: `def` = default, `prem` = premium, `sup` = supporter, `event` = community_manager /
  builder / jr-developer (event servers), `dev/mod` = developer / moderator. `admin` has `*` and is
  not listed. "—" = nobody below admin has the old node today.

## 1. Node table

### Player commands

| Command | Old node (`surf.essentials.` …) | New node | Kind | Groups |
|---|---|---|---|---|
| /spawn | `spawn.command` | `surf.core.command.spawn` | player | def (some servers), sup |
| | `spawn.command.world` | `surf.core.command.spawn.world` | player | sup |
| /ping | `ping.command` | `surf.core.command.ping` | player | def |
| | `ping.command.other` | `surf.core.command.ping.others` | player | sup |
| /back | `back.command` | `surf.core.command.back` | player | sup, event |
| /teleporttop (/tptop, /top), long form `/surfcore essentials top [players]` | `teleport.top.command` | `surf.core.command.top` (the long form also needs `surf.core.admin`) | player | sup, event |
| | `teleport.top.command.others` | `surf.core.command.top.others` | team | — |
| /anvil | `anvil.command` | `surf.core.command.anvil` | player | prem |
| /cartographytable | `cartographytable.command` | `surf.core.command.cartographytable` | player | prem |
| /grindstone | `grindstone.command` | `surf.core.command.grindstone` | player | prem |
| /loom | `loom.command` | `surf.core.command.loom` | player | prem |
| /smithingtable | `smithingtable.command` | `surf.core.command.smithingtable` | player | prem |
| /stonecutter | `stonecutter.command` | `surf.core.command.stonecutter` | player | prem |
| /workbench (/wb) | `workbench.command` | `surf.core.command.workbench` | player | prem (survival only, keep server context) |
| /echest | `echest.command` | `surf.core.command.echest` | player | prem |
| | `echest.command.others` | `surf.core.command.echest.others` | team | — |
| /hat | `hat.command` | `surf.core.command.hat` | player | prem |
| | `hat.command.others` | `surf.core.command.hat.others` | team | — |
| | `hat.command.bypass` (ignores "armor locked") | `surf.core.essentials.hat.bypass` | team | — |
| /trash | `trash.command` | `surf.core.command.trash` | player | prem |
| | `trash.command.others` | `surf.core.command.trash.others` | team | — |
| /rename | `rename.command` | `surf.core.command.rename` | player | prem |
| | `rename.command.bypass` (length > 32) | `surf.core.essentials.rename.bypass.length` | player | — |
| | `rename.command.minimessage` | `surf.core.essentials.rename.minimessage` | player | — |
| /sign | `sign.command` | `surf.core.command.sign` | player | prem |
| | `sign.command.bypass` (30-min cooldown) | `surf.core.essentials.sign.bypass.cooldown` | player | — |
| | `sign.command.bypass.length` | `surf.core.essentials.sign.bypass.length` | player | — |
| /suicide | `suicide.command` | `surf.core.command.suicide` | player | — |
| | `suicide.command.others` | `surf.core.command.suicide.others` | admin-ish (team node) | — |
| /list [uuids] | `list.command` | `surf.core.command.list` (players on this server) | player | — (vanilla: everyone; propose def) |
| /list <world> | `list.command.world` | `surf.core.command.list.server` (the node keeps the planned name, the argument is a world) | player | — |

### Team commands

| Command | Old node (`surf.essentials.` …) | New node | Kind | Groups |
|---|---|---|---|---|
| /gamemode (/gm) | `gameMode.command` | `surf.core.team.gamemode` | team | sup, event, dev/mod |
| | `gameMode.command.others` | `surf.core.team.gamemode.others` | team | — |
| | `gameMode.survival` | `surf.core.team.gamemode.survival` | team | sup, event |
| | `gameMode.spectator` | `surf.core.team.gamemode.spectator` | team | sup, event |
| | `gameMode.creative` | `surf.core.team.gamemode.creative` | team | dev/mod (event servers) |
| | `gameMode.adventure` | `surf.core.team.gamemode.adventure` | team | — |
| | `gameMode.*` (declared wildcard) | dropped; mapped to the four mode nodes | – | — |
| | `gameMode.command.<mode>`, `gameMode.command.*` (undeclared, checked by the switcher listener) | same mode nodes as above | team | check export |
| | `gameMode.gameModeSwitcher` | `surf.core.essentials.gamemode.switcher` | team | sup, event |
| /gamemodeoffline (/gmo) | `gameMode.command.offline` | `surf.core.team.gamemode.offline` | team | — |
| /fly | `fly.command` | `surf.core.team.fly` | team | sup, event |
| | `fly.command.others` | `surf.core.team.fly.others` | team | — |
| /god | `god.command` | `surf.core.team.god` | team | sup, event |
| | `god.command.other` | `surf.core.team.god.others` | team | — |
| /heal | `heal.command` | `surf.core.team.heal` | team | — |
| | `heal.command.others` | `surf.core.team.heal.others` | team | — |
| /speed | `speed.command` | `surf.core.team.speed` | team | sup, event |
| | `speed.command.walk` | `surf.core.team.speed.walk` | team | sup, event |
| | `speed.command.walk.others` | `surf.core.team.speed.walk.others` | team | — |
| | `speed.command.fly` | `surf.core.team.speed.fly` | team | sup, event |
| | `speed.command.fly.others` | `surf.core.team.speed.fly.others` | team | — |
| /teleport (/tp) | `teleport.command` | `surf.core.team.teleport` (merged with `/ntp`) | team | sup, event |
| | `teleport.command.others` | `surf.core.team.teleport.others` | team | sup, event |
| | `teleport.command.many` | `surf.core.team.teleport.many` | team | — |
| /teleportoffline (/tpo) | `teleport.command.offline` | `surf.core.team.teleport.offline` | team | sup, event |
| | `teleport.command.offline.others` | `surf.core.team.teleport.offline.others` | team | — |
| /teleportrandom (/tpr) | `teleport.random.command` | `surf.core.team.teleportrandom` | team | sup, event |
| | `teleport.random.bypass` (never chosen as target) | `surf.core.essentials.teleportrandom.bypass` | team | sup, event |
| /spectate | `spectate.command` | `surf.core.team.spectate` | team | — |
| | `spectate.command.others` | `surf.core.team.spectate.others` | team | — |
| /pinfo | `info.command` | `surf.core.team.info` (still a Paper command; the network-wide variant is `/surfcore network info`) | team | — |
| /clear | `clear.command` | `surf.core.team.clear` | team | — |
| | `clear.command.others` | `surf.core.team.clear.others` | team | — |
| /skin | `skinchange.command` | `surf.core.team.skin` | team | — |
| | `skinchange.command.others` | `surf.core.team.skin.others` | team | — |

A `/fly` or `/god` a player switched on **for themselves** is bound to `surf.core.team.fly` /
`surf.core.team.god`: once the node is gone, the stored `/fly` ends at the next join, respawn,
world or game mode change, and `/god` at the next join. One given by someone else
(`/fly <player>`, `/god <player>`, console) is kept without the node, as in 3.0.x, which had no
check at all. A stored `/fly` written before the check existed carries no flag and counts as
self-granted, so it ends without the node; staff have to grant it again with `/fly <player>`. The latest grant decides:
staff switching it on again for a player unbinds it, the player switching it on again binds it.
On Paper this is the PDC flag `surf-essentials:flying_self_granted` (fly) and
`surf-essentials:god` (god).

### Admin commands (own roots, vanilla overrides and cheat/debug tools)

| Command | Old node (`surf.essentials.` …) | New node | Groups |
|---|---|---|---|
| /broadcast | `broadcast.command` | `surf.core.admin.broadcast` (still a Paper command for this server; the network-wide variant is `/surfcore network broadcast`) | — |
| /changeslot → `/surfcore join maxplayers` | `changeslot.command` | `surf.core.admin.maxplayers` | — |
| /stop | `stop.command` | `surf.core.admin.stop` | — |
| | `stop.notify` | `surf.core.essentials.stop.notify` | — (propose all team groups) |
| /restart | `restart.command` | `surf.core.admin.restart` | — |
| | `restart.notify` | `surf.core.essentials.restart.notify` | — (propose all team groups) |
| /reload | `reload.command` | `surf.core.admin.reload` | — |
| /op, /deop | `op.command`, `deop.command` | `surf.core.admin.op`, `surf.core.admin.deop` | — |
| /whitelist | `whitelist.command` | `surf.core.admin.whitelist` | — |
| /defaultgamemode | `gamemode.command.default` | `surf.core.admin.defaultgamemode` | — |
| /difficulty | `difficulty.command` | `surf.core.admin.difficulty` | — |
| /gamerule | `gamerule.command` | `surf.core.admin.gamerule` | — |
| /function | `function.command` | `surf.core.admin.function` | — |
| /advancement | `advancement.command` | `surf.core.admin.advancement` | — |
| /attribute | *(none – stub without check)* | `surf.core.admin.attribute` (new) | — |
| /seed | `seed.command` | `surf.core.admin.seed` | — |
| /setworldspawn | `setworldspawn.command` | `surf.core.admin.setworldspawn` | — |
| /setidletimeout | `idletimeout.command` | `surf.core.admin.setidletimeout` | — |
| /time | `time.command` | `surf.core.admin.time` | — |
| /weather | `weather.command` | `surf.core.admin.weather` | — |
| /give | `give.command` | `surf.core.admin.give` | — |
| /enchantment (/enchant) | `enchantment.command` | `surf.core.admin.enchantment` | — |
| /experience (/xp) | `experience.command` | `surf.core.admin.experience` | — |
| /effect | `effect.command` | `surf.core.admin.effect` | — |
| /kill | `kill.command` | `surf.core.admin.kill` | — |
| | `kill.command.others` | `surf.core.admin.kill.others` | — |
| | `kill.command.many` | `surf.core.admin.kill.many` | — |
| | `kill.command.hashtag` (by entity type tag) | `surf.core.admin.kill.hashtag` | — |
| /hurt (/damage) | `hurt.command` | `surf.core.admin.hurt` | — |
| /strike | `strike.command` | `surf.core.admin.strike` | — |
| /summon | `summon.command` | `surf.core.admin.summon` | — |
| /ride | `ride.command` | `surf.core.admin.ride` | — |
| /sound | `sound.command` | `surf.core.admin.sound` | — |
| /testsound | `testsound.command` | `surf.core.admin.testsound` | — |
| /repair | `repair.command` | `surf.core.admin.repair` | — |
| | `repair.command.others` | `surf.core.admin.repair.others` | — |
| /fillstack | `fillstack.command` | `surf.core.admin.fillstack` | — |
| /itemedit | `itemedit.command` | `surf.core.admin.itemedit` | — |
| | `itemedit.command.name` / `.lore` / `.enchant` | `surf.core.admin.itemedit.name` / `.lore` / `.enchant` | — |
| /tool | `tool.command` | `surf.core.admin.tool` | — |
| | `tool.command.upgrade` / `.downgrade` | `surf.core.admin.tool.upgrade` / `.downgrade` | — |
| | `tool repair` (new: same as `/repair`; the Minestom `[player]` branch also needs `.repair.others`) | `surf.core.admin.tool` and `surf.core.admin.repair` | — |
| /makespecial | `makespecial.command` | `surf.core.admin.makespecial` | — |
| /knight | `knight.command` | `surf.core.admin.knight` | — |
| /spawner | `spawner.command` | `surf.core.admin.spawner` | — |
| /serializeitem | `serializeitem.command` | `surf.core.admin.serializeitem` | — |
| /world | `world.command` | `surf.core.admin.world` | — |
| | `world.command.list` / `.join` / `.create` / `.delete` / `.load` / `.unload` / `.lock` / `.unlock` | `surf.core.admin.world.<same action>` | — |
| | `world.bypass` (enter locked worlds by portal or any teleport) | `surf.core.essentials.world.bypass` | — |
| /sendranks | `sendranks.command` | removed (plan §3) | — |

Findings while collecting:

- The gamemode argument checks `gameMode.<mode>`, the F3+F4 switcher listener checks
  `gameMode.command.<mode>`. Supporters can `/gm spectator` but are refused at F3+F4 unless they
  also hold the undeclared node. The new tree uses **one** node per mode for both.
- `/attribute` and the `execute asServer` addition have no permission check. `asServer` runs the
  rest as console, guarded only by vanilla `/execute` (op). Proposal: `surf.core.admin.execute.asserver`.
- Nodes only admin (`*`) has today: all admin rows, most `.others`, all bypasses except
  `teleport.random.bypass`, heal, spectate, clear, skin, info, suicide, list.

## 2. Minestom

| Command(s) | Minestom | Reason / limits |
|---|---|---|
| gamemode, gm | yes | per-mode nodes; switcher via `PlayerGameModeRequestEvent` |
| gamemodeoffline, teleportoffline | no | need the Paper player data file; would need positions stored by core |
| defaultgamemode | no | no server-wide default gamemode; instance config instead |
| fly, speed (walk/fly) | yes | flying speed and movement attribute |
| god, heal | yes | god = cancel `EntityDamageEvent`; heal = health + food |
| teleport, tp | yes | players, entities, coordinates; selectors via Minestom `EntityFinder`; no dimension argument (instances instead), `facing` limited |
| teleportrandom, back | yes | back needs a core listener that records the last location |
| teleporttop | yes, limited | highest block via chunk heightmap only; no world generation |
| spawn (+world) | yes, limited | no world spawn: spawn point per instance from config |
| spectate | yes | `Player.spectate` |
| hat, trash | yes | equipment slot; trash = empty chest `Inventory`. Hat's "armor locked" check is Paper PDC |
| echest | no | no ender chest storage |
| anvil, workbench, grindstone, loom, smithingtable, stonecutter, cartographytable | no | windows open but no recipe/repair logic |
| give, clear, fillstack, repair, rename, itemedit, tool, knight, makespecial, sign | yes | item stacks and components; enchant/repair without vanilla applicability rules |
| enchantment | yes, limited | sets the component, no vanilla level/compatibility checks |
| experience | yes | level and progress |
| effect | yes | potion effects; no vanilla effect mechanics (e.g. regeneration ticks) unless implemented |
| kill, hurt, suicide | yes | `kill.hashtag` limited: entity type tags must come from the registry |
| strike | yes, limited | lightning entity is visual only, no damage/fire |
| summon, ride | yes, limited | entities without AI/NBT behaviour; passengers work |
| sound, testsound | yes | |
| time, weather | yes | per instance |
| attribute | yes | Minestom attributes |
| broadcast, list, info, maxplayers, ping | yes | network-wide through core anyway |
| skin | yes, limited | `PlayerSkin` from textures; refresh by respawn |
| stop | yes | `MinecraftServer.stopCleanly` + notify |
| restart | yes, limited | countdown + stop; the restart itself is the container's job, as on Paper |
| difficulty, gamerule, function, advancement, seed, setworldspawn, setidletimeout | no | no vanilla world mechanics / data packs / advancements |
| op, deop, reload, whitelist, execute asServer | no | no op levels, no vanilla commands; join gates replace the whitelist |
| world, spawner, serializeitem | no | Bukkit worlds, block entities, Paper item serialization |

## 3. LuckPerms mapping (`old -> new`)

Wildcards under the old prefix (e.g. `surf.essentials.*`, `surf.essentials.teleport.*`) are expanded
to the new nodes they covered, never to a `surf.core.*` wildcard. Server/world contexts are kept.

```
surf.essentials.spawn.command -> surf.core.command.spawn
surf.essentials.spawn.command.world -> surf.core.command.spawn.world
surf.essentials.ping.command -> surf.core.command.ping
surf.essentials.ping.command.other -> surf.core.command.ping.others
surf.essentials.back.command -> surf.core.command.back
surf.essentials.teleport.top.command -> surf.core.command.top
surf.essentials.teleport.top.command.others -> surf.core.command.top.others
surf.essentials.anvil.command -> surf.core.command.anvil
surf.essentials.cartographytable.command -> surf.core.command.cartographytable
surf.essentials.grindstone.command -> surf.core.command.grindstone
surf.essentials.loom.command -> surf.core.command.loom
surf.essentials.smithingtable.command -> surf.core.command.smithingtable
surf.essentials.stonecutter.command -> surf.core.command.stonecutter
surf.essentials.workbench.command -> surf.core.command.workbench
surf.essentials.echest.command -> surf.core.command.echest
surf.essentials.echest.command.others -> surf.core.command.echest.others
surf.essentials.hat.command -> surf.core.command.hat
surf.essentials.hat.command.others -> surf.core.command.hat.others
surf.essentials.hat.command.bypass -> surf.core.essentials.hat.bypass
surf.essentials.trash.command -> surf.core.command.trash
surf.essentials.trash.command.others -> surf.core.command.trash.others
surf.essentials.rename.command -> surf.core.command.rename
surf.essentials.rename.command.bypass -> surf.core.essentials.rename.bypass.length
surf.essentials.rename.command.minimessage -> surf.core.essentials.rename.minimessage
surf.essentials.sign.command -> surf.core.command.sign
surf.essentials.sign.command.bypass -> surf.core.essentials.sign.bypass.cooldown
surf.essentials.sign.command.bypass.length -> surf.core.essentials.sign.bypass.length
surf.essentials.suicide.command -> surf.core.command.suicide
surf.essentials.suicide.command.others -> surf.core.command.suicide.others
surf.essentials.list.command -> surf.core.command.list
surf.essentials.list.command.world -> surf.core.command.list.server
surf.essentials.gamemode.command -> surf.core.team.gamemode
surf.essentials.gamemode.command.others -> surf.core.team.gamemode.others
surf.essentials.gamemode.command.offline -> surf.core.team.gamemode.offline
surf.essentials.gamemode.survival -> surf.core.team.gamemode.survival
surf.essentials.gamemode.creative -> surf.core.team.gamemode.creative
surf.essentials.gamemode.adventure -> surf.core.team.gamemode.adventure
surf.essentials.gamemode.spectator -> surf.core.team.gamemode.spectator
surf.essentials.gamemode.command.survival -> surf.core.team.gamemode.survival
surf.essentials.gamemode.command.creative -> surf.core.team.gamemode.creative
surf.essentials.gamemode.command.adventure -> surf.core.team.gamemode.adventure
surf.essentials.gamemode.command.spectator -> surf.core.team.gamemode.spectator
surf.essentials.gamemode.* -> surf.core.team.gamemode, .others, .offline, .survival, .creative, .adventure, .spectator, surf.core.essentials.gamemode.switcher
surf.essentials.gamemode.command.* -> surf.core.team.gamemode.survival, .creative, .adventure, .spectator, .others, .offline
surf.essentials.gamemode.gamemodeswitcher -> surf.core.essentials.gamemode.switcher
surf.essentials.gamemode.command.default -> surf.core.admin.defaultgamemode
surf.essentials.fly.command -> surf.core.team.fly
surf.essentials.fly.command.others -> surf.core.team.fly.others
surf.essentials.god.command -> surf.core.team.god
surf.essentials.god.command.other -> surf.core.team.god.others
surf.essentials.heal.command -> surf.core.team.heal
surf.essentials.heal.command.others -> surf.core.team.heal.others
surf.essentials.speed.command -> surf.core.team.speed
surf.essentials.speed.command.walk -> surf.core.team.speed.walk
surf.essentials.speed.command.walk.others -> surf.core.team.speed.walk.others
surf.essentials.speed.command.fly -> surf.core.team.speed.fly
surf.essentials.speed.command.fly.others -> surf.core.team.speed.fly.others
surf.essentials.teleport.command -> surf.core.team.teleport
surf.essentials.teleport.command.others -> surf.core.team.teleport.others
surf.essentials.teleport.command.many -> surf.core.team.teleport.many
surf.essentials.teleport.command.offline -> surf.core.team.teleport.offline
surf.essentials.teleport.command.offline.others -> surf.core.team.teleport.offline.others
surf.essentials.teleport.random.command -> surf.core.team.teleportrandom
surf.essentials.teleport.random.bypass -> surf.core.essentials.teleportrandom.bypass
surf.essentials.spectate.command -> surf.core.team.spectate
surf.essentials.spectate.command.others -> surf.core.team.spectate.others
surf.essentials.info.command -> surf.core.team.info
surf.essentials.clear.command -> surf.core.team.clear
surf.essentials.clear.command.others -> surf.core.team.clear.others
surf.essentials.skinchange.command -> surf.core.team.skin
surf.essentials.skinchange.command.others -> surf.core.team.skin.others
surf.essentials.broadcast.command -> surf.core.admin.broadcast
surf.essentials.changeslot.command -> surf.core.admin.maxplayers
surf.essentials.stop.command -> surf.core.admin.stop
surf.essentials.stop.notify -> surf.core.essentials.stop.notify
surf.essentials.restart.command -> surf.core.admin.restart
surf.essentials.restart.notify -> surf.core.essentials.restart.notify
surf.essentials.reload.command -> surf.core.admin.reload
surf.essentials.op.command -> surf.core.admin.op
surf.essentials.deop.command -> surf.core.admin.deop
surf.essentials.whitelist.command -> surf.core.admin.whitelist
surf.essentials.difficulty.command -> surf.core.admin.difficulty
surf.essentials.gamerule.command -> surf.core.admin.gamerule
surf.essentials.function.command -> surf.core.admin.function
surf.essentials.advancement.command -> surf.core.admin.advancement
surf.essentials.seed.command -> surf.core.admin.seed
surf.essentials.setworldspawn.command -> surf.core.admin.setworldspawn
surf.essentials.idletimeout.command -> surf.core.admin.setidletimeout
surf.essentials.time.command -> surf.core.admin.time
surf.essentials.weather.command -> surf.core.admin.weather
surf.essentials.give.command -> surf.core.admin.give
surf.essentials.enchantment.command -> surf.core.admin.enchantment
surf.essentials.experience.command -> surf.core.admin.experience
surf.essentials.effect.command -> surf.core.admin.effect
surf.essentials.kill.command -> surf.core.admin.kill
surf.essentials.kill.command.others -> surf.core.admin.kill.others
surf.essentials.kill.command.many -> surf.core.admin.kill.many
surf.essentials.kill.command.hashtag -> surf.core.admin.kill.hashtag
surf.essentials.hurt.command -> surf.core.admin.hurt
surf.essentials.strike.command -> surf.core.admin.strike
surf.essentials.summon.command -> surf.core.admin.summon
surf.essentials.ride.command -> surf.core.admin.ride
surf.essentials.sound.command -> surf.core.admin.sound
surf.essentials.testsound.command -> surf.core.admin.testsound
surf.essentials.repair.command -> surf.core.admin.repair
surf.essentials.repair.command.others -> surf.core.admin.repair.others
surf.essentials.fillstack.command -> surf.core.admin.fillstack
surf.essentials.itemedit.command -> surf.core.admin.itemedit
surf.essentials.itemedit.command.name -> surf.core.admin.itemedit.name
surf.essentials.itemedit.command.lore -> surf.core.admin.itemedit.lore
surf.essentials.itemedit.command.enchant -> surf.core.admin.itemedit.enchant
surf.essentials.tool.command -> surf.core.admin.tool
surf.essentials.tool.command.upgrade -> surf.core.admin.tool.upgrade
surf.essentials.tool.command.downgrade -> surf.core.admin.tool.downgrade
surf.essentials.makespecial.command -> surf.core.admin.makespecial
surf.essentials.knight.command -> surf.core.admin.knight
surf.essentials.spawner.command -> surf.core.admin.spawner
surf.essentials.serializeitem.command -> surf.core.admin.serializeitem
surf.essentials.world.command -> surf.core.admin.world
surf.essentials.world.command.list -> surf.core.admin.world.list
surf.essentials.world.command.join -> surf.core.admin.world.join
surf.essentials.world.command.create -> surf.core.admin.world.create
surf.essentials.world.command.delete -> surf.core.admin.world.delete
surf.essentials.world.command.load -> surf.core.admin.world.load
surf.essentials.world.command.unload -> surf.core.admin.world.unload
surf.essentials.world.command.lock -> surf.core.admin.world.lock
surf.essentials.world.command.unlock -> surf.core.admin.world.unlock
surf.essentials.world.bypass -> surf.core.essentials.world.bypass
surf.essentials.sendranks.command -> (delete)
```

Old nodes are matched case-insensitively (LuckPerms stores `gameMode` as `gamemode`).
