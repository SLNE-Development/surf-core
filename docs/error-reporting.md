# Error reporting

surf-core captures every error on a server — of surf-core **and of every other plugin** — and sends
it to [GlitchTip](https://glitchtip.com) (or any server that speaks the Sentry protocol). GlitchTip
stores, groups, alerts and shows them; surf-core only captures and enriches. There are no error
tables in our database and no in-game error command (merge plan §10).

## Setup

| Environment variable | Where | Meaning |
|---|---|---|
| `SURF_CORE_SENTRY_DSN` | every Paper, Velocity, Minestom server and the microservice | DSN of the GlitchTip project (*Project settings → Client keys*). **Not set: nothing is sent**, errors are only logged (with a code). |
| `SURF_CORE_SENTRY_ENVIRONMENT` | same | `environment` of the events, default `production` (e.g. `staging`, `test`). |
| `SURF_CORE_SERVER_NAME` | microservice | `server` tag of the microservice, default `microservice`. Plugins use their surf-core server name. |
| `SURF_CORE_SENTRY_RETRY_SECONDS` | every server and the microservice | how often events cached during an outage are retried, default `60`. |
| `SURF_CORE_SENTRY_DEBUG` | every server and the microservice | `true` prints the SDK's own diagnostics to stdout. |

These stay environment variables and are not in the config store
([config-store.md](config-store.md)): error reporting starts before anything else, before
RabbitMQ and the config store, so it can capture their startup failures too; the microservice,
which owns the store, reports the same way.

GlitchTip itself: one project for the whole network is enough (the tags tell servers and plugins
apart). Set up alerts there (e.g. "new issue" to a Discord webhook).

The SDK is the Sentry Java SDK, shaded into the surf-core jars and relocated to
`dev.slne.surf.core.libs.sentry`, so it cannot clash with another plugin's Sentry.

### Outages

Every event is written to a disk cache in the plugin folder (`plugins/surf-core-<platform>/sentry-cache/`,
`config/sentry-cache/` in the microservice) before it is sent and deleted once GlitchTip accepted it.
While GlitchTip is unreachable the events stay there and are retried every
`SURF_CORE_SENTRY_RETRY_SECONDS` and at the next start, so a code a player got during an outage
still turns up in GlitchTip later. At most 200 events are kept.

## What is captured

The hooks are installed as early as possible (Paper: plugin bootstrap; Velocity: plugin
construction; Minestom: `onLoad`; microservice: construction) and are **server-wide**:

| Hook | Catches | `capture` tag |
|---|---|---|
| Log4j2 appender on the root logger (all three platforms and the microservice log through Log4j2) | everything logged at ERROR or above **with a throwable**: "Could not pass event …" (listeners), "… generated an exception while executing task …" (scheduler), "Command exception: /…", mccoroutine's log, any plugin's own `logger.error(…, e)` | `listener`, `task`, `command` (recognised from the log text) or `log` |
| `Thread.setDefaultUncaughtExceptionHandler`, chained to the previous handler | threads dying of an exception | `uncaught` |
| mccoroutine's `MCCoroutineExceptionEvent` (Paper, Velocity) | failing coroutines of any plugin's mccoroutine scope | `coroutine` |
| Minestom's `ExceptionManager`, chained | Minestom listeners, tasks, packet handlers | `server` |
| `SurfErrorReporter.coroutineHandler(feature)` in surf-core's own scopes | surf-core coroutines | `coroutine` |
| surf-core's suspending command executors (`anyExecutorSuspend`/`playerExecutorSuspend` of every platform) | unexpected exceptions in surf-core commands; the sender gets the code | `command` |
| `registerReportedRpcService` (microservice) | failing RPC endpoints, also after a suspension | `rpc` |
| surf-core's four connection failures | see [Codes](#codes) | `connection` |

The same throwable is reported once, even if it passes several hooks (a wrapper reports it and logs
it; Paper wraps a listener failure in an `EventException`): the first hook wins, later ones see it
(or one of its causes) as already reported. Error storms are cut to 20 events per fingerprint and
minute. Command and connection failures, which a player can repeat at will, are cut to 5 per
fingerprint and player and minute; a repeat that is not sent gets the code of the event that was
sent in that minute, so the code the player sees can always be found.

### What is not sent

Restarts of a server, RabbitMQ or Redis cause errors that say nothing about a bug. `ErrorNoise`
drops them before they reach GlitchTip; they stay in the server log and in Loki and still count in
`surf_core_errors_captured_total`:

| Dropped | Condition |
|---|---|
| Lost connections: the deepest cause is a refused, reset or closed connection, a Netty read timeout, a Lettuce command timeout or Redisson's `PING` timeout | only `capture` `log` and `task`, and only while no plugin's own code is on the stack (the framework plugins and Velocity-CTD itself do not count) and the log line is not about a plugin being enabled or loaded |
| Coroutines outliving their plugin at shutdown: "MCCoroutine-… is closed", "… new coroutine session while being disabled", a logged cancellation (not a coroutine timeout) | every `capture` except `command`, `connection` and `rpc` |

A lost connection that fails a command, an RPC call, a login or a plugin's own code is therefore
still sent. A service that stays unreachable no longer shows up through its reconnect loop, so
alert on that with the metrics, not with GlitchTip.

## Tags

| Tag | Content |
|---|---|
| `plugin` | the plugin that caused it: the first stack frame (deepest cause first) whose class a plugin's class loader **defined**. Framework plugins that only run other plugins' code (surf-api, CommandAPI, surf-rabbitmq, surf-redis, packetevents) are blamed only when no other plugin is on the stack. `unknown` if no plugin is involved (server code). |
| `plugin.entrypoint` | the last plugin on the stack (whose listener/task/command started the call chain) |
| `plugin.reported` | the plugin the server named in its log line ("Could not pass event X to **dummy**") |
| `feature` | surf-core feature from the package (`dev.slne.surf.core.<layer>.<feature>`), if surf-core code is involved |
| `capture` | which hook caught it (table above) |
| `server`, `server.category` | surf-core server name and category |
| `platform` | `paper`, `velocity`, `minestom`, `microservice` |
| `thread` | thread name |
| `player.uuid`, `player.name` (+ Sentry user) | when known: command sender, kicked player, a player among the log parameters |
| `command`, `event`, `task`, `coroutine`, `rpc.service`, `rpc.method` | details of the capture |
| `code` | the code the player saw |

`release` is `surf-core@<version>`.

**Grouping**: the fingerprint is the exception type plus the first five frames of the causing code
(plugin frames from the causing frame on; the server's event bus, scheduler and reflection frames
in between are left out), without line numbers and compiler counters of lambdas and anonymous
classes. A rebuild that shifts lines does not split an issue; a different cause does.

## Codes

The code a player sees is the **first eight characters of the event id**, upper case
(`ABCD1234`). Staff search for it in GlitchTip with `code:ABCD1234` (tag) or by the event id prefix
(lower case).

Where players see one:

- **Unexpected exception in a surf-core command**: "Interner Fehler, Code ABCD1234" instead of the
  platform's generic error. Suspending executors answer through surf-core's wrapper. Failures of
  synchronous executors are captured from the server's command failure log line; when the sender
  can be matched (Paper: the command the player started on that thread just before; Velocity: a
  player among the log parameters) they get the same message next to the server's own.
- **Connection failures** (the player is kicked with the code): Velocity login timeout, kicked from
  the target server while connecting, stale session while connecting to the initial server; Paper
  and Minestom could not verify the player state. These used to go through `SurfPlayerErrorService`
  and the `surf_player_errros` table (removed; the table is dropped after the cutover, see
  [deployment-checklist.md](deployment-checklist.md)).

Without a DSN the code still exists; it is in the server log next to the error.

The command answer is the translation key `error.command.internal` (placeholder `{code}`, hover
`error.command.internal-hover`; `core-common/src/main/resources/i18n/error/{de,en}.yml`, see
[translations.md](translations.md)), rendered in the sender's language (`ErrorMessages` in
core-client). The kick screens of the connection failures belong to the connection feature and
are still German; they are converted with it in phase C.

