# Deployment checklist: switching the network to surf-player

The switch replaces 14 separate plugins and their microservices at once. The whole network goes
offline for it; old and new versions cannot talk to each other.

## Before the switch

- [ ] Note the `SURF_DATABASE_SCHEMA` of every old microservice (chat, clan, friends, shrieker,
      settings, playtime). The surf-player microservice needs the same values, see below.
- [ ] Back up the database.

## Plugins

- [ ] Remove the old jars on every server: `surf-chat-*`, `surf-clan-*`, `surf-friends-*`,
      `surf-shrieker-*`, `surf-tab-*`, `surf-nametag-*`, `surf-content-creator-*`,
      `surf-settings-*`, `surf-profile-*`, `surf-vanish-*`, `surf-playtime-*`, `surf-queue-*`,
      `surf-minimap-companion-*` and the old `surf-social-*`.
- [ ] Remove surf-core 2.x (`surf-core-paper-2.*`, `surf-core-velocity-2.*`,
      `surf-core-minestom-2.*`) and any `surf-player-*` jar: surf-core 3.0 contains both.
- [ ] Install `surf-core-paper` (Paper), `surf-core-minestom` (Minestom),
      `surf-core-velocity` (Velocity), each 3.0.0.
- [ ] Install **MiniPlaceholders** on every Paper server. `surf-player-paper` requires it (surf-chat
      only used it if present); without it the plugin does not load.
- [ ] Install `surf-player-placeholder-expansion` on **Velocity** (MiniPlaceholders expansions
      folder); it requires `surf-player-velocity`.
- [ ] Move existing config files from the old plugin folders into the feature subfolders of the new
      plugin folder, e.g. `plugins/surf-chat-paper/config.yml` →
      `plugins/surf-player-paper/chat/config.yml`. Subfolders: `chat`, `clan`, `friends`, `tab`,
      `nametag`, `contentcreator`, `vanish`, `playtime`, `queue`, `minimap`, `settings`,
      `connection`. The shared RabbitMQ client config lives in the plugin root folder.

## Microservice

- [ ] Stop and remove the old microservices (chat, clan, friends, shrieker, settings, playtime,
      social, **surf-core's own microservice** and `surf-player-microservice`).
- [ ] Deploy one `surf-core-microservice` (image `ghcr.io/slne-development/surf-core-microservice`)
      with one set of `SURF_DATABASE_*` and `SURF_RABBITMQ_*` variables (same database as before).
      It also hosts surf-core's player registry and histories, so surf-core's microservice is not
      deployed any more.
- [ ] Set `SURF_CORE_SCHEMA_CORE`, `_CHAT`, `_CLAN`, `_FRIENDS`, `_SHRIEKER`, `_SETTINGS`,
      `_PLAYTIME` to the old `SURF_DATABASE_SCHEMA` values if they differ from the defaults
      (`surf-core` for surf-core's tables `surf_players` and `surf_player_*_history`;
      `surf-chat`, `surf-clan`, …). Otherwise the features start on empty
      schemas. These were `SURF_PLAYER_SCHEMA_*` before; the old names are not read any more.
- [ ] Optional: friend request cooldowns via `SURF_CORE_FRIEND_REQUEST_DECLINE_COOLDOWN` (24h),
      `_WITHDRAW_COOLDOWN` (30m), `_COOLDOWN_ESCALATION_WINDOW` (30d), `_MAX_COOLDOWN` (7d)
      (formerly `SURF_PLAYER_FRIEND_REQUEST_*`).
- [ ] Configure the Discord bot token in `config/social.properties` of the microservice.

## Configuration in the database (surf-core 3.0, config store)

Feature configs no longer live in YAML files on every server but in the table
`"surf-core".config_entries` of the microservice (see [config-store.md](config-store.md)). Only
`config.yml` (server name/category/uuid, `standalone`), the RabbitMQ/Redis/database connection and
the launcher config stay files.

- [ ] Optional: `SURF_CORE_SCHEMA_CORE` on the microservice if surf-core's schema is not
      `surf-core`. The table is created on the first start.
- [ ] Start the **microservice first**, then the servers. On its first start every server:
      - seeds the defaults of its features into the store (`updated_by = default`);
      - migrates its old feature YAML files (`plugins/surf-core-*/<feature>/*.yml`): values that
        differ from the defaults go to the **global** scope while nobody edited that key globally
        yet (so the first server to start defines the network value), otherwise to
        `server:<its name>` if they differ from the global value. The file is renamed to
        `*.migrated`; the log says `Migrated <feature>: global [...], server [...]`;
      - imports phase A's `features.yml` as `server:<name>` switches (renamed to
        `features.yml.imported`).
      Start one representative server per category first if the categories used different values.
