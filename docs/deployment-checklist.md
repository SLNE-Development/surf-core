# Deployment checklist: switching the network to surf-core 3.0

This is the single runbook for the cutover. surf-core 3.0 replaces, in one step:

- surf-core 2.x (plugins and its own microservice),
- surf-player (the former surf-social: chat, clan, friends, shrieker, tab, nametag, content creator,
  settings, profile, vanish, playtime, queue, minimap companion, connection) and its microservice,
- surf-essentials, surf-maintenance, surf-premium, surf-commandcontrol, surf-whitelist
  (surf-freebuild-whitelist), surf-bitmap-provider and surf-deathmessages,
- surf-transaction (plugins and its own microservice; feature `transaction`).

If the network still runs the 14 separate plugins that surf-player replaced (surf-chat, surf-clan,
…), the steps for them are included below; they are marked *(pre-surf-player networks)*.

The whole network goes offline for it; old and new versions cannot talk to each other (Redis and
RabbitMQ messages are identified by class name and every package changed). Every server runs
either old or new, never both.

Follow the sections in order. Everything that changes behaviour after the switch is in
[command-migration.md, "Behaviour changes"](command-migration.md#behaviour-changes).

## 1. Before the switch (network still online)

- [ ] Note the `SURF_DATABASE_SCHEMA` of every old microservice (surf-core, chat, clan, friends,
      shrieker, settings, playtime) and the schema of surf-deathmessages' own database connection
      (`plugins/surf-death-messages/…` database config). The new microservice needs the same
      values, see §4.
- [ ] Note the `SURF_DATABASE_SCHEMA` of the old **surf-transaction microservice** (usually
      `surf-transaction`; surf-web reads the same schema). It becomes `SURF_CORE_SCHEMA_TRANSACTION`, §4.
- [ ] Write down every Tebex package command that runs `transaction admin deposit …`: they change
      to `surfcore transaction deposit …` (§12).
- [ ] Note the old `surf-player-microservice` environment (`SURF_PLAYER_SCHEMA_*`,
      `SURF_PLAYER_FRIEND_REQUEST_*`): the variables are renamed, see §4.
- [ ] Collect every secret that currently sits in a config file, they move to environment
      variables (§4, §6): Twitch client id/secret (content creator), Minecraft auth token
      (connection, `/link`), OpenAI API key (chat AI moderation). The Discord bot token stays in
      the microservice's `config/social.properties`.
- [ ] Create a GlitchTip project for surf-core and copy its DSN (§6).
- [ ] Prepare the LuckPerms migration (§9): the migration script is kept outside this repository;
      run it in dry-run mode against a copy of the LuckPerms data and review the diff with
      [command-migration.md](command-migration.md) and
      [essentials-permissions.md](essentials-permissions.md).
- [ ] Download the release artifacts of the same version: `surf-core-paper-*-all.jar`,
      `surf-core-velocity-*-all.jar`, `surf-core-minestom-*-all.jar`,
      `surf-core-placeholder-expansion-*-all.jar`, `surf-core-launcher-server-*-all.jar` (if the
      launcher is used, on Paper, Velocity or Minestom; see [launcher.md](launcher.md)) and the
      image `ghcr.io/slne-development/surf-core-microservice:<version>`.
- [ ] Announce the downtime; enable maintenance on the old network if wanted.

## 2. Shut down and back up

- [ ] Stop every Paper, Minestom and Velocity server, then the old microservices.
- [ ] Back up the database (all schemas: `surf-core`, `surf-chat`, `surf-clan`, `surf-friends`,
      `surf-shrieker`, `surf-settings`, `surf-playtime`, the deathmessages schema,
      `surf-transaction` and `public`).
- [ ] Back up the LuckPerms data (`/lp export` or a database dump).
- [ ] Back up the `plugins/` folders of every server (old configs are migrated from them, §7).
- [ ] Note the current maintenance state if the network was in maintenance: it lives in Redis
      (`maintenance:global`, `maintenance:servers`) and is wiped by the flush in §3. surf-core's
      proxies seed Redis from their own `plugins/surf-core-velocity/maintenance/config.yml`, which
      only exists after the first shutdown of the new version, so set the state again in §8
      (see [join-requirements.md](join-requirements.md)).

## 3. Redis and RabbitMQ

- [ ] Flush Redis (`FLUSHALL`). Every key was renamed to `surf-core:<feature>:<name>`, including
      surf-core's own (`surf-core:surf-players` → `surf-core:player:players`,
      `surf-core:surf-servers` → `surf-core:server:servers`, `surf-core:surf-server-proxies` →
      `surf-core:server:proxies`, `surf-core:authentification` → `surf-core:player:authentication`,
      `surf-core:last-server` → `surf-core:player:last-server`, `surf-core:transferring-uuids` →
      `surf-core:transfer:transferring-uuids`) and surf-player's (`surf-player:*`); old keys are
      never read again. Every process opens one Redis connection named `surf-core` (before:
      `surf-core` and `surf-player`, plus own connections of maintenance and whitelist).
      LuckPerms' messaging also runs on Redis: flushing only drops in-flight messages.
