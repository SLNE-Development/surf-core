# Monitoring

surf-core ships the logs of every process to **Loki**, exposes metrics for **Prometheus** and
comes with **Grafana** dashboards and **Alertmanager** alerts to Discord (merge plan §14). The
stack lives in [`infra/monitoring`](../infra/monitoring), modelled on crownclash's monitoring
stack: same images, configuration in the repository, bind-mounted read-only, Grafana provisions
its data sources and dashboards from files.

```
Paper / Velocity / Minestom / microservice
  ├── log lines ──push──▶ Loki  (/loki/api/v1/push, optionally through a basic-auth proxy)
  └── GET /metrics ◀──scrape── Prometheus ──▶ Alertmanager ──▶ Discord
         ▲                         │
         └── targets from GET /monitoring/targets on the microservice
Grafana reads Prometheus, Loki and Alertmanager.
Alloy ships the container output of Postgres, Redis, RabbitMQ and the stack itself to Loki.
```

### Where the code lives

The generic part (Loki appender, Sentry capture and plugin attribution, the metrics registry and
`/metrics`, the public metrics and event API) is the module
[`monitoring/`](../monitoring) (`surf-core-monitoring`, packages `dev.slne.surf.monitoring.*`). It
has no surf-core dependency: surf-core describes itself through a small SPI
(`MonitoringHost` for the identity labels, `SurfErrorReporter.Setup` for plugin lookup, feature
attribution, release and environment prefix). **It is meant to move to surf-api unchanged** once
surf-api takes over monitoring for every project; until then only surf-core's processes and the
plugins on their servers use it. surf-core's own parts stay in
`dev.slne.surf.core.core.common.monitoring`: `CoreMonitoring` (the host, the feature switch, the
scrape target), `FeatureMetrics` (feature and internal metrics) and `MetricsTargets` (service
discovery).

## The stack

On Coolify: see "Coolify" below (`compose.yml`). Without Coolify:

```sh
cd infra/monitoring
cp .env.example .env      # fill in every value
docker compose -f raw.compose.yml up -d
```

`compose.yml` (Coolify) additionally runs GlitchTip (`glitchtip`, `glitchtip-postgres`,
`glitchtip-valkey`), the error tracker of [error-reporting.md](error-reporting.md).

| Service | Image | Published on (default) | Purpose |
|---|---|---|---|
| `prometheus` | prom/prometheus:v3.15.1 | `127.0.0.1:9090` | scrapes the microservice and every server, evaluates the alert rules |
| `loki` | grafana/loki:3.7.9 | `127.0.0.1:3100` | log storage, 30 days |
| `alertmanager` | prom/alertmanager:v0.34.2 | none | routes alerts to Discord |
| `grafana` | grafana/grafana:13.2.5 | `127.0.0.1:3000` | dashboards (folder "surf-core") |
| `alloy` | grafana/alloy:v1.11.0 | none | container logs of the monitoring host's infrastructure |

Configuration files (all mounted read-only):

| Path | What |
|---|---|
| `compose.yml`, `.env.example` | the stack for Coolify (see "Coolify"), every variable |
| `raw.compose.yml` | the same monitoring stack for plain `docker compose` (no GlitchTip) |
| `scripts/` | entrypoints of Prometheus and Alertmanager (secrets to files, config template) |
| `agent/compose.yml` | optional Alloy agent for the infrastructure containers of the other hosts |
| `prometheus/prometheus.yml` | scrape jobs (a template, see below) |
| `prometheus/rules/surf-core.yml` | alerts on the surf-core processes |
| `prometheus/rules/monitoring.yml` | alerts on the monitoring stack itself |
| `alertmanager/alertmanager.yml` | Discord receiver, grouping, inhibitions |
| `loki/loki.yml` | single-instance Loki, TSDB schema v13, structured metadata, retention |
| `alloy/config.alloy` | which containers' output goes to Loki |
| `grafana/provisioning/` | data sources (uids `prometheus`, `loki`, `alertmanager`) and the dashboard provider |
| `grafana/dashboards/*.json` | the dashboards |

### Variables of the stack (`infra/monitoring/.env`)