- [ ] Check the result: `/surfcore config get <feature>` lists every entry and its scope. Fold
      server overrides that should be network-wide into the global scope with
      `/surfcore config export|import <feature>` (`--server`, `--category`) or `set`/`reset`.
- [ ] Feature switches: switch off what a server never had (`/surfcore config set features
      whitelist true --server lobby01`, `… features tab false --category event`); takes effect on
      the next restart. whitelist and deathmessages are off by default.
- [ ] Move secrets to environment variables (they are no longer read from config files and are
      never stored in the database):
      - Paper/Minestom (content creator): `SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_ID`,
        `SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_SECRET`
      - Velocity (connection, `/link`): `SURF_CORE_CONNECTION_MINECRAFT_AUTH_TOKEN`
      - Paper/Minestom (chat AI moderation): `SURF_CORE_CHAT_OPENAI_API_KEY`
      - The Discord bot token stays in the microservice's `config/social.properties` for now.
      Migrated `*.migrated` files may still contain the old secrets in plain text: delete them.
- [ ] Every server keeps the last loaded entries in `plugins/surf-core-*/cache/config.json` and
      starts from it when the microservice is unreachable; nothing to back up, but do not copy one
      server's cache to another.
- [ ] After a successful start the `*.migrated` / `features.yml.imported` files can be deleted.

## Error reporting (GlitchTip)

- [ ] Create a GlitchTip project for surf-core and set its DSN as `SURF_CORE_SENTRY_DSN` on every
      Paper, Velocity and Minestom server and on the microservice (see
      [error-reporting.md](error-reporting.md)). Without it errors are only logged.
- [ ] Optional: `SURF_CORE_SENTRY_ENVIRONMENT` (default `production`), `SURF_CORE_SERVER_NAME` on
      the microservice (default: the container's host name).
- [ ] Make sure the servers can reach GlitchTip; events of an outage wait in
      `plugins/surf-core-*/sentry-cache/` and are sent once it is reachable.

## Monitoring (Loki, Prometheus, Grafana)

See [monitoring.md](monitoring.md).

- [ ] Deploy the monitoring stack: `infra/monitoring`, `.env` from `.env.example` with every value
      filled in, `docker compose up -d`.
- [ ] Set a strong `GRAFANA_ADMIN_PASSWORD` (and `GRAFANA_ADMIN_USER`); Grafana behind a reverse
      proxy with TLS on `GRAFANA_PUBLIC_URL`.
- [ ] Create a Discord channel webhook for alerts and set it as `ALERTMANAGER_DISCORD_WEBHOOK_URL`.
- [ ] Generate one `SURF_CORE_METRICS_TOKEN` (`openssl rand -hex 32`) and set it in the stack's
      `.env` and on every Paper, Velocity, Minestom server and the microservice. Without a token
      the metrics endpoint does not start.
- [ ] Set on every process: `SURF_CORE_LOKI_URL`, `SURF_CORE_METRICS_PORT` (a free port / extra
      Pterodactyl allocation), `SURF_CORE_NETWORK` (default `surf`), and
      `SURF_CORE_METRICS_ADDRESS` wherever Prometheus reaches the server under another address
      than its own IP (NAT, Pterodactyl). On the microservice optionally `SURF_CORE_SERVER_NAME`.
- [ ] Set `SURF_CORE_MICROSERVICE_METRICS_TARGET` in the stack's `.env` to the microservice's
      metrics `host:port`.
- [ ] Metrics ports reachable from the Prometheus host only (firewall); never public.
- [ ] Loki: if the game servers push from other hosts, put it behind a reverse proxy with TLS and
      basic auth (`SURF_CORE_LOKI_USER` / `SURF_CORE_LOKI_PASSWORD` on the servers) or restrict
      `LOKI_PUBLISH` with a firewall to the game servers. Never expose Loki's query API.
- [ ] Check: Prometheus → Status → Targets lists every server under `surf-core` as up; the
      "Network" dashboard shows players; "Logs and errors" shows lines of every server.
- [ ] Optional: switch monitoring off on single servers
      (`/surfcore config set features monitoring false --server <s>`).

## Redis and RabbitMQ

- [ ] Flush Redis (`FLUSHALL`). Every key was renamed to `surf-core:<feature>:<name>`, including
      surf-core's own (`surf-core:surf-players` → `surf-core:player:players`,
      `surf-core:surf-servers` → `surf-core:server:servers`, `surf-core:surf-server-proxies` →
      `surf-core:server:proxies`, `surf-core:authentification` → `surf-core:player:authentication`,
      `surf-core:last-server` → `surf-core:player:last-server`, `surf-core:transferring-uuids` →
      `surf-core:transfer:transferring-uuids`); old keys are never read again. Every server opens
      one Redis connection named `surf-core` (before: `surf-core` and `surf-player`).