- [ ] Delete the old RabbitMQ queue **`surf-player`** and the queues of the separate microservices
      *(pre-surf-player networks)*: `surf-chat`, `surf-clan`, `surf-friends`, `surf-shrieker`,
      `surf-settings`, `surf-playtime`, old `surf-social`.
- [ ] **Purge** the `surf-core` queue (it keeps its name, but now carries the RPC calls of every
      feature instead of surf-core 2.x's packets). Afterwards the only queue is `surf-core`.
- [ ] **Lock Redis down.** Whoever can publish on Redis can send requests to every server, and
      Redis holds the IP addresses of every online player (`surf-core:player:players`). Remote
      console commands and shutdowns are signed (`SURF_CORE_REMOTE_COMMAND_SECRET`, §6), but
      everything else on Redis is not. Infrastructure, outside this repository:
  - Require a password on every Redis (`requirepass` or ACL users); the surf-redis config of
    every process must carry it. Redis must not be reachable from outside the server network.
  - Use ACL users: the servers and the microservice get full access; a web interface that edits
    config or translations only needs `PUBLISH` on `surf-core:changes` (and read access to what
    it shows), e.g. `ACL SETUSER web on >… resetchannels &surf-core:changes +publish`. It must
    never get the server user.
  - Enable TLS between the processes and Redis where the traffic leaves a single host.
    surf-redis' `RedisConfig` has no TLS option yet (needs a surf-redis change); until then, keep
    Redis on a private network or behind a TLS tunnel.

- [ ] **Network and credentials.** RabbitMQ, Redis and PostgreSQL connections are not encrypted
      (the surf libraries have no TLS option) and the microservice trusts every RPC caller
      ([protocol.md](protocol.md)). They carry IP addresses, private messages, chat logs and
      account balances, so:
      - give RabbitMQ, Redis and PostgreSQL their own users with strong passwords; never the
        library defaults (`guest`/`guest` for RabbitMQ, `root`/`1234` for the database) and
        never a password-less Redis;
      - reach the three only over the private network (WARP/WireGuard); none of their ports
        may be reachable from the internet;
      - only surf-core processes and admins get the RabbitMQ credentials: whoever has them can
        call every RPC (transactions, IP history, deletions).

## 4. Microservice

- [ ] Stop and remove the old microservices: **surf-core 2.x's own microservice**,
      `surf-player-microservice` *(and, pre-surf-player: chat, clan, friends, shrieker, settings,
      playtime, social)* and the **surf-transaction microservice**.
- [ ] Deploy one `surf-core-microservice` (image `ghcr.io/slne-development/surf-core-microservice`).
      It hosts surf-core's player registry and histories, every feature's RPC services, the config
      store, the translations, the commandcontrol groups and the deathmessages storage.
      Environment:
      - `SURF_DATABASE_*` (same database as before; `SURF_DATABASE_SCHEMA` is the schema of the
        connection itself, usually `public`, where the website's `public.account` lives),
      - `SURF_RABBITMQ_*`,
      - **`SURF_REDIS_*` (new for the microservice)**: it publishes the change bus
        `surf-core:changes` ([change-events.md](change-events.md)), so it needs the same Redis as
        the servers.
- [ ] Schema overrides: set `SURF_CORE_SCHEMA_CORE`, `_CHAT`, `_CLAN`, `_FRIENDS`, `_SHRIEKER`,
      `_SETTINGS`, `_PLAYTIME`, `_DEATHMESSAGES`, `_TRANSACTION` to the old values noted in §1 if
      they differ from the defaults (`surf-core` for surf-core's tables `surf_players`,
      `surf_player_*_history`, `config_entries`, `translations`, `command_control_groups`;
      `surf-chat`, `surf-clan`, `surf-friends`, `surf-shrieker`, `surf-settings`, `surf-playtime`,
      `surf-death-messages`, `surf-transaction` for `accounts`, `account_members`, `currencies`,
      `transactions`, `transaction_data`).
      Otherwise the features start on empty schemas. Names must be lowercase without `.` or `"`.
      These were `SURF_PLAYER_SCHEMA_*` before; the old names are not read any more.
- [ ] Optional: friend request cooldowns via `SURF_CORE_FRIEND_REQUEST_DECLINE_COOLDOWN` (24h),
      `_WITHDRAW_COOLDOWN` (30m), `_COOLDOWN_ESCALATION_WINDOW` (30d), `_MAX_COOLDOWN` (7d)
      (formerly `SURF_PLAYER_FRIEND_REQUEST_*`).
- [ ] Optional: `SURF_CORE_DEATH_RETENTION` (e.g. `90d`) deletes recorded deaths older than that
      on start and every 6 hours; unset keeps every death. On start the microservice adds the
      `server` column and the search indexes to `death_deaths` (idempotent). Deaths recorded before
      have no server: a Paper server shows them as its own when their world exists there.
- [ ] Optional: `SURF_CORE_PLAYTIME_ZONE` (default `Europe/Berlin`), the time zone in which the
      microservice decides the day of a login for the login streaks. Set it to the zone the game
      servers run in: the login days of stored sessions come from their start times, which the
      servers record in their local time.
- [ ] Error reporting: `SURF_CORE_SENTRY_DSN`, optional `SURF_CORE_SENTRY_ENVIRONMENT`
      (default `production`) and `SURF_CORE_SERVER_NAME` (default: `microservice`), see §6.
- [ ] Configure the Discord bot token in `config/social.properties` of the microservice.
- [ ] Size the database pool for the RPC load. The microservice handles up to
      `SURF_RABBITMQ_SERVER_PREFETCH_COUNT` (default **128**) RPC calls at once, but the
      surf-database-r2dbc pool defaults to **10** connections with a 10 s acquire timeout
      (`SURF_DATABASE_POOL_MAX_ACQUIRE_TIME_MILLIS`); a call that waits longer fails. Since one
      microservice now serves every feature, set `SURF_DATABASE_POOL_MAX_SIZE` to about 30-40 and
      `SURF_RABBITMQ_SERVER_PREFETCH_COUNT` to the same order (e.g. 40), and keep
      `max_connections` of PostgreSQL above the sum of all pools on that database. Watch the
      pool metrics ([monitoring.md](monitoring.md)) after the switch.
- [ ] Start the microservice **before any server** and wait for it to be ready. On its first start
      it creates the new tables (`config_entries`, `translations`, `command_control_groups`, the
      deathmessages table in its schema), seeds the default translations (de, en) and the default
      commandcontrol groups, and copies the clan invite opt-outs (§11). Check its log for errors
      before continuing.
- [ ] Playtime schema migrations (`docs/schema-migrations.md`): version 1 creates
      `playtime_payouts`; version 2 builds an index on `playtime_sessions (end_time)`, which blocks
      writes to that table while it builds, so run it with the network stopped. Payout marks start
      at the last interval boundary each player already passed on a server (first join after the
      deploy), so nothing is paid retroactively. The same holds for a payout kind
      (`paycheck`, `eventCoinPayout`) enabled in the config store while players are online: it
      applies at once, and each online player gets their mark at the boundary they already passed
      and is paid from the next one on, without rejoining. For this every join loads the
      player's stored playtime on the server, also while all payout kinds are off.

## 5. Plugins

On **every** server and proxy:

- [ ] Remove the old jars:
      - surf-core 2.x: `surf-core-paper-2.*`, `surf-core-velocity-2.*`, `surf-core-minestom-2.*`
        (and an old `surf-core-launcher*` if the launcher is used),
      - surf-player: every `surf-player-*` jar (`surf-player-paper`, `-velocity`, `-minestom`,
        `surf-player-placeholder-expansion`),
      - the seven plugins: `surf-essentials-*`, `surf-maintenance-velocity-*`,
        `surf-premium-velocity-*`, `surf-commandcontrol-*` (paper and velocity),
        `surf-freebuild-whitelist-*`, `surf-bitmap-provider-*` (paper, velocity, minestom and the
        placeholders expansion), `surf-death-messages-*`,
      - surf-transaction: `surf-transaction-paper-*`, `-velocity-*`, `-minestom-*` (the Minestom
        Pterodactyl egg downloads it, see surf-minestom-lobby),
      - *(pre-surf-player)* `surf-chat-*`, `surf-clan-*`, `surf-friends-*`, `surf-shrieker-*`,
        `surf-tab-*`, `surf-nametag-*`, `surf-content-creator-*`, `surf-settings-*`,
        `surf-profile-*`, `surf-vanish-*`, `surf-playtime-*`, `surf-queue-*`,
        `surf-minimap-companion-*` and the old `surf-social-*`.
- [ ] Install `surf-core-paper` (Paper), `surf-core-minestom` (Minestom), `surf-core-velocity`
      (Velocity), all of the same 3.x version.
- [ ] Install **MiniPlaceholders** on every Paper server. `surf-core-paper` requires it (surf-chat
      only used it if present); without it the plugin does not load.
- [ ] Install `surf-core-placeholder-expansion` on **Velocity** (MiniPlaceholders expansions
      folder); it requires `surf-core-velocity` and replaces the bitmap placeholders expansion.
- [ ] `bukkit.yml`: worlds created by essentials' void generator name the old plugin as
      generator (`worlds.<world>.generator: surf-essentials:VoidWorldGenerator` or similar).
      Change the plugin part to **`surf-core-paper`**
      (`generator: surf-core-paper:VoidWorldGenerator`); otherwise Paper cannot find the generator
      for those worlds. Worlds created after the switch get the new name automatically.
- [ ] Nothing to do for the essentials data stored on players, items and worlds (`/fly` state,
      special items, `/sign` signatures, world locks): essentials keeps the namespace of the old
      plugin (`surf-essentials:flying`, `:special`, `:special_announced`, `:special_date`,
      `:world_access`, `:signed_by`, `:signed_text`, `:signed_at`). Data that surf-core 3.0.x
      wrote under `surf-core-paper:*` is still read and moved once to `surf-essentials:*`: worlds
      when they load, players and their inventory/ender chest on join, other items when
      essentials edits them. For fly, special items and world locks a `surf-core-paper` value
      wins (it is newer); for signatures a `surf-essentials` one wins.
- [ ] Move the old config files into the feature subfolders of the new plugin folder so the
      one-time migration of §7 finds them: `plugins/surf-player-<platform>/<feature>/` →
      `plugins/surf-core-<platform>/<feature>/` *(pre-surf-player: from the old plugin folders,
      e.g. `plugins/surf-chat-paper/config.yml` → `plugins/surf-core-paper/chat/config.yml`)*.
      Migrated files: `chat/config.yml`, `chat/ai-moderation.yml`, `clan/config.yml`,
      `tab/config.yml`, `nametag/config.yml`, `contentcreator/config.yml`, `vanish/config.yml`,
      `playtime/config.yml`, `queue/config.yml` (Velocity: `queue/velocity.yml`),
      `minimap/{config,xaero,journeymap,voxelmap}.yml`, `connection/config.yml` (Velocity), the
      Velocity core's domain file, and from the former plugins
      `plugins/surf-freebuild-whitelist/config.yml` → `plugins/surf-core-paper/discord-link/config.yml`,
      the Minestom essentials `config.yml` → `plugins/surf-core-minestom/essentials/config.yml`
      and each server's `plugins/surf-commandcontrol-paper/config.yml` →
      `plugins/surf-core-paper/commandcontrol/config.yml`. The RabbitMQ, Redis and database client
      configs live in the plugin root folder.
- [ ] **Not migrated** from files (set them by hand in §8 from the old configs):
      maintenance (former `plugins/surf-maintenance-velocity/` config, feature `maintenance`),
      premium (feature `premium`: `shop-url`, `premium-group`, `priority-group`, `tebex-source`)
      and the Paper restart announcements (feature `essentials`, section `restart`:
      `halving-above-seconds`, `countdown-steps`). Keep a copy of those old files.
- [ ] `plugins/surf-core-<platform>/config.yml` keeps the server identity (name, category, uuid)
      and `standalone`; the RabbitMQ/Redis/database connection and the launcher config stay files.
      The launcher reads the server name from this file; its own `server-name`,
      `server-display-name`, `server-category`, `server-uuid` and `personal-access-token` keys are
      no longer used ([launcher.md](launcher.md)).

### Standalone servers (no proxy)

- [ ] A Paper server without a Velocity proxy in front (e.g. a build server) sets
      `standalone: true` in `plugins/surf-core-paper/config.yml`. It then registers joining
      players itself; server switches, transfers, `/send`, `/hub` and queue transfers answer
      with a message instead. Every other server keeps `standalone: false` (the default): a
      standalone server behind a proxy would register players a second time.

## 6. Environment variables of the servers

Secrets are no longer read from config files and are never stored in the database.

| Variable | Where | Purpose |
|---|---|---|
| `SURF_CORE_SENTRY_DSN` | Paper, Velocity, Minestom, microservice | GlitchTip DSN; without it errors are only logged ([error-reporting.md](error-reporting.md)) |
| `SURF_CORE_SENTRY_ENVIRONMENT` | all (optional) | default `production` |
| `SURF_CORE_SENTRY_DEBUG`, `SURF_CORE_SENTRY_RETRY_SECONDS` | all (optional) | SDK debug output, retry interval for cached events |
| `SURF_CORE_SERVER_NAME` | microservice (optional) | server name in GlitchTip and Loki, default: `microservice` |
| `SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_ID`, `SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_SECRET` | Paper, Minestom | content creator live detection |
| `SURF_CORE_CONNECTION_MINECRAFT_AUTH_TOKEN` | Velocity | `/link` |
| `SURF_CORE_CHAT_OPENAI_API_KEY` | Paper, Minestom | chat AI moderation (only with `enabled: true` in the store; classifies the types in `message-types`, by default `GLOBAL` and `CLAN_CHAT`, private messages only when `DIRECT` is listed) |
| `SURF_CORE_SCHEMA_*`, `SURF_CORE_FRIEND_REQUEST_*`, `SURF_CORE_DEATH_RETENTION`, `SURF_CORE_PLAYTIME_ZONE`, `SURF_REDIS_*` | microservice | §4 |
| `SURF_GITHUB_TOKEN` | launcher (optional) | GitHub token for the plugin updater ([launcher.md](launcher.md)); not passed on to the server |
| `SURF_GITHUB_TOKEN_FILE` | launcher (optional) | file with the GitHub token, used when `SURF_GITHUB_TOKEN` is unset |
| `SURF_CORE_LOKI_URL` | Paper, Velocity, Minestom, microservice | Loki push URL; log shipping is off when unset ([monitoring.md](monitoring.md)) |
| `SURF_CORE_LOKI_USER`, `SURF_CORE_LOKI_PASSWORD` | all (optional) | basic auth for a Loki behind a reverse proxy |
| `SURF_CORE_METRICS_PORT` | all | port of `GET /metrics` (a free port / extra Pterodactyl allocation) |
| `SURF_CORE_METRICS_TOKEN` | all | bearer token of `/metrics`, same value as in the stack's `.env`; without it the endpoint does not start |
| `SURF_CORE_METRICS_ADDRESS` | all (optional) | address Prometheus reaches this process under, when it is not its own IP (NAT, Pterodactyl) |
| `SURF_CORE_METRICS_BIND` | all (optional) | local address the metrics endpoint listens on (e.g. the WARP address), default all interfaces |
| `SURF_CORE_NETWORK` | all (optional) | `network` label, default `surf` |
| `SURF_CORE_REMOTE_COMMAND_SECRET` | Paper, Velocity, Minestom | shared secret (at least 32 characters, e.g. `openssl rand -hex 32`, the same on every server and proxy) that signs remote console commands and shutdowns (`/surfcorevelocity core service … sudo\|shutdown`, `SurfServerService.executeCommand`/`shutdown`). Without it these are **off**: nothing is sent, and unsigned requests are rejected and logged ([protocol.md](protocol.md)) |

- [ ] Set the variables above on every server.
- [ ] Generate one `SURF_CORE_REMOTE_COMMAND_SECRET` and set it on every Paper, Minestom and
      Velocity process. Anybody who can read it (or a server's environment) can run console
      commands on every server: treat it like the Redis password.
- [ ] Make sure the servers can reach GlitchTip; events of an outage wait in
      `plugins/surf-core-*/sentry-cache/` and are sent once it is reachable.

### Monitoring (Loki, Prometheus, Grafana)

See [monitoring.md](monitoring.md). Deploy the stack before the servers start so the first start
is already visible.

- [ ] Deploy the monitoring stack: on Coolify `infra/monitoring/compose.yml` (monitoring.md,
      "Coolify": domains and passwords are generated, set `ALERTMANAGER_DISCORD_WEBHOOK_URL`,
      `SURF_CORE_MICROSERVICE_METRICS_TARGET` and `LOKI_BIND_IP`); without Coolify
      `raw.compose.yml` with a `.env` from `.env.example`.
- [ ] GlitchTip (part of `compose.yml`): `./manage.py createsuperuser` in the `glitchtip`
      container, create a project, set its DSN as `SURF_CORE_SENTRY_DSN` on every process.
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
      `LOKI_BIND_IP` (`raw.compose.yml`: `LOKI_PUBLISH`) to the WARP address. Never expose
      Loki's query API.
- [ ] Optional: switch monitoring off on single servers
      (`/surfcore config set features monitoring false --server <s>`).

## 7. Start order and first start

- [ ] Start order: **microservice** (§4) → **Velocity proxies** → **one representative Paper or
      Minestom server per category** → all other servers.
- [ ] On its start the microservice creates missing tables and then applies the versioned schema
      migrations ([schema-migrations.md](schema-migrations.md)). The log shows
      `Applying schema migration <schema> v<n> (...)` or `Schema <schema> is up to date`; a failing
      migration aborts the start. The first 3.0 start builds new indexes on the player history
      tables, which takes a moment on large tables. In the transaction schema it re-creates the
      ledger foreign keys as `ON DELETE RESTRICT` (v2), which re-checks every row of
      `transactions` while the table is locked, and builds a covering index for balances on
      `transactions` (v4), which blocks writes to the ledger until it is done.
- [ ] On its first start every server:
      - seeds the defaults of its features into the store (`updated_by = default`);
      - migrates its old feature YAML files (`plugins/surf-core-*/<feature>/*.yml`): values that
        differ from the defaults go to the **global** scope while nobody edited that key globally
        yet (so the first server to start defines the network value), otherwise to
        `server:<its name>` if they differ from the global value. The file is renamed to
        `*.migrated`; the log says `Migrated <feature>: global [...], server [...]`;
      - imports phase A's `features.yml` as `server:<name>` switches (renamed to
        `features.yml.imported`);
      - migrates its commandcontrol `commandcontrol/config.yml` once
        ([commandcontrol.md](commandcontrol.md)).
      Start one representative server per category first if the categories used different values.
- [ ] Watch the logs of the first servers for `ServiceConfigurationError`, "service descriptor"
      or "not available" errors (a jar built without its generated service files) before starting
      the rest.

## 8. Configuration in the database (config store)

Feature configs no longer live in YAML files on every server but in the table
`"surf-core".config_entries` of the microservice (see [config-store.md](config-store.md)).

- [ ] Check the result: `/surfcore config get <feature>` lists every entry and its scope. Fold
      server overrides that should be network-wide into the global scope with
      `/surfcore config export|import <feature>` (`--server`, `--category`) or `set`/`reset`.
      Velocity: `/surfcorevelocity config …`.
- [ ] Feature switches: switch off what a server never had (`/surfcore config set features
      whitelist true --server lobby01`, `… features tab false --category event`); takes effect on
      the next restart. whitelist and deathmessages are off by default; discord-link (former
      surf-whitelist) is switched per server with `/surfcore discord-link enable|disable`.
- [ ] Set the values that were not migrated (§5): `/surfcorevelocity config set maintenance …`,
      `/surfcorevelocity config set premium …`, `/surfcore config set essentials …`; compare with
      `… config get <feature>`.
- [ ] Maintenance: if the network was in maintenance (§2), enable it again with
      `/surfcorevelocity maintenance enable` (or `… server enable <server>`).
- [ ] Every server keeps the last loaded entries in `plugins/surf-core-*/cache/config.json` and
      starts from it when the microservice is unreachable; nothing to back up, but do not copy one
      server's cache to another.
- [ ] Migrated `*.migrated` files may still contain the old secrets in plain text: delete them.
      After a successful start the `*.migrated` / `features.yml.imported` files can be deleted.

## 9. Permissions (LuckPerms)

The nodes of surf-player (`surf.player.*`), surf-core 2.x's core actions and the seven plugins
changed. The complete old → new mapping is in [command-migration.md](command-migration.md) (and
[essentials-permissions.md](essentials-permissions.md) for essentials).

- [ ] Run the LuckPerms migration script (kept outside this repository) for real, after the
      dry-run of §1 was reviewed. It replaces every old node by its new node(s).
- [ ] Grant the default group the explicit list of player commands from
      [command-migration.md](command-migration.md) ("What to do on the live network", step 1),
      including the new `surf.core.command.premium` (`/premium`). **Never** grant the wildcard
      `surf.core.command.*`: it also covers the premium perks and the branches that act on other
      players (`/echest <player>`, `/suicide <player>`, `/hat <player>`, `/trash <player>`).
      Check that no group below the team ranks has the wildcard
      (`lp group default permission info`, `lp search surf.core.command.*`) and unset it there.
- [ ] Premium group: the perk commands of [essentials-permissions.md](essentials-permissions.md)
      (`surf.core.command.anvil`, `.cartographytable`, `.grindstone`, `.loom`, `.smithingtable`,
      `.stonecutter`, `.workbench`, `.echest`, `.hat`, `.trash`, `.rename`, `.sign`), without
      any `.others` node.
- [ ] Team ranks: `surf.core.team.*` (or the single `surf.core.team.<name>` nodes) plus the
      bypasses they had before (`surf.core.chat.ignore.exempt`, `surf.core.vanish.bypass`,
      `surf.core.friends.cooldown.bypass`, `surf.core.maintenance.bypass`,
      `surf.core.commandcontrol.bypass`, …). The essentials tools and network commands are
      top-level commands again (`/god`, `/tpoff`, `/ntp`, `/nlist`, …) and need only their own
      action nodes; only ranks that use the long forms `/surfcore essentials …` or
      `/surfcore network …` also need `surf.core.admin` (to see `/surfcore`).
- [ ] Transaction: `/balance` and `/pay` (`surf.core.command.balance`, `.pay`) are part of the
      default group's list. Grant
      `surf.core.team.balance.others` to the ranks that had `surf.transaction.command.balance.other`.
      Admins who add/remove/deposit need the action node **and** `surf.core.transaction.currency.<name>`
      per currency (was `surf.transaction.command.transaction.admin.<name>`), e.g.
      `surf.core.transaction.currency.funken`. The console has every node, so Tebex needs nothing.
- [ ] Admin ranks: `surf.core.admin` and `surf.core.admin.*`.
- [ ] Spot-check in game: a default player can run `/msg`, `/friend`, `/clan`, `/settings`,
      `/premium`, `/balance`, `/pay`, but neither `/anvil` nor `/echest <player>` nor
      `/suicide <player>`; a team member sees `/surfcore` only with the actions they hold.

## 10. Checks after the start

- [ ] Join through the proxy, switch servers, run `/hub`, check the tab list, nametags, chat,
      `/friend list`, `/clan info`, `/settings`, `/playtime`, `/vanish`.
- [ ] `/surfcore join requirements` (and `/surfcorevelocity join requirements`) lists the active
      join requirements (maintenance, whitelist, discord-link, restart, max players).
- [ ] Trigger a test error on one server (or wait for the first real one) and check that it shows
      up in GlitchTip with server, platform and plugin.
- [ ] `/surfcore i18n set …` on one server changes the text on every server (change bus works).
- [ ] Monitoring: Prometheus → Status → Targets lists every server under `surf-core` as up; the
      "Network" dashboard shows players; "Logs and errors" shows lines of every server.

## 11. Database clean-up (after the switch works)

- [ ] Drop `"surf-core".surf_player_errros` (the old error codes; codes are GlitchTip event ids
      now and nothing writes or reads that table any more):
      `DROP TABLE "surf-core".surf_player_errros;`
- [ ] Drop the column that clan invites no longer use (the `clan:invites` setting decides now),
      **but only after the surf-core microservice has started at least once against this
      database.** On startup it copies every stored opt-out (`accepts_clan_invites = false`) into
      the setting `clan:invites = false`, for players who have no value for that setting yet. Check
      its log for `Migrated <n> clan invite opt-outs to the setting clan:invites` before dropping;
      dropping the column earlier loses those opt-outs. Then:
      `ALTER TABLE "surf-clan".clan_players DROP COLUMN accepts_clan_invites;`
      (use the real clan schema if it is not `surf-clan`). Once the column is gone the migration
      logs that it was skipped and does nothing.
- [ ] Delete the removed scoreboard setting. Every server knows every setting stored in the
      database (plugins may create settings on other servers), so until this row is deleted it
      still shows up in `/settings` and `/surfcore settings list`:
      `DELETE FROM "surf-settings".settings_settings WHERE name = 'scoreboard:show-scoreboard';`
      (delete its `settings_entries` rows first if the foreign key refuses).
- [ ] Nothing to do for `nametag:show-nametags`, but be aware: the setting now works. It existed
      before but surf-nametag never read it, so players who switched it off back then will see no
      nametags of other players after the switch. The stored values are kept on purpose; players
      can switch it back on in `/settings`.
- [ ] surf-deathmessages' and surf-whitelist's own database configs on the Paper servers are no
      longer read (deathmessages goes through the microservice, discord-link through
      `ConnectionRpcService`); delete those config folders.

## 12. Other plugins

- [ ] Every plugin that uses surf-core's or surf-player's API breaks on its next build (the Gradle
      plugin pulls `surf-core-api-*:+`). Update the plugins that used the old APIs: civilization,
      surf-minimap-companion's users, surf-lobby, surf-stats, surf-sharding, surf-event,
      surf-minestom-lobby (download list), surf-skills, surf-ban-bypass, surf-transaction,
      surf-seasonal-events, surf-punish, surf-parkour, surf-jumppad, surf-anticheat and every plugin
      using `withCore…()`. Every removed or renamed API member and its replacement is listed in
      [command-migration.md, "API changes for dependent plugins"](command-migration.md#api-changes-for-dependent-plugins).
- [ ] **Tebex**: change every package command from
      `transaction admin deposit {id} <currency> <amount> <reference>` to
      `surfcore transaction deposit {id} <currency> <amount> <reference>` (same arguments; see
      [transaction-funken-currency.md](transaction-funken-currency.md)). References credited before
      the switch stay credited (same table), so re-runs of old purchases stay idempotent.
- [ ] Users of the surf-transaction API (spawn-trader, surf-freebuild, surf-premium-shop,
      surf-protect, surf-shop, the lobby) need the import change of
      [consumers-3.0.md](consumers-3.0.md#consumers-of-the-surf-transaction-api).
- [ ] surf-discord must be on the version that knows the moved discord-link request classes
      (`dev.slne.surf.core.core.common.discordlink.*`, SLNE-Development/surf-discord#125).
- [ ] Deploy the updated consumer plugins together with surf-core 3.0 (same downtime).

## 13. Rollback

surf-core 3.0 is a hard cutover; a rollback means going back to the complete old set.

1. Stop every server and the surf-core microservice.
2. Restore the database backup of §2 **if** anything was dropped (§11) or if data written during
   the 3.0 run is to be discarded. Without the clean-up of §11, the old versions keep working on
   the same schemas: 3.0 only added tables (`config_entries`, `translations`,
   `command_control_groups`, the deathmessages table in the microservice, one `schema_version`
   table per migrated schema), the additive changes of its schema migrations
   ([schema-migrations.md](schema-migrations.md#applied-migrations): indexes, columns with
   defaults) and the `clan:invites` setting values.
3. Restore the LuckPerms backup of §2 (the old nodes).
4. Flush Redis again and purge/delete the `surf-core` queue (3.0's messages cannot be read by the
   old versions).
5. Restore the old `plugins/` folders (old jars and their configs, including the YAML files
   renamed to `*.migrated`) and the old `bukkit.yml` generator names.
6. Start the old microservices first, then the servers, in the old order.
7. Consumer plugins built against 3.0 must be rolled back to their previous builds as well.

## 14. Updating proxies within 3.0 (one at a time)

A proxy that shuts down hands its players to another running proxy with a transfer, so proxies
are usually restarted one after the other. The release after v3.0.9 moved the transfer token and
the remembered server from the sync maps `surf-core:player:authentication` and
`surf-core:player:last-server` to the map caches `surf-core:player:transfer-tokens` and
`surf-core:player:transfer-last-server` ([protocol.md](protocol.md)).

- [ ] Updating from v3.0.9 or older: the new proxies write and read both layouts, so transfers
      between old and new proxies keep working while you restart them one at a time. Nothing to
      do.
- [ ] The legacy maps are dropped in a later release. Proxies on v3.0.9 or older must pass through
      this release first; going straight to a release without them means updating every proxy at
      once, or players moved from an old proxy are refused with "transfer not confirmed".
- [ ] While old and new proxies run side by side, a token an old proxy used up stays in the new
      map until it expires (at most 30 s), so the same client could use it once more on a new
      proxy. The window ends once every proxy is updated.

## 15. Updating to 3.3 (top-level essentials and network commands)

3.3 registers the essentials tools and network commands as top-level commands again and adds
commandcontrol default groups for their labels (plus `v` in the group `vanish`).

- [ ] **Before deploying the plugins, audit the permissions.** The top-level forms need only their
      own node, no longer `surf.core.admin` as well. Check every group, including inherited
      permissions (`lp group <group> permission info`, `lp user <user> permission check
      <node>`), for:
      - the wildcard `surf.core.command.*` (and `surf.core.*`, `*`): with it, a group gets
        `/nsend all …`, `/nbroadcast`, `/nmaxplayers` and `/nserver`. Remove it from every group
        that should not administrate the network (step 1 of
        [command-migration.md](command-migration.md) already says not to grant it);
      - direct grants of the network nodes `surf.core.command.networksend`, `.networkbroadcast`,
        `.nservermaxplayers`, `.networkserver`, `.networkteleport`, `.networklist`, `.info`,
        `.info.player`, `.info.server` and `.lastseen`: whoever holds one can now use the command
        without `surf.core.admin`;
      - the essentials admin nodes `surf.core.admin.<tool>` (`world`, `spawner`, `itemedit`, …),
        which no longer need `surf.core.admin` for the top-level form either.
- [ ] Deploy the microservice first: it seeds the new default groups on start and announces them,
      so running servers reload their groups.
- [ ] `/surfcore commandcontrol list`: default groups somebody edited (or deleted, which keeps an
      empty edited row) are never refreshed. Check `vanish`, `top` and `lastseen` and add the new
      labels yourself (`/surfcore commandcontrol add vanish v`, `… add top teleporttop tptop`).
- [ ] A global group of your own that is named like one of the new defaults (`world`, `tool`,
      `skin`, `restart`, `repair`, `ntp`, `nlist`, …) keeps the name, so that default is not
      seeded: add the labels to your group or rename it.

## 16. Updating to 4.0 (server identity, liveness, network events)

4.0 changes Redis structures and the RPC protocol (`CoreProtocol.VERSION` 3), so the whole
network is updated at once, like a 3.0 release.

The protocol check is advisory: a plugin asks the microservice for its version at start and
only logs (SEVERE, and to GlitchTip) on a mismatch; it keeps running. A proxy older than 4.0 left
running sees an empty server list without any error. Nothing refuses a mixed network, so never run
4.0 nodes side by side with older ones.

- [ ] Stop every server and proxy, then update the microservice first. Its start creates
      `"surf-core".server_catalog` and runs playtime migration 3 (two nullable `server_id`
      columns and two partial indexes; quick, but run it with the network stopped).
- [ ] Update **the surf-core launcher together with the plugins**. Older launchers publish the
      start/online announcement in the removed format: 4.0 plugins ignore it, so start and online
      notices of launcher-started servers are missing until the launcher is updated.
- [ ] 4.0 is a new major version, which the launcher's plugin updates skip by default. Pin it in the
      update manifest (`updates.manifest`), or set `updates.allow-major-updates` for this update
      (it applies to every plugin the launcher updates, so switch it off again afterwards).
- [ ] Update every consumer plugin that uses network events or `SurfCoreApi.registerListener`
      ([api-migration-4.0.md](api-migration-4.0.md)).
- [ ] The registry moved to `surf-core:server:backend-registry` / `:proxy-registry`; the old
      `surf-core:server:servers` / `:proxies` maps are no longer read (delete them or flush).
- [ ] Hosts must be time-synchronised (NTP): a registry entry counts as offline 30 s after its
      last heartbeat by the reader's clock, and is removed (with the sessions its node owned)
      after 90 s.
- [ ] Playtime is keyed by the server name from now on. Each backend server maps its old rows
      (stored under its display name) when it registers on its first start; start every server
      once. That first registration rewrites all legacy rows of the server (one `UPDATE` on
      `playtime_sessions` per server); paycheck loads on the server wait until it is done, so the
      paid-out marks are computed from the whole playtime. Display names that no server uses any more stay as they are; map them by hand if
      wanted (see [schema-migrations.md](schema-migrations.md), "SPV-04").