| Variable | Meaning |
|---|---|
| `SURF_CORE_METRICS_TOKEN` | bearer token Prometheus sends to every `/metrics` and to `/monitoring/targets`; the same value as on the processes |
| `SURF_CORE_MICROSERVICE_METRICS_TARGET` | `host:port` of the microservice's metrics port, as Prometheus reaches it (e.g. `surf-core-microservice:9400`) |
| `SURF_CORE_NETWORK` | `network` label of the microservice target, default `surf` |
| `PROMETHEUS_RETENTION` | metrics retention, default `30d` |
| `LOKI_RETENTION` | log retention, default `720h` (30 days) |
| `LOKI_INGESTION_RATE_MB`, `LOKI_INGESTION_BURST_MB` | Loki's ingestion limit for the whole network, default 16 / 32 MB/s |
| `ALERTMANAGER_DISCORD_WEBHOOK_URL` | Discord channel webhook for the alerts |
| `GRAFANA_PUBLIC_URL`, `GRAFANA_ADMIN_USER`, `GRAFANA_ADMIN_PASSWORD` | Grafana's external URL and admin account |
| `PROMETHEUS_PUBLISH`, `LOKI_PUBLISH`, `GRAFANA_PUBLISH` | `raw.compose.yml` only: `host:port` the services are published on, default `127.0.0.1:…` |
| `LOKI_BIND_IP`, `LOKI_PORT` | `compose.yml`: IP (no port) and host port of Loki's push API, default `127.0.0.1` / `3100` |
| `GLITCHTIP_EMAIL_URL`, `GLITCHTIP_FROM_EMAIL` | GlitchTip's mail, default `consolemail://` (mails only logged) / `glitchtip@localhost` |
| `GLITCHTIP_ENABLE_USER_REGISTRATION`, `GLITCHTIP_ENABLE_ORGANIZATION_CREATION` | default `false` |
| `GLITCHTIP_RETENTION_DAYS`, `GLITCHTIP_LOG_LEVEL` | default `90` / `WARNING` |
| `GRAFANA_ROOT_URL`, `GLITCHTIP_DOMAIN` | `compose.yml`: public URLs (https, no port), default `https://grafana.slne.dev` / `https://glitchtip.slne.dev` |
| `ALLOY_CONTAINER_REGEX` | container names whose output Alloy ships, default Postgres, Redis, RabbitMQ and the stack |
| `ALLOY_HOST` | `host` label of the container logs Alloy ships, e.g. `ovh01` |
| `TZ` | time zone, default `Europe/Berlin` |

Secrets never appear in a configuration file. Prometheus and Alertmanager cannot read
environment variables in their configuration, so their entrypoints (`scripts/`) write them
to files at start: the token to `/tmp/metrics-token` (`credentials_file`), the webhook to
`/tmp/discord-webhook-url` (`webhook_url_file`). `prometheus/prometheus.yml` is a template: the
entrypoint replaces `__SURF_CORE_MICROSERVICE_METRICS_TARGET__` and `__SURF_CORE_NETWORK__` and
starts Prometheus on `/tmp/prometheus.yml`. Loki reads its variables with `-config.expand-env`,
Alloy with `sys.env`.

### Reachability

- **Loki** has no authentication (`auth_enabled: false`, one tenant). The game servers push to
  `http://<host>:3100/loki/api/v1/push`. If they are not on the monitoring host, either publish
  Loki (`LOKI_PUBLISH=0.0.0.0:3100`) with a firewall that admits only the game servers, or —
  better — put a reverse proxy (Caddy, nginx, Traefik) with TLS and basic auth in front of
  `/loki/api/v1/push` only, and set `SURF_CORE_LOKI_USER` / `SURF_CORE_LOKI_PASSWORD` on the
  servers. Never expose Loki's query API publicly: the logs contain player uuids.
- **Prometheus** must reach the microservice's metrics port and every server's metrics address.
  Open the metrics ports to the monitoring host only; the token protects them, but there is no
  reason for anyone else to reach them. If the microservice runs in another compose project on
  the same host, attach `prometheus` to that project's network in a compose override.
- **Grafana** behind a reverse proxy with TLS on `GRAFANA_PUBLIC_URL`.

### Coolify

`compose.yml` is the stack for a Coolify server. Create a resource from this repository with the
build pack "Docker Compose", base directory `/infra/monitoring` and compose file `/compose.yml`
(the repository is private: Coolify needs the GitHub App or a deploy key). Turn on **Preserve
Repository During Deployment** (General → Build): the services bind-mount their configuration
files from this directory, and without the option Coolify keeps only the compose file on the
server. Docker then creates empty directories in place of the missing files, and the start fails
with "not a directory"; delete those directories under
`/data/coolify/applications/<resource uuid>/` before redeploying. The file uses Coolify's magic
variables:

