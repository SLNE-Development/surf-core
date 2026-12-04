# Map features by mod

Which option turns a map feature off in each supported mod, for the versions the option lists name:
[xaero-options.md](xaero-options.md), [journeymap-options.md](journeymap-options.md) and
[voxelmap-options.md](voxelmap-options.md). A dash means the mod has no option for it that surf-core can enforce.

The options live in the config store, feature `minimap`, in four sections named after the former files: `config`
(every map mod), `xaero`, `journeymap` and `voxelmap`. A cell such as `minimap.display_minimap: false` in the Xaero
column is set with `/surfcore config set minimap xaero.minimap.display_minimap false`; JourneyMap and VoxelMap
options go under `journeymap.options.` and `voxelmap.options.`, the entries of `config` under `config.` (for example
`config.global-settings.radar false`). Add `--server <name>` for a single server. Edits reach every server at
runtime; the former `minimap/*.yml` files are not read any more. Ported from the surf-minimap-companion
documentation.

The `global-settings` column names the entry in `config.global-settings` that switches the feature in every mod at once. An entry
set to `true` or `false` overrides the mod sections; `per-mod`, the default, leaves the feature to them.

## In all three mods

| Feature | `global-settings` | Xaero (`xaero`) | JourneyMap (`journeymap.options`) | VoxelMap (`voxelmap.options`) |
| --- | --- | --- | --- | --- |
| Every map off, for events | - | `config.disable-maps` | `config.disable-maps` | `config.disable-maps` |
| Minimap | `minimap` | `minimap.display_minimap: false` | `minimapEnabled: false` | `minimapAllowed: false` |
| Cave mode | `cave-mode` | `minimap.minimap_cave_mode_allowed: false` and `world-map.cave_mode_allowed: false`; or limited to dimensions with the `…_allowed_dimensions` lists | `caveMapping: NONE` | `cavesAllowed: false` |
| Radar | `radar` | `minimap.display_radar: false` | `radarEnabled: NONE` | `radarAllowed: false` |
| Waypoints | `waypoints` | only hidden: `minimap.waypoints_in_world: false`, `minimap.waypoints_on_minimap: false` and `world-map.waypoints: false`; players can still create them | `allowWaypoints: false` | `waypointsAllowed: false` |
| Death waypoints | `death-waypoints` | `minimap.deathpoints: false` | `allowDeathPoints: false`, which also deletes the existing ones | `deathWaypointAllowed: false`; existing ones stay as normal waypoints |

## In two of them

| Feature | `global-settings` | Xaero (`xaero`) | JourneyMap (`journeymap.options`) | VoxelMap (`voxelmap.options`) |
| --- | --- | --- | --- | --- |
| Teleporting from the map | `teleport` | `world-map.map_teleport_allowed: false` | `teleport: NONE` | - (only `teleportCommand`, which sets the command) |
| Players on the radar | `radar-players` | - | `playerRadarEnabled: false` | `radarPlayersAllowed: false` |
| Mobs on the radar | `radar-mobs` (in JourneyMap also animals and villagers) | - | `mobRadarEnabled: false` (animals and villagers have their own options) | `radarMobsAllowed: false` (hostile and neutral mobs) |
| Coordinates | `coordinates` | `world-map.display_coordinates: false` (cursor on the world map), `minimap.hide_waypoint_coordinates: true` | `hideCoordinates: true` | - |
| Players tracked by the server | - | `config.tracker` | `config.tracker` | - |

## In one of them

| Feature | Mod | Option |
| --- | --- | --- |
| World map alone | VoxelMap | `worldmapAllowed: false` |
| Surface, topographic and biome maps | JourneyMap | `surfaceMapping`, `topoMapping`, `biomeMapping` |
| Render distance | JourneyMap | `surfaceRenderRange`, `caveRenderRange` |
| Radar range and entity counts | JourneyMap | `radarLateralDistance`, `radarVerticalDistance`, `max…Data` |
| Global waypoints only | JourneyMap | `globalWaypointsOnly` |

Xaero's entity radar categories, which would hold the players and mobs on its radar, cannot be enforced by
surf-core.

## Level IDs

Each world gets a level ID the map mods keep its maps apart by: a hash of `config.server-id` and the world's UUID
(Paper) or its dimension name (Minestom), unless `config.world-ids` fixes one. Behind the proxy every server has the
same address, so the level ID is all that separates them. Minestom instances have no world UUID: give every Minestom
server its own `config.server-id` (`/surfcore config set minimap config.server-id <id> --server <name>`), otherwise
servers and instances with the same dimension share their maps. Several instances with the same dimension on one
Minestom server still share one level ID. Changing `server-id` or the hash moves players' existing maps.
