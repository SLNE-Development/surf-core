# surf-core local test network

A Velocity proxy with one Paper and one Minestom (surf-minestom-lobby) backend, the surf-core
microservice, PostgreSQL, Redis and RabbitMQ, all in Docker. For local testing only;
every credential is a generated test value in `.env`.

| Service               | Image / version                                    | Host port                |
|-----------------------|----------------------------------------------------|--------------------------|
| `velocity`            | itzg/mc-proxy, Velocity 4.3.1                      | `127.0.0.1:25565` (`PROXY_BIND_IP=0.0.0.0` for the LAN) |
| `paper`               | itzg/minecraft-server, Paper 26.3 build 259        | none (behind the proxy)  |
| `minestom`            | surf-minestom-lobby 2.1.0 (MC 26.3), temurin 25    | none (behind the proxy)  |
| `microservice`        | local `surf-core-microservice` jar                 | none                     |
| `postgres`            | postgres:17-alpine, database `surf` + `luckperms`  | `127.0.0.1:5432`         |
| `redis`               | redis:7.4-alpine (password)                        | `127.0.0.1:6379`         |
| `rabbitmq`            | rabbitmq:4.1-management-alpine, user `surf`        | `127.0.0.1:5672`, UI `http://localhost:15672` |
| `luckperms-init`      | one-shot, provisions LuckPerms, then exits         | none                     |

## Start

```sh
cd docker/test-network
cp .env.example .env          # then replace every change-me (openssl rand -hex 16)
../../gradlew -p ../.. :surf-core-paper:shadowJar :surf-core-minestom:shadowJar \
    :surf-core-velocity:shadowJar :surf-core-microservice:shadowJar \
    :surf-core-placeholder-expansion:shadowJar
./fetch-plugins.sh            # downloads pinned jars into plugins/, copies the local jars
docker compose up -d
docker compose logs -f paper minestom velocity microservice
```

`fetch-plugins.sh` checks every jar with `unzip -t` and stops on a corrupt one (a parallel
Gradle build can leave truncated jars in `build/libs`). After changing surf-core code: rebuild,
run `./fetch-plugins.sh` again, then `docker compose restart paper minestom velocity microservice`.

## Stop / reset

```sh
docker compose stop           # keep all data
docker compose down           # remove containers, keep volumes
docker compose down -v        # remove everything: databases, worlds, LuckPerms, libraries
```

## Connect

Minecraft 26.3 client, server `localhost:25565`. The proxy runs in online mode (real Mojang
accounts) with modern forwarding; Paper and Minestom are offline-mode backends reachable only
through the proxy. Players land on `lobby` (Minestom); `/server paper` switches to Paper.

## Permissions (LuckPerms)

Paper (LuckPerms-Bukkit), Velocity (LuckPerms-Velocity) and Minestom (the surf-api LuckPerms
feature) share one storage, the PostgreSQL database `luckperms`, and propagate changes through
Redis messaging. On the first start `luckperms-init` (`luckperms/init.sh`) creates group `admin`
(weight 100, `*`), grants `default` every player command (`surf.core.command.*`), adds
**NotAmmo** to `admin` and leaves **FPNS** in `default` only, addressing both by their Mojang UUID. It runs once per volume; rerun with
`docker compose run --rm -e FORCE=1 luckperms-init`.

## Console commands

```sh
docker compose exec paper rcon-cli <command>       # Paper (RCON)
docker compose exec velocity rcon-cli <command>    # Velocity (RCON via Velocircon), LuckPerms is lpv
docker compose exec minestom console <command>     # Minestom: output appears in the logs
docker compose logs --tail 30 minestom

# examples (FPNS = 5cdf1a4c-54c2-457b-8ee5-61fdb209c453, NotAmmo = 5c63e51b-82b1-4222-af0f-66a4c31e36ad)
docker compose exec velocity rcon-cli lpv user FPNS permission set surf.core.example true
docker compose exec velocity rcon-cli lpv user FPNS permission unset surf.core.example
docker compose exec velocity rcon-cli lpv user FPNS info
docker compose exec paper rcon-cli lp user FPNS permission set surf.core.example true
docker compose exec minestom console lp user NotAmmo info
```

Velocity's RCON returns LuckPerms output; Paper answers RCON asynchronously, so `lp` there
applies changes but prints nothing (use `lpv` on Velocity or the Minestom console to read). Changes
made on any server reach the others through the shared storage and Redis. LuckPerms only knows a
name after the player has joined once; before that use the UUID instead of the name.

## Editing plugin configs

The surf-core data folders are bind-mounted to the host, so configs can be edited without
container access and reloaded in game or on the console with `/surfcore <feature> reload`:

| Host folder (gitignored)                           | Container path                                   |
|----------------------------------------------------|--------------------------------------------------|
| `data/paper/surf-core-paper/`                    | `paper:/data/plugins/surf-core-paper`          |
| `data/minestom/surf-core-minestom/`              | `minestom:/server/plugins/surf-core-minestom`  |
| `data/velocity/surf-core-velocity/`              | `velocity:/server/plugins/surf-core-velocity`  |
| `data/microservice/config/`                        | `microservice:/app/config`                       |