- `SERVICE_URL_GRAFANA_3000` and `SERVICE_URL_GLITCHTIP_8000` give `grafana` and `glitchtip` a
  domain. Coolify generates one (or takes the one you set under the service's Domains, e.g.
  `https://grafana.example.com`), shows it and routes it to the container port. Neither service
  publishes a port. The public URLs are set separately in `GRAFANA_ROOT_URL` and
  `GLITCHTIP_DOMAIN` (defaults `https://grafana.slne.dev`, `https://glitchtip.slne.dev`):
  Coolify's `SERVICE_URL_*` values carry the container port (`:8000`), which would end up in
  every GlitchTip DSN and in Grafana's redirects. Keep them equal to the domains in Coolify.
- Generated once and kept across deploys (Environment Variables): `SERVICE_PASSWORD_GRAFANA`
  (Grafana admin password, user `GRAFANA_ADMIN_USER`, default `admin`),
  `SERVICE_BASE64_64_GLITCHTIPSECRET` (GlitchTip `SECRET_KEY`), `SERVICE_PASSWORD_GLITCHTIPDB`.

Then:

1. Environment variables. Required (the deploy is blocked without them):
   `ALERTMANAGER_DISCORD_WEBHOOK_URL`, `SURF_CORE_MICROSERVICE_METRICS_TARGET` and
   `SURF_CORE_METRICS_TOKEN`. Keep the token in one Coolify shared variable (environment
   level, e.g. `M_SURF_CORE_METRICS_TOKEN`) and reference it here and on every server as
   `{{environment.M_SURF_CORE_METRICS_TOKEN}}` — double braces; `${environment.…}` breaks the
   deploy with "Invalid template". Set `LOKI_BIND_IP` to the monitoring host's WARP address (an
   IP, no port; the default `127.0.0.1` only serves this host). Everything else has a default
   (table above). Do not use nested defaults (`${A:-${B}}`) in `compose.yml`: Coolify fails
   with "Invalid template" on its env file.
2. Domains of `grafana` and `glitchtip`: keep the generated ones or set your own. Prometheus,
   Alertmanager and Loki get none: they have no authentication.
3. Deploy. Prometheus and Alertmanager are not published; open them through Grafana (Explore,
   Alerting, data sources `prometheus` and `alertmanager`).
4. GlitchTip: registration is off, so create the first account in the container
   (Coolify → `glitchtip` → Terminal): `./manage.py createsuperuser`. Create an organization and
   one project (platform Java), and set its DSN as `SURF_CORE_SENTRY_DSN` on every server and the
   microservice. For invitations and password resets set `GLITCHTIP_EMAIL_URL`
   (`smtp://user:password@host:587`) and `GLITCHTIP_FROM_EMAIL`.

### Several hosts (Cloudflare WARP mesh, Pterodactyl)

The stack runs once, on one host (ovh01); every other host reaches it over the WARP mesh, and
it reaches them the same way. Nothing in surf-core assumes one host: every process pushes its
logs to `SURF_CORE_LOKI_URL` and announces its own metrics address, Prometheus finds the servers
through the microservice.

- **Loki** is published on the monitoring host's WARP address only
  (`LOKI_BIND_IP=<WARP address>`; `raw.compose.yml`: `LOKI_PUBLISH=<WARP address>:3100`), so it is reachable from the mesh and not from the
  internet. Every process gets `SURF_CORE_LOKI_URL=http://<WARP address of ovh01>:3100`.
- **Metrics on Pterodactyl (Wings)**: the process runs in a container, so
  `InetAddress.getLocalHost()` is a container address Prometheus cannot reach. Per server:
  1. Add an allocation on the node's WARP address (Nodes → Allocation, IP = WARP address of the
     node, a free port) and assign it to the server as an additional allocation. Bound to the
     WARP address, the port is not reachable from the internet.
  2. Set `SURF_CORE_METRICS_PORT` to that port and `SURF_CORE_METRICS_ADDRESS` to
     `<WARP address of the node>:<port>`.

  The variables reach the process as egg variables (Pterodactyl passes every egg variable as an
  environment variable): add `SURF_CORE_LOKI_URL`, `SURF_CORE_METRICS_PORT`,
  `SURF_CORE_METRICS_ADDRESS`, `SURF_CORE_METRICS_TOKEN` (not user-viewable) and
  `SURF_CORE_NETWORK` to the Paper, Velocity and Minestom eggs; token, Loki URL and network are
  the same on every server.
