# Enforceable VoxelMap options

Every option below is set under `voxelmap.options` in the config, keyed by VoxelMap's own name, for example
`/surfcore config set minimap voxelmap.options.cavesAllowed false`. Enforced options apply as on a server with
VoxelMap's server part installed. Options left out keep VoxelMap's default, which allows everything.

The options live in the config store ([../config-store.md](../config-store.md)), feature `minimap`, not in files on
the server: the former `minimap/*.yml` files were migrated once and renamed to `*.migrated`; a new file there is never
read. Set an option with `/surfcore config set minimap <path> <value>`, for one server with `--server <name>` at the
end (or `--category <name>`). The change reaches every server at runtime and every player is synced again;
`/surfcore minimap reload` is only needed after the database was edited without publishing a change.

Ported from the surf-minimap-companion documentation. Taken from VoxelMap Updated 1.16.13 for Minecraft 26.3.

surf-core sends every option on every sync, with VoxelMap's default for the ones left out, so a player coming from
another server through the proxy does not keep that server's restrictions. While `disable-maps` in
`config.disable-maps` is on, every `true`/`false` option is sent as `false`.

`serverIdentity` and `worldName` are set by surf-core and cannot be set here: `serverIdentity` would move the
player's map data on their computer, and the world name comes from the world ID surf-core sends for each world.
Options VoxelMap does not know are skipped with a warning, since VoxelMap ignores them.

| Option | Accepted values | VoxelMap default | Effect |
| --- | --- | --- | --- |
| `radarAllowed` | `true`, `false` | `true` | Radar; `false` empties it completely |
| `radarMobsAllowed` | `true`, `false` | `true` | Mobs, hostile and neutral, on the radar |
| `radarPlayersAllowed` | `true`, `false` | `true` | Players on the radar |
| `cavesAllowed` | `true`, `false` | `true` | Cave mode of the minimap |
| `minimapAllowed` | `true`, `false` | `true` | Minimap; `false` neither renders nor shows it |
| `worldmapAllowed` | `true`, `false` | `true` | World map; `false` records no new chunks and draws nothing. The screen still opens and says "The Worldmap is disabled on this server." |
| `waypointsAllowed` | `true`, `false` | `true` | Waypoints; `false` hides them everywhere and locks the waypoint menu |
| `deathWaypointAllowed` | `true`, `false` | `true` | Death waypoint; `false` creates none on death, existing ones stay as normal waypoints |
| `teleportCommand` | text | the client's own `tp %p %x %y %z` | Command for teleporting from the world map, the waypoint list and `ztp`, with the placeholders `%p` (player), `%x`, `%y` and `%z`. A leading `/` is removed, since VoxelMap sends the command without one. VoxelMap has no switch that forbids teleporting |