Missing folders are created by Docker and filled with the default configs on the next start
(`rm -rf data/paper` and `docker compose restart paper` regenerates Paper's). On Velocity use
`/surfcorevelocity <feature> reload`; the microservice reads its config only at start
(`docker compose restart microservice`).

## Friend request cooldowns

The microservice runs with short cooldowns so the escalation can be tested in minutes
(`compose.yml`, service `microservice`; production defaults in parentheses):

| Variable                                             | Test network | Default |
|------------------------------------------------------|--------------|---------|
| `SURF_CORE_FRIEND_REQUEST_DECLINE_COOLDOWN`           | `2m`         | `24h`   |
| `SURF_CORE_FRIEND_REQUEST_WITHDRAW_COOLDOWN`          | `1m`         | `30m`   |
| `SURF_CORE_FRIEND_REQUEST_COOLDOWN_ESCALATION_WINDOW` | `10m`        | `30d`   |
| `SURF_CORE_FRIEND_REQUEST_MAX_COOLDOWN`               | `8m`         | `7d`    |

Each repeated decline/withdrawal inside the window doubles the cooldown up to the maximum.
Change a value and run `docker compose up -d microservice`.

## Standalone Paper (no proxy)

`compose.standalone.yml` adds `paper-standalone`: a Paper server without Velocity in front and
with `standalone: true` (`config/paper-standalone/`), reachable directly in offline mode on
`127.0.0.1:${STANDALONE_PORT:-25567}`. It registers joining players itself and answers server
switches/transfers with "läuft ohne Proxy (Standalone-Modus)".

```sh
docker compose -f compose.yml -f compose.standalone.yml up -d paper-standalone
```

## Monitoring (Prometheus, Loki, Grafana)

`compose.monitoring.yml` adds Prometheus, Loki and Grafana (about 1 GB together, memory-limited)
and gives every surf-core service `SURF_CORE_LOKI_URL`, `SURF_CORE_METRICS_PORT=9400` and
`SURF_CORE_METRICS_TOKEN` (default `test-token`). Off by default; see
[docs/monitoring.md](../../docs/monitoring.md).

```sh
docker compose -f compose.yml -f compose.monitoring.yml up -d
# already running without it: recreate the surf-core services with the new environment
docker compose -f compose.yml -f compose.monitoring.yml up -d prometheus loki grafana \
    microservice paper minestom velocity
```

Grafana on `http://localhost:3000` (anonymous viewer, `admin`/`admin` to log in), dashboards in
the folder "surf-core"; Prometheus on `http://localhost:9090` (Status → Targets shows the servers
found through the microservice). Dashboards are read from `infra/monitoring/grafana/dashboards`:
edit the JSON, Grafana reloads it within a minute. No Alertmanager here; alerts are visible
under Alerts in Prometheus.

## Several networks on one machine

Set `COMPOSE_PROJECT_NAME` and shifted ports (`PROXY_PORT`, `POSTGRES_PORT`, `REDIS_PORT`,
`RABBITMQ_PORT`, `RABBITMQ_MANAGEMENT_PORT`, `STANDALONE_PORT`) in `.env`. Keep an eye on memory: one network needs
about 7 GB.

## Where the configuration lives

| Path                                   | What                                                                       |
|----------------------------------------|----------------------------------------------------------------------------|
| `compose.yml`                          | services, env vars for surf-rabbitmq/-redis/-database and LuckPerms        |
| `.env` / `.env.example`                | passwords, ports, Paper/Velocity versions                                  |
| `fetch-plugins.sh`                     | pinned versions and sources of every downloaded jar                        |
| `config/velocity/`                     | synced into the proxy's `/server`: `velocity.toml`, surf-core server name  |
| `data/`                                | bind-mounted surf-core data folders (gitignored), see "Editing plugin configs" |
| `config/paper/`                        | synced into Paper's `/data`: `config/paper-global.yml` (Velocity secret), surf-core server name |
| `minestom/config.yml`                  | lobby config template (port, Velocity secret, PostgreSQL)                  |
| `minestom/plugin-config/`              | copied over the lobby's `plugins/` (surf-core server name)                 |
| `minestom/worlds/lobby.polar`          | flat lobby world, imported once (made by `minestom/CreateLobbyWorld.java`) |
| `postgres/init.sql`                    | schema `surf-core`, schema `surf_minestom_lobby`, database `luckperms`     |
| `luckperms/init.sh`                    | LuckPerms provisioning                                                     |

surf-rabbitmq, surf-redis and surf-database (microservices) are configured only through
environment variables (`SURF_RABBITMQ_*`, `SURF_REDIS_*`, `SURF_DATABASE_*`); their generated
yml files keep `__default__`. Runtime data lives in Docker volumes (`surf-core-test_*`).

## Notes

- `JAVA_TOOL_OPTIONS` disables Netty's native transports in every JVM: Docker Desktop's WSL2
  kernel fails `io_uring_enter` (EBADFD), and surf-rabbitmq/surf-redis pick io_uring when Netty
  reports it available. Their relocated Netty copies need their own `...shaded.io.netty...` flags.
- surf-punish-paper is 1.2.5, the newest on the public reposilite; newer releases are only in
  the private surf-punish repository. No surf-punish microservice runs.
- The microservice logs `Discord bot token is not configured!` (social connections need a
  real bot token in `config/social.properties`, `data/microservice/config/`).