- **Microservice**: wherever it runs, `SURF_CORE_MICROSERVICE_METRICS_TARGET` of the stack is
  `<WARP address of its host>:<its SURF_CORE_METRICS_PORT>`.
- **Infrastructure logs** of the other hosts (Postgres, Redis, RabbitMQ there): run
  `agent/compose.yml` on each of them with `LOKI_URL` and `ALLOY_HOST`. The streams carry the
  `host` label. Pterodactyl's game containers are named after their uuid and do not match the
  agent's default regex.

Check the routing once before relying on it; containers reach the mesh through their host's NAT.
From the monitoring host:

```
docker run --rm curlimages/curl -s -H "Authorization: Bearer <token>" http://<WARP address of a node>:<metrics port>/metrics
```

From a Wings node:

```
curl -s http://<WARP address of ovh01>:3100/ready
```

## Variables of the surf-core processes

Set on every Paper, Velocity and Minestom server and on the microservice. These are environment
variables, not config-store entries: monitoring starts before the config store (like error
reporting) and secrets never go into the store.

| Variable | Meaning |
|---|---|
| `SURF_CORE_LOKI_URL` | base URL of Loki (`http://monitoring-host:3100`); **not set: no log shipping** |
| `SURF_CORE_LOKI_USER`, `SURF_CORE_LOKI_PASSWORD` | basic auth for a Loki behind a reverse proxy (optional) |
| `SURF_CORE_METRICS_PORT` | port of `GET /metrics` (and on the microservice also `GET /monitoring/targets`); **not set: no metrics endpoint** |
| `SURF_CORE_METRICS_TOKEN` | bearer token required on that port. **Fail closed: without a token the metrics endpoint does not start**, even with a port set |
| `SURF_CORE_METRICS_ADDRESS` | `host:port` the server announces in the server registry for Prometheus; default the process's own IP address (`InetAddress.getLocalHost()`) plus the metrics port. Set it when Prometheus reaches the server under another address (NAT, Pterodactyl allocation, Docker port mapping) |
| `SURF_CORE_NETWORK` | value of the `network` label on every metric and log line, default `surf`. Use one per network (e.g. `surf`, `surf-test`) when several share the stack |
| `SURF_CORE_SERVER_NAME` | microservice only: its `server` label, default the host name (also used by error reporting) |

On Pterodactyl, give every server an extra allocation for the metrics port, set
`SURF_CORE_METRICS_PORT` to it and `SURF_CORE_METRICS_ADDRESS` to `<node address>:<allocation>`.

## Feature switch and config store

The feature `monitoring` can be switched off per server like every feature (§6):

```
/surfcore config set features monitoring false --server lobby01
```

It takes effect on the next restart; the server then neither ships logs nor serves metrics.

The config-store section `monitoring` (see [config-store.md](config-store.md)), editable with
`/surfcore config set monitoring <key> <value> [--server|--category]`:

| Key | Default | Meaning |
|---|---|---|
| `lokiBatchSize` | `500` | lines per push |
| `lokiFlushMillis` | `1000` | push at least this often (ms) |
| `lokiBufferSize` | `10000` | lines kept in memory while Loki is unreachable; the oldest are dropped beyond it (`surf_core_log_lines_dropped_total`) |
| `lokiMinimumLevel` | `INFO` | lowest level shipped (`TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR`, `FATAL`) |
| `worldMetrics` | `true` | export chunks, entities and players per world (Paper); switch off on servers with very many worlds |

## Logs in Loki

Every log line of the process (all plugins and the server itself) is pushed by a batched,
asynchronous Log4j2 appender. It never blocks a server thread: while Loki is unreachable lines
collect in a bounded buffer, and the oldest are dropped and counted.

**Stream labels** (low cardinality only): `network`, `platform` (`paper`, `velocity`, `minestom`,
`microservice`), `server` (surf-core server name), `category`, `level` (`TRACE`, `DEBUG`, `INFO`,
`WARN`, `ERROR`, `FATAL`).

**Structured metadata** (searchable, not labels):

- `logger`, `thread`;
- `plugin` on **every** line: the plugin the line belongs to. For a line with a throwable it is
  the plugin error reporting blamed. Otherwise it comes from the logger name: Paper and Velocity
  name each plugin's logger after the plugin, and a logger named after a class belongs to the
  plugin whose class loader defined that class. Server lines (`Minecraft`, …) have none.
