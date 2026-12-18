# Launcher (`surf-core-launcher-server`)

The launcher is an optional wrapper process around a Paper, Velocity or Minestom server. It starts
the server, forwards its console, announces start/online/crash/reachability to the network over
Redis, and keeps the surf plugins up to date. The server runs exactly as without it; nothing in
the plugins needs the launcher.

```
java -jar surf-core-launcher-server-<version>-all.jar
```

Run it in the server's working directory (the folder with `plugins/`). Console input goes straight
to the server (stdin is inherited).

## Start and stop

1. Install the updates an earlier run staged in `plugins/.staged/` (local files only, see
   [Updates](#updates)). No network access happens on the start path.
2. Start the server with the configured command. The server process gets the environment
   variable `SURF_LAUNCHED_BY_CORE=true` and, if the command starts with `java`, also
   `-DLAUNCHED_BY_CORE`. The variables `SURF_GITHUB_TOKEN` and `SURF_GITHUB_TOKEN_FILE` are removed
   from its environment.
3. Connect to Redis in the background (see [Notifications](#notifications)).
4. The server counts as online at the first console line matching `started-message` or the
   platform's `Done (…s)!` line (Paper and Velocity), or at the first answered status ping,
   whichever comes first. The update check runs then, at the latest two minutes after the start.

If the launcher has no way to tell "online" (no `started-message`, no platform line as on
Minestom, and no ping port), it does not set the launch marker: the plugin then announces start
and online itself, and the launcher publishes neither.

Stopping:

- `stop`/`end` on the console, or the server exiting by itself: the launcher exits with the
  server's exit code. A non-zero code that the launcher did not cause is reported as `CRASHED`.
- SIGTERM to the launcher (`docker stop`, host restart, `kill <launcher pid>`): the launcher sends
  SIGTERM to the server first, waits `stop-timeout-seconds` (default 45) and kills it only after
  that. Then it closes Redis. Give the container a stop grace period above that timeout.

## Configuration: `core-launcher-config.yml`

The file is created with defaults on the first start. Keys:

| Key | Default | Meaning |
|---|---|---|
| `server-startup-command` | `java -jar server.jar --nogui` | Command line, split like a shell does: quotes group (also inside a word, `-Dkey="a b"`), `\` escapes. `${NAME}` is replaced with the environment variable `NAME`, e.g. `-Xmx${SERVER_MEMORY}M`. |
| `server-startup-arguments` | `[]` | The command as a YAML list; wins over `server-startup-command` when not empty. |
| `platform` | `auto` | `paper`, `velocity`, `minestom`, or `auto` (looks at `plugins/surf-core-*`, `plugins/surf-redis-*`, then the jars' descriptors). |
| `started-message` | empty | Text of a console line that marks the server as started (case-insensitive, used once), in addition to the platform's own line. |
| `stop-timeout-seconds` | `45` | Time the server gets to stop after SIGTERM to the launcher. |
| `ping.enabled` | `true` | Status pings for UNREACHABLE/REACHABLE. |
| `ping.host` | empty | Empty: `SERVER_IP` (unless `0.0.0.0`), else `127.0.0.1`. |
| `ping.port` | `0` | `0`: `SERVER_PORT`; without either the pinger is off. |
| `ping.interval-seconds`, `ping.timeout-millis` | `3`, `1500` | |
| `ping.failure-threshold` | `3` | Failed pings in a row before UNREACHABLE is reported. |
| `auto-update-surf-plugins` | `true` | Updater on/off (staging and installing). |
| `auto-update-ignored-plugins` | `[surf-example-paper]` | Plugin ids the updater leaves alone. |
| `updates.manifest` | empty | Path or `https://` URL of the plugin manifest, see below. |
| `updates.allow-major-updates` | `false` | Without a manifest: also take a newer major version. |
| `updates.check-interval-minutes` | `0` | `0` checks once after each start; otherwise repeatedly while the server runs. |
| `updates.request-timeout-seconds` | `20` | Timeout of one GitHub API request (and of loading the manifest). |
| `updates.download-timeout-seconds` | `300` | Timeout of one jar download. |
| `updates.backup-retention` | `1` | Replaced jars kept in `plugins/.old/` per plugin. |
| `log-github-release-fetch-failures` | `false` | Also print the updater's diagnostics and stack traces. |

**Not in this file:**

- The server identity. The launcher reads `server-name` from the surf-core plugin's
  `plugins/surf-core-<platform>/config.yml`, the same file the plugin registers the server with.
  As long as that file is missing or the name is `unknown`, the launcher publishes nothing.
- The GitHub token. `personal-access-token` (older launchers) is ignored with a warning (remove it from the file); the file
  lies in the server folder (panel file manager, SFTP, backups).

## Environment

| Variable | Used for |
|---|---|
| `SURF_GITHUB_TOKEN` | GitHub token for the updater (optional). A fine-grained token with "Contents: read" on the surf repositories is enough. |
| `SURF_GITHUB_TOKEN_FILE` | Path of a file holding the token (keep it outside the server folder, mode `0600`); used when `SURF_GITHUB_TOKEN` is not set. |
| `SERVER_PORT`, `SERVER_IP` | Ping target when `ping.port`/`ping.host` are not set (Pterodactyl sets both). |
| anything | `${NAME}` placeholders in the startup command. |

Without a token the updater still works for public repositories (60 API requests per hour per IP;
release lookups are conditional, an unchanged release costs nothing).

## Notifications

The launcher publishes on Redis, using the surf-redis config of the platform's surf-redis plugin
(`plugins/surf-redis-<platform>/`):

| Event | When |
|---|---|
| `ServerLifecycleRedisEvent(STARTING)` (plugins fire `SurfServerStartEvent`) | Right after the server process started. |
| `ServerLifecycleRedisEvent(ONLINE)` (plugins fire `SurfServerOnlineEvent`) | Once, when the server is online (see above). |
| `ServiceStatusRedisEvent(CRASHED)` | The server exited with a non-zero code the launcher did not cause. |
| `ServiceStatusRedisEvent(UNREACHABLE)` | `ping.failure-threshold` failed pings in a row (once per outage). |
| `ServiceStatusRedisEvent(REACHABLE)` | The first answered ping after UNREACHABLE. |

The plugins do not fire start themselves when `SURF_LAUNCHED_BY_CORE` or `-DLAUNCHED_BY_CORE` is
set (`LauncherConstants.isLaunchedByCore()`). Paper also leaves online to the launcher in both
cases. Velocity and Minestom leave online to the launcher only when `SURF_LAUNCHED_BY_CORE` is set
(`LauncherConstants.launcherAnnouncesOnline()`): older launchers set only `-DLAUNCHED_BY_CORE` and
detect "online" only by Paper's `For help, type "help"` line, so under them these plugins keep
announcing online themselves. Redis is optional: on a
fresh server the launcher waits until the surf-redis plugin created its folder; if Redis cannot be
reached, the server runs without notifications. Proxies older than this version cannot decode
`REACHABLE`; update the Velocity plugin together with the launcher.

## Updates

Checks and downloads happen **while the server runs**; the next start installs what was found.

1. After the server is online, the launcher scans the top level of `plugins/` (Paper/Bukkit,
   Velocity and Minestom descriptors).
2. For each plugin it determines the target version:
   - **With a manifest** (`updates.manifest`): exactly the listed version, also an older one
     (rollback). Listed plugins with `platform` set to this server's platform are installed when
     missing. Unlisted plugins are left alone, and so are plugins in
     `auto-update-ignored-plugins` and ids installed in more than one jar, also when the manifest
     lists them with a `platform` (no second jar with the same id is ever installed). If the manifest cannot be loaded, nothing is
     updated (no fallback to "latest").
   - **Without**: the latest GitHub release, but only if it is newer, of the same Minecraft line
     (`<mc>-<version>` tags such as `1.21.11-2.77.0` are a line of their own) and of the same major
     version (unless `updates.allow-major-updates`).
3. Repository: the manifest's `repository`, else a `https://github.com/SLNE-Development/<repo>`
   URL in the descriptor (`website`/`url`), else the naming convention `surf-<name>-<platform>` →
   `SLNE-Development/surf-<name>` with asset prefix `surf-<name>-<platform>` (exceptions:
   `surf-paper-api`/`surf-api-velocity` → `surf-api`, assets `surf-api-<platform>-server-…`).
   Ids that do not start with `surf-` are not looked up.
4. The asset `<prefix>-<version>-all.jar` (else `<prefix>-<version>.jar`, else a unique
   `<prefix>-<version>-<classifier>.jar`) is downloaded to `plugins/.staged/<id>.download`, forced
   to disk and verified: size, SHA-256 (the manifest's `sha256`, else the release's `digest`),
   readable jar, descriptor id = plugin id, descriptor version = target version, same platform,
   and without a manifest the same Paper `api-version` as the installed jar. Then it becomes
   `plugins/.staged/<id>.jar` with the journal entry `plugins/.staged/<id>.update.json`.
5. On the next start each journal entry is replayed: checksum again, copy of the old jar to
   `plugins/.old/`, atomic move of the new jar into `plugins/`, removal of the old jar, removal of
   the entry. Every step is idempotent; a crash in between is finished by the next start, so there
   is never more than one jar per plugin id.

A staged update is only installed if it is still wanted:

- Each check drops the staged updates of plugins it does not consider: plugins in
  `auto-update-ignored-plugins`, plugins no longer installed, plugins the manifest does not (or no
  longer) list, plugins without a repository. A plugin whose GitHub lookup or download fails keeps
  its staged update.
- If the configured manifest cannot be loaded, every staged update is dropped (nothing is
  confirmed as a target); the next successful check stages again.
- On the start, an entry is dropped instead of installed when its plugin is now in
  `auto-update-ignored-plugins` or when it was staged under another update configuration
  (`updates.manifest` changed, or `updates.allow-major-updates` without a manifest). Config changes
  take effect on a restart, so this check runs before the new configuration's first update check.

`plugins/.staged/github-cache.json` holds the ETags of the release lookups. The former
`plugins/.last-updates` (cooldown) is no longer used and can be deleted.

### Manifest

YAML or JSON, a local file or an `https://` URL (fetched without credentials). A rollout of a new
version is a change of this file; every server installs it on its next restart.

```yaml
plugins:
  surf-core-paper:
    version: 3.0.10
    sha256: 9f2c…                              # optional; else the release digest is checked
    repository: SLNE-Development/surf-core     # optional
    asset: surf-core-paper-3.0.10-all.jar      # optional
    tag: v3.0.10                               # optional; else v<version>, then <version>
    platform: paper                            # optional; set: install when missing on paper
  surf-core-velocity:
    version: 3.0.10
    platform: velocity
  surf-redis-paper: 1.12.1                     # short form
```

The surf-core rule "every server of the network runs the same version" (see
[protocol.md](protocol.md)) needs a manifest: without one each server updates on its own restart.

## Troubleshooting

| Symptom | Cause |
|---|---|
| `No server-name in plugins/surf-core-…/config.yml yet` | First start, or the name is `unknown`: no notifications until it is set. |
| `Waiting for the surf-redis plugin folder` | The surf-redis plugin has not run yet; notifications start once its folder exists. |
| `Could not detect the server platform` | Set `platform:` explicitly. |
| `No ping port` | Neither `ping.port` nor `SERVER_PORT`: no UNREACHABLE/REACHABLE, and online only via the console line. |
| `Skipped …: … is for Minecraft …` / `… new major version` | Without a manifest the launcher does not cross lines or majors; pin the version in the manifest. |
| `Skipped …: no matching asset` | The release has no jar with the expected name; set `asset` in the manifest. |
| `Failed …: operation=validation` | The download did not match its checksum, id, version, platform or `api-version`; nothing was changed. |
| `http=403`/`429` with `rate-limit=remaining=0` | GitHub rate limit; set a token or wait for the reset. |
