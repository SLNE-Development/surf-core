# surf-essentials vs vanilla 26.3

Source of truth: the Brigadier tree from the 26.3 data generator
(`java -DbundlerMainClass=net.minecraft.data.Main -jar mojang_26.3.jar --reports`,
`reports/commands.json`). Paths are relative to surf-essentials'
`src/main/kotlin/dev/slne/surf/essentials/`.

## Real bugs (fixed regardless of the decision per command)

| # | Where | Bug |
|---|---|---|
| B1 | `command/minecraft/FunctionCommand.kt:23,45` | `FunctionArgument` returns `FunctionWrapper[]`, read as `FunctionWrapper` → ClassCastException on every call |
| B2 | `AdvancementCommand.kt:41,93,418,470` | "not all players" check inside the player loop → later targets never processed |
| B3 | `AdvancementCommand.kt:337,715` | one iterator shared by all players for `everything` → only the first player gets it |
| B4 | `AdvancementCommand.kt` (8 places) | already granted counts as failure → error instead of success |
| B5 | `ExperienceCommand.kt:207,256` | `set` only changes the hidden `totalExperience` → visibly nothing happens |
| B6 | `EffectCommand.kt:62-67` | default amplifier 1 (vanilla 0), particles hidden by default |
| B7 | `SpectateCommand.kt:33-55` | two-argument form reversed against vanilla `spectate <target> [<player>]` |
| B8 | `ListCommand.kt:14-33` | prints counts only, no names; `uuids` missing |
| B9 | `WeatherCommand.kt:53`, `DurationArgument.kt` | `infinite` overflows to a garbage tick value |
| B10 | `GameruleArgument.kt:15` | only `minecraft:keep_inventory` works, bare `keep_inventory` fails |
| B11 | `AdvancementCriterionArgument.kt:20` | `'$info.input'` interpolates the object, not the input |
| B12 | `GiveComamnd.kt:17,45` | leftovers of a full inventory are lost; no count bounds |
| B13 | `AttributeCommand.kt` | empty stub, never registered |

## Cross-cutting

- Player-only executors on commands vanilla allows for any source (console, command blocks,
  `execute as … run`): difficulty, gamerule query, seed, setworldspawn, summon, tp, ride, spectate,
  weather query, effect list, kill/clear self, gamemode self. Because essentials replaces the vanilla
  node, datapacks running e.g. `execute as @e run tp …` break.
- Single targets where vanilla takes several or entities (op/deop `game_profile`, spectate entity,
  effect/enchant entities).
- String arguments with custom suggestions where native parsers exist (gamemode, difficulty, sound
  source, weather, named time → timemarker, durations → `minecraft:time`).
- Precise `locationArgument` builds a `Location` with yaw/pitch 0 → tp/summon/setworldspawn likely
  reset the rotation (to be verified in game).

## Per command

No command is removed: every override keeps its own messages and additions and is fixed to match
the vanilla tree. `/sendranks` is the only removal (product decision, not parity).

| Command | Decision | What changes |
|---|---|---|
| clear, defaultgamemode, op, deop, experience/xp, function, give, seed, setidletimeout, setworldspawn, stop, sound | **fix** (not removed, own messages stay) | clear: `item_predicate` + `maxCount`; op/deop: `game_profile` lists, offline players; xp: B5, `set` min 0, `query … levels|points`; function: B1, macro arguments and `with`; give: B12, count 1..6400, drop leftovers; seed/setworldspawn/defaultgamemode: any source, `block_pos` + `<rotation>`; setidletimeout: min 0; stop: right kick cause; sound: sound keys incl. custom sounds, `vec3`, bounds, `minVolume`, stop by source/sound |
| attribute | **implement** | stub today; built after the vanilla tree |
| advancement | align | `trough` → `through`, B2–B4; keeps `query` |
| difficulty | align | literals, console query; keeps per-world set |
| enchant | align | entities, level ≥ 0, `enchant` alias follows the vanilla tree; keeps unsafe enchanting |
| gamerule | align | bare keys, typed values with vanilla bounds, console query; keeps per-world set |
| kill | align | vanilla kill semantics (`generic_kill`), `#type` as entity type/tag; keeps the cap |
| list | align | names, `uuids`; keeps per-world |
| ride | align | vanilla checks (no players, loops, dimension); keeps `ride <target>` |
| spectate | align | vanilla argument order, entity targets, console; keeps forced spectator mode |
| summon | align | console/execute, bounded amount, summonable types only, keeps rotation |
| teleport/tp | align | `<rotation>` and `facing` branches, source rotation kept, console/execute; keeps world and cap; becomes network-wide (plan §3) |
| time | align | 26.3 tree (`query time|gametime|<timeline>`, pause, resume, rate, world clocks, negative add, day = 1000); keeps the smooth skip |
| weather | align | literals + `minecraft:time`, vanilla default duration, fixed `infinite`; keeps `query` |
| whitelist | align | top-level add/remove/list/reload again, profile lists, kick on enable; keeps toggle/status/paging; becomes the `whitelist` join requirement |
| effect | align | optional seconds + `infinite`, amplifier 0..255, particles shown by default, entities; keeps `list` |
| hurt / damage | align | `damage` follows the vanilla tree (`<damage_type>`, `at`, `by … from`), entities, amount ≥ 0 |
| gamemode/gm, reload, execute `asServer` (→ `as_server`), restart | keep | reload: guards against Bukkit's plugin `/reload`; restart: becomes the `restart` join requirement |