- `error_code`: the 8-character code of [error-reporting.md](error-reporting.md), so a player's
  report leads to the log line.
- `player`: the uuid, on lines about one player.
- every **Log4j2 ThreadContext (MDC)** entry of the line. Names are sanitized to `[a-zA-Z0-9_]`,
  so `fingerprint.result` becomes `fingerprint_result`. At most 32 fields per line, values cut
  at 1024 characters, and the names above cannot be overwritten.

Examples (Grafana → Explore → Loki):

```logql
{network="surf", server="lobby01", level=~"WARN|ERROR"}
{network="surf"} | error_code="a1b2c3d4"
{network="surf"} | player="5c63e51b-82b1-4222-af0f-66a4c31e36ad"
{network="surf", level="ERROR"} | plugin="surf-core"
sum by (server) (count_over_time({network="surf", level="ERROR"}[5m]))
```

Infrastructure containers shipped by Alloy have `stack="surf-core-infra"`, `container`,
`compose_service`, `compose_project` and, where the line has one, `level`.

## Metrics in Prometheus

### Service discovery

Every server announces its metrics address (`SURF_CORE_METRICS_ADDRESS`) in its server-registry
entry. The microservice serves `GET /monitoring/targets` on its metrics port (same bearer token)
in Prometheus' HTTP SD format: one target group per server, labelled `network`, `platform`,
`server`, `category`. Prometheus scrapes the microservice statically (job
`surf-core-microservice`) and every listed server (job `surf-core`). A new server shows up within
30 seconds without editing anything. A server that shuts down cleanly is removed at once; one
that crashes stays listed for 10 minutes after its last heartbeat (every 30 s), long enough for
the "server down" alert.

Both jobs use `honor_labels: true`: the processes export `network`, `platform`, `server` and
`category` on every series themselves. `instance` is set to the server name.

### Metric reference

Every series carries `network`, `platform`, `server`, `category`. Timers are in seconds with
fixed buckets (`_seconds_bucket`, `_seconds_count`, `_seconds_sum`, `_seconds_max`).