## For feature code

```kotlin
// report and get a code
val code = SurfErrorReporter.report(exception, Capture.TASK, ErrorDetails(feature = "tab"))

// a coroutine scope of a feature
val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + SurfErrorReporter.coroutineHandler("tab"))

// an RPC service in the microservice
rabbit.registerReportedRpcService<TabRpcService>(TabRpcServiceImpl)
```

Exceptions that are simply logged at ERROR with the throwable are captured anyway.

## Testing locally

Unit tests (module `monitoring`, `dev.slne.surf.monitoring.error`) run the real SDK against an
in-process fake endpoint, including an outage. On the test network
([docker/test-network](../docker/test-network/README.md)):

```bash
cd docker/test-network
../../gradlew -p ../../test/error-dummy-plugin jar
cp ../../test/error-dummy-plugin/build/libs/surf-error-dummy.jar plugins/paper/
docker compose -f compose.yml -f compose.error-reporting.yml up -d paper error-capture
bash error-capture/run-test.sh
```

`run-test.sh` lets a listener, a scheduled task and a thread of the dummy plugin throw and checks
that each event arrives tagged `plugin: ErrorDummy` with the right `capture`; then it stops the
endpoint, lets the task throw again, checks the event waits in the disk cache, starts the endpoint
and checks the event arrives. Manually: `docker compose exec paper rcon-cli errordummy
listener|task|thread <marker>`.

`compose.error-reporting.yml` adds `error-capture` (a tiny Python server that writes every envelope
to `data/error-capture/envelopes.jsonl` and `envelopes.raw`) and the DSN pointing at it; the dummy
plugin (`test/error-dummy-plugin`) knows nothing about surf-core. Point `SURF_CORE_SENTRY_DSN` at a real
GlitchTip project to see the events there instead.