## Own commands with weak argument types

- `GameModeOfflineCommand`, `TeleportOfflineCommand`, `SkinChangeCommand`: string name +
  blocking `getOfflinePlayer(String)` → `offlinePlayerArgument` (async, vanish-aware).
- fly, god, heal, repair, speed, top, suicide: one player → many players; hurt → many entities.
- spawner: block position instead of precise location, bounded integers (max ≥ min).
- testsound: sound key (custom sounds), pitch 0..2, volume ≥ 0. itemedit level 1..255.
  changeslot is the max-player count, not a hotbar slot → replaced by `/maxplayers` (plan §3).
- `HashTagEntityTypeArgument`: entity type or tag from the registry instead of enum names.
- `WorldCommand` create: validate the folder name (no separators, no `..`).

## Implemented (B8)

All bugs B1–B13 and every row above are done on Paper; unit tests cover the pure logic
(`runtime/paper/src/test/.../essentials`). Deviations and gaps:

- `function` with macro arguments (`<arguments>`, `with …`): CommandAPI cannot pass macro
  arguments, so these forms are dispatched to `minecraft:function` from the console wrapped in
  `execute in … positioned … rotated … [as <uuid>]`; macro errors only show in the console.
- `time`: time markers are hard-coded from the vanilla `minecraft:day` timeline (Paper exposes no
  markers at runtime); set/add/pause/rate apply to every world as before, queries read the source
  world. `time add` accepts negative values through its own parser.
- `enchant … 0` removes the enchantment (vanilla: no-op). `weather … infinite` stays an essentials
  addition. `summon` keeps the source rotation (essentials addition).
- `damage` is its own vanilla-shaped command; `hurt` (many entities) is `/hurt`, long form `/surfcore essentials hurt`.
- `world load` only accepts folder names matching `[a-zA-Z0-9_-]{1,64}`.
- CommandAPI's `CommandTree` ignores `optional = true`; every tree attaches an executor at each level
  where the command may end.
- Minestom (`runtime/minestom/.../essentials`): see docs/essentials-permissions.md §2; additionally
  fly/god/heal/top/repair/hat/trash/suicide/skin take one visible player there (surf-api's Minestom
  DSL), `/tp` is local only, give/clear/summon take bare item/entity types (no components, predicates
  or NBT), and `speed`/`skin`/`restart` long forms have a slightly different shape because a
  subcommand cannot follow an argument in surf-api's linear commands.

## Platform parity (Paper / Minestom)

The platform-neutral essentials logic lives once in core-client
(`dev.slne.surf.core.core.client.essentials.logic`, tested in `EssentialsLogicTest`); Paper,
Minestom and the proxy's maintenance countdown use it instead of their own copies.

| Concern | Shared | Notes |
| --- | --- | --- |
| Duration parser (`30s`, `5m`, `infinite`) | `parseDuration` | Case-insensitive, overflow-safe. `infinite` is `INFINITE_DURATION` (−1 s) on every platform; Minestom used `Long.MAX_VALUE` seconds, whose `toMillis()` throws. The proxy refuses `infinite` (`allowInfinite = false`): a maintenance countdown has to end. |
| Countdown text | `Duration.countdown(language)` | Negative durations read as unlimited. |
| Countdown announcements | `countdownThresholds`, `shouldAnnounceRestart` | `/restart` on Paper and Minestom reads `essentials/restart` (`RestartConfig`, now registered by both); the proxy's maintenance countdown uses the defaults. |
| Experience curve, stack splitting, `/clear` budget, top block, named time, signed ticks, sign lore wrapping, tool tier chains, cooldowns | `ExperienceMath`, `splitIntoStacks`, ... | Used by Minestom; Paper still uses Bukkit's experience API and its own tool table and `WordUtils.wrap` (see below). |

Still platform-specific, deliberately or not yet merged:

- `/speed` conversion (`speedToMinestom`): Minestom's attribute scale differs from Bukkit's.
- Paper's `/tool` upgrade table (a `when` over materials) and the Minestom chain list are two
  forms of the same mapping; they were not merged without a test that proves both equal.
- Sign lore wrapping: Paper `WordUtils.wrap`, Minestom `wrapWords`.
- The restart join block (`joinBlockSeconds`) is applied on Paper only (ESS-13).