| Metric | Type | Labels | Where | Meaning |
|---|---|---|---|---|
| `surf_core_build` | gauge (1) | `version` | all | surf-core version of the process |
| `surf_core_players_online` | gauge | | all | players on the server; on a proxy: connected through it |
| `surf_core_player_joins_total`, `surf_core_player_quits_total` | counter | | all | joins and quits |
| `surf_core_join_denials_total` | counter | `requirement` | proxy, servers | joins denied by a `JoinRequirement` |
| `surf_core_network_players_online` | gauge | | microservice | network total, from the sessions in Redis |
| `surf_core_unique_players_today` | gauge | | microservice | distinct players today |
| `surf_core_paper_tps` | gauge | `window` = `1m`, `5m`, `15m` | Paper | ticks per second; on Folia of the slowest region (global region and every player's region, sampled once per second) |
| `surf_core_paper_mspt` | gauge | `stat` = `avg`, `p95`, `max` | Paper | milliseconds per tick, last 100 ticks; not on Folia (the API has no region tick times) |
| `surf_core_paper_folia` | gauge (1) | | Folia | present only on Folia servers; on them `surf_core_paper_tps` also has `window="now"` (slowest region, last second) |
| `surf_core_world_chunks_loaded`, `surf_core_world_entities`, `surf_core_world_players` | gauge | `world` | Paper | per world (`worldMetrics`) |
| `surf_core_minestom_tick_seconds` | timer | | Minestom | tick duration |
| `surf_core_minestom_tick_last_milliseconds` | gauge | | Minestom | duration of the last tick |
| `surf_core_proxy_backend_players` | gauge | `backend` | Velocity | players per backend server |
| `surf_core_rpc_client_seconds` | timer | `service`, `method`, `outcome` = `success`, `failure` | servers, proxies | RPC calls to the microservice (round trip) |
| `surf_core_rpc_server_seconds` | timer | `service`, `method`, `outcome` | microservice | RPC handling |
| `surf_core_change_events_total` | counter | `type` | all | change-bus events |
| `surf_core_config_reloads_total` | counter | `feature` | all | config reloads |
| `surf_core_translation_reloads_total` | counter | | all | translation reloads |
| `surf_core_feature_enabled` | gauge 0/1 | `feature` | all | feature switch state |
| `surf_core_errors_captured_total` | counter | `plugin`, `capture` | all | errors captured by error reporting |
| `surf_core_log_lines_shipped_total`, `surf_core_log_lines_dropped_total` | counter | | all | log lines pushed / dropped |
| `surf_core_log_push_failures_total` | counter | | all | failed pushes to Loki |
| `surf_core_log_buffer_lines` | gauge | | all | lines waiting to be pushed |
| `surf_core_queue_length` | gauge | `queue` | queue | players waiting |
| `surf_core_queue_transfers_total` | counter | `queue`, `result` (`success`, `failure`, `skipped`) | proxy | transfer attempts |
| `surf_core_queue_wait_seconds` | timer | `queue` | proxy | time in the queue until a successful transfer |
| `surf_core_proxy_server_switches_total` | counter | `backend` | Velocity | server switches (connections with a previous server) |
| `surf_core_chat_messages_total`, `surf_core_chat_messages_moderated_total` | counter | | chat | messages sent / moderated |
| `surf_core_chat_messages_blocked_total` | counter | `reason` | chat | messages blocked |
| `surf_core_friend_actions_total`, `surf_core_clan_actions_total` | counter | `action` | microservice | successful friend/clan RPC calls (`FeatureMetrics.RPC_ACTIONS`) |
| `surf_core_vanished_players` | gauge | | vanish | vanished players |
| `surf_core_essentials_commands_total` | counter | `command` | essentials | command usage |
| `surf_core_redis_connected`, `surf_core_rabbitmq_connected` | gauge 0/1 | | microservice | connection state |
| `surf_core_db_pool_connections` | gauge | `state` = `acquired`, `idle`, `pending` | microservice | R2DBC connection pool (the microservice has no Hikari) |
| `surf_core_db_pool_max` | gauge | | microservice | pool size |
| `jvm_memory_used_bytes`, `jvm_memory_max_bytes` | gauge | `area`, `id` | all | JVM memory (Micrometer binders) |
| `jvm_gc_pause_seconds` | timer | `action`, `cause`, `gc` | all | GC pauses |
| `jvm_gc_memory_allocated_bytes_total` | counter | | all | allocation |
| `jvm_threads_live_threads`, `jvm_threads_states_threads` | gauge | `state` | all | threads |
| `jvm_classes_loaded_classes` | gauge | | all | loaded classes |
| `process_cpu_usage`, `system_cpu_usage` | gauge | | all | CPU (0..1) |
| `process_uptime_seconds` | gauge | | all | uptime |

## Dashboards

Provisioned into the Grafana folder **surf-core** from `infra/monitoring/grafana/dashboards`
(`allowUiUpdates: false`: change them in the repository; Grafana reloads the files every minute).
Every dashboard has the variable `network`.

| Dashboard (uid) | Variables | Content |
|---|---|---|
| Network (`surf-core-network`) | | players online (stacked by server, network total), unique players today, joins/quits, denials by requirement, servers up/down, errors per minute, microservice up, RPC rate and failure ratio, versions |
| Server (`surf-core-server`) | `server` (multi) | players, TPS, MSPT avg/p95, Minestom tick time, chunks and entities per world, heap, GC, CPU, threads, errors by plugin, disabled features, logs |
| Folia (`surf-core-folia`) | `server` (multi, only Folia servers) | TPS of the slowest region (now, 1m, 15m), players, up, chunks and entities per world, heap, GC, CPU, errors by plugin, logs |
| Proxy (`surf-core-proxy`) | `proxy` (multi) | players connected and per backend, logins and quits, denials, queue transfers, RPC calls, heap, CPU, warnings |
| Queue (`surf-core-queue`) | `queue` (multi) | players waiting, length, wait p50/p95, transfer rate and results |
| Microservice and RPC (`surf-core-microservice-rpc`) | | calls/s, p95 latency and failures by service and method (handling and calling side), DB pool, change-bus events, config/translation reloads, Redis/RabbitMQ, JVM |
| Logs and errors (`surf-core-logs-errors`) | `server`, `error_code`, `player` | log volume by level and server, error lines with `plugin` and `error_code`, search by error code or player uuid, errors by plugin and hook, log shipping and buffer |

To find a player's error report: open "Logs and errors", type the code into *Error code*
(a prefix is enough), the line and its stack trace show up in the search panel.

## Alerts

Prometheus rules in `infra/monitoring/prometheus/rules`, sent by Alertmanager to the Discord
webhook, grouped by alert name, network and server (one message per server), repeated every 4
hours while firing, with a "resolved" message at the end.

| Alert | Condition | Severity |
|---|---|---|
| `SurfCoreServerDown` | `up{job="surf-core"} == 0` for 2 minutes (in the registry but not answering) | critical |
| `SurfCoreMicroserviceDown` | `up{job="surf-core-microservice"} == 0` for 1 minute | critical |
| `SurfCoreRedisDisconnected`, `SurfCoreRabbitMqDisconnected` | microservice disconnected for 2 minutes | critical |
| `SurfCoreLowTps` | `surf_core_paper_tps{window="1m"} < 15` for 5 minutes | warning |
| `SurfCoreSlowMinestomTicks` | Minestom tick p95 above 50 ms for 5 minutes | warning |
| `SurfCoreErrorRateHigh` | more than 1 captured error per second on a server for 5 minutes | warning |
| `SurfCoreErrorRateSpike` | error rate above 5× the server's 1-hour average (and above 0.1/s) for 5 minutes | warning |
| `SurfCoreRpcFailures` | more than 5 % of a server's calls to a service fail for 10 minutes | warning |
| `SurfCoreQueueStuck` | players waiting in a queue and no successful transfer for 5 minutes | warning |
| `SurfCoreLogLinesDropped` | a server dropped log lines in the last 5 minutes | warning |
| `MonitoringTargetDown`, `SurfCoreTargetsMissing`, `PrometheusServiceDiscoveryFailing`, `PrometheusRuleEvaluationFailures`, `PrometheusNotificationsFailing`, `AlertmanagerNotificationsFailing`, `LokiDiscardingLines` | health of the stack itself | warning / critical |

While a server is down, its warnings are inhibited; while the microservice is down, the RPC and
service-discovery alerts are.

## Test network

`docker/test-network/compose.monitoring.yml` adds Prometheus, Loki and Grafana (memory-limited,
no Alertmanager, no Alloy) to the local test network and sets the variables above on every
surf-core service, see [its README](../docker/test-network/README.md#monitoring-prometheus-loki-grafana).

## Adding a metric and a panel

1. **Define the metric** next to the others: generic ones (players, errors, log shipping, RPC)
   in `dev.slne.surf.monitoring.metrics.SurfMetrics` of the monitoring module, surf-core feature
   and internal ones in `dev.slne.surf.core.core.common.monitoring.FeatureMetrics`. Name it `surf_core_<feature>_<what>` in Micrometer's dotted form
   (`surf.core.<feature>.<what>`), with a unit suffix where it has one (`_seconds`, `_bytes`);
   counters end in `_total` in Prometheus automatically. The common tags `network`, `platform`,
   `server`, `category` are added by the registry; do not add them yourself.
2. **Record it with one line** in the feature code (a counter increment, a timer around the call,
   a gauge registered once); no metric logic in the feature itself. Look at an existing metric of
   the same kind in the metrics object for the exact call.
3. **Keep cardinality low.** Labels take a small, fixed set of values: feature names, results,
   service and method names, world names. Never a player uuid or name, a free-text message, an
   error code or a timestamp: every distinct value is a new time series on every server. Use
   the Loki structured metadata for those.
4. **Add a panel** to the fitting dashboard JSON in `infra/monitoring/grafana/dashboards`: copy a
   panel of the same type, give it the next free `id`, a `gridPos` below the existing panels,
   targets with `refId` and the datasource by uid (`{"type": "prometheus", "uid": "prometheus"}`),
   and filter by `network="$network"` (and `server=~"$server"` where the dashboard has it). Use
   `rate(...[$__rate_interval])` for counters and `histogram_quantile(0.95, sum by (le, …) (rate(..._bucket[$__rate_interval])))`
   for timers. Check it with the test network overlay, then commit the JSON.
5. **Alert on it** if it needs attention at night: a rule in `prometheus/rules/surf-core.yml`
   with a `severity` label and `summary`/`description` annotations that name the server.
6. Add the metric to the table above.

## Using it from your plugin

Any plugin on a server running surf-core can put its own numbers into Prometheus and its own
events into Loki and build Grafana dashboards from them. It needs no configuration: the plugin
compiles against surf-core's API (`surf-core-api-common` brings `dev.slne.surf.monitoring.api`)
and the server provides the rest. The API **never throws**, also not while monitoring is
switched off on that server or not configured (the calls then do nothing). That is unlike
surf-core's feature APIs, because the callers are third-party plugins.

- **Metrics** land in the server's `/metrics` as `surf_<plugin>_<name>`. They carry the server's
  common tags (`network`, `platform`, `server`, `category`) and `plugin`. The prefix is the plugin
  name in lower case, without a leading `surf-` and a trailing platform: `surf-fingerprint-paper`
  becomes `surf_fingerprint_…`.
  - Counters get `_total`; timers get `_seconds_count/_sum/_max/_bucket` with buckets from 1 ms
    to 10 s.
  - Tags are `key, value` pairs with a small fixed set of values.
  - One plugin may create at most 500 distinct meters (name and tag values); more are ignored,
    with one warning.
- **Events** are INFO log lines `<name> key=value …` in Loki. `plugin`, `event` and every field
  are structured metadata. Player uuids and other high-cardinality values belong here, never into
  metric tags.
- **Your own log lines** already carry `plugin`. Fields put into the Log4j2 `ThreadContext`
  become metadata too.

### Example: a fingerprint check

```kotlin
import dev.slne.surf.monitoring.api.SurfMonitoring
import dev.slne.surf.monitoring.api.time

object FingerprintMetrics {
    // Once, e.g. in a top-level object: keep the handle and the meters.
    private val monitoring = SurfMonitoring.plugin("surf-fingerprint-paper")
    private val success = monitoring.counter("checks", "result", "success")
    private val failure = monitoring.counter("checks", "result", "failure")
    private val duration = monitoring.timer("check")

    fun <T> timed(block: () -> T): T = duration.time(block)

    fun checked(player: UUID, ok: Boolean, reason: String?) {
        (if (ok) success else failure).increment()
        monitoring.event(
            "fingerprint.checked",
            mapOf("result" to if (ok) "success" else "failure", "reason" to reason, "player" to player),
        )
    }
}
```

Java plugins call the same API (`SurfMonitoring.plugin("…").counter("checks", "result", "success").increment()`).
Logging with the ThreadContext works without the API:

```java
try (var ignored = CloseableThreadContext.put("fingerprint.result", "failure")) {
    getSLF4JLogger().warn("Fingerprint check of {} failed", player.getName());
}
```

Queries for the panels:

```promql
# checks per minute by result, network-wide
sum by (result) (rate(surf_fingerprint_checks_total{network="$network"}[$__rate_interval])) * 60
# failure ratio per server
sum by (server) (rate(surf_fingerprint_checks_total{network="$network", result="failure"}[5m]))
  / sum by (server) (rate(surf_fingerprint_checks_total{network="$network"}[5m]))
# p95 check duration
histogram_quantile(0.95, sum by (le) (rate(surf_fingerprint_check_seconds_bucket{network="$network"}[$__rate_interval])))
```

```logql
# the failed checks with their reason and player
{network="$network"} | event="fingerprint.checked" | result="failure"
# failures per reason over time
sum by (reason) (count_over_time({network="$network"} | event="fingerprint.checked" | result="failure" [5m]))
# everything the plugin logged at WARN or above
{network="$network", level=~"WARN|ERROR"} | plugin="surf-fingerprint-paper"
```

A dashboard of your own goes into Grafana's "General" folder (or, for a network-wide one, as JSON
next to the others in `infra/monitoring/grafana/dashboards`). A minimal panel pair:

```json
{
  "uid": "surf-fingerprint",
  "title": "Fingerprint",
  "schemaVersion": 41,
  "templating": { "list": [
    { "name": "network", "type": "query", "datasource": { "type": "prometheus", "uid": "prometheus" },
      "query": { "query": "label_values(up, network)", "refId": "network" }, "refresh": 1 }
  ] },
  "panels": [
    { "id": 1, "type": "timeseries", "title": "Checks per minute",
      "gridPos": { "x": 0, "y": 0, "w": 12, "h": 8 },
      "datasource": { "type": "prometheus", "uid": "prometheus" },
      "targets": [ { "refId": "A", "legendFormat": "{{result}}",
        "expr": "sum by (result) (rate(surf_fingerprint_checks_total{network=\"$network\"}[$__rate_interval])) * 60" } ] },
    { "id": 2, "type": "logs", "title": "Failed checks",
      "gridPos": { "x": 12, "y": 0, "w": 12, "h": 8 },
      "datasource": { "type": "loki", "uid": "loki" },
      "targets": [ { "refId": "A",
        "expr": "{network=\"$network\"} | event=\"fingerprint.checked\" | result=\"failure\"" } ] }
  ]
}
```