- [ ] Delete the old RabbitMQ queues of the separate microservices (`surf-chat`, `surf-clan`,
      `surf-friends`, `surf-shrieker`, `surf-settings`, `surf-playtime`, old `surf-social`,
      `surf-player`) and **purge** the `surf-core` queue (it keeps its name, but now carries RPC
      calls of every feature instead of surf-core's old packets). The only queue is `surf-core`.

## Standalone servers (no proxy)

- [ ] A Paper server without a Velocity proxy in front (e.g. a build server) sets
      `standalone: true` in `plugins/surf-core-paper/config.yml`. It then registers joining
      players itself; server switches, transfers, `/send`, `/hub` and queue transfers answer
      with a message instead. Every other server keeps `standalone: false` (the default): a
      standalone server behind a proxy would register players a second time.

## Permissions (LuckPerms)

- [ ] Update every group with the mapping in [command-migration.md](command-migration.md).
- [ ] Grant `surf.player.command.*` to the default group (player commands are not op-free
      otherwise).
- [ ] Team ranks: `surf.player.team.*` plus the bypasses they had before
      (`surf.player.chat.ignore.exempt`, `surf.player.vanish.bypass`,
      `surf.player.friends.cooldown.bypass`, …).
- [ ] Admin ranks: `surf.player.admin.*`.

## Database clean-up (after the switch works)

- [ ] Drop `"surf-core".surf_player_errros` (the old error codes; codes are GlitchTip event ids
      now and nothing writes or reads that table any more):
      `DROP TABLE "surf-core".surf_player_errros;`

- [ ] Drop the column that clan invites no longer use (the `clan:invites` setting decides now),
      **but only after the surf-player microservice has started at least once against this
      database.** On startup it copies every stored opt-out (`accepts_clan_invites = false`) into
      the setting `clan:invites = false`, for players who have no value for that setting yet. Check
      its log for `Migrated <n> clan invite opt-outs to the setting clan:invites` before dropping;
      dropping the column earlier loses those opt-outs. Then:
      `ALTER TABLE "surf-clan".clan_players DROP COLUMN accepts_clan_invites;`
      (use the real clan schema if it is not `surf-clan`). Once the column is gone the migration
      logs that it was skipped and does nothing.
- [ ] Delete the removed scoreboard setting. Every server knows every setting stored in the
      database (plugins may create settings on other servers), so until this row is deleted it
      still shows up in `/settings` and `/surfplayer settings list`:
      `DELETE FROM "surf-settings".settings_settings WHERE name = 'scoreboard:show-scoreboard';`
      (delete its `settings_entries` rows first if the foreign key refuses).
- [ ] Nothing to do for `nametag:show-nametags`, but be aware: the setting now works. It existed
      before but surf-nametag never read it, so players who switched it off back then will see no
      nametags of other players after the switch. The stored values are kept on purpose; players
      can switch it back on in `/settings`.

## Other plugins

- [ ] Update the plugins that used the old APIs to `dev.slne.surf.player:surf-player-api`:
      civilization, surf-minimap-companion's users, surf-lobby, surf-stats, surf-sharding,
      surf-event, surf-minestom-lobby (download list), surf-deathmessages and surf-lobby read
      settings through the new settings API. Every removed or renamed API member and its
      replacement is listed in
      [command-migration.md, "API changes for dependent plugins"](command-migration.md#api-changes-for-dependent-plugins).
