#!/usr/bin/env bash
# Error reporting test on the test network (docs/error-reporting.md).
#
# Needs paper + error-capture running with compose.error-reporting.yml and the dummy plugin in
# plugins/paper. Set COMPOSE_PROJECT_NAME when the network runs under another project name.
#
#   1. a listener, a scheduled task and a thread of the dummy plugin throw; each event must arrive
#      at the fake Sentry endpoint, attributed to the dummy plugin (plugin tag "ErrorDummy");
#   2. the endpoint is stopped, the task throws again: the event must wait in surf-core's disk
#      cache and arrive after the endpoint is started again.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$HERE"
COMPOSE=(docker compose -f compose.yml -f compose.error-reporting.yml)
CAPTURES=data/error-capture/envelopes.jsonl
RUN="$(date +%s)"
CACHE=/data/plugins/surf-core-paper/sentry-cache

rcon() { "${COMPOSE[@]}" exec -T paper rcon-cli "$@" >/dev/null; }

# await <marker> <seconds>: prints the envelope line that contains the marker
await() {
    local marker=$1 seconds=$2
    for _ in $(seq 1 "$seconds"); do
        if [[ -f "$CAPTURES" ]] && grep -q "$marker" "$CAPTURES"; then
            grep "$marker" "$CAPTURES" | head -1
            return 0
        fi
        sleep 1
    done
    return 1
}

# check <marker> <capture>: the event arrived with the dummy plugin as cause and the capture tag
check() {
    local marker=$1 capture=$2 line
    if ! line=$(await "$marker" 30); then
        echo "FAIL  $marker did not arrive"
        exit 1
    fi
    for expected in '\"plugin\":\"ErrorDummy\"' "\\\"capture\\\":\\\"$capture\\\"" '\"code\":\"'; do
        if ! grep -q "$expected" <<<"$line"; then
            echo "FAIL  $marker: missing $expected"
            exit 1
        fi
    done
    echo "ok    $marker arrived (plugin ErrorDummy, capture $capture)"
}

"${COMPOSE[@]}" start error-capture >/dev/null

rcon errordummy listener "listener-$RUN"
rcon errordummy task "task-$RUN"
rcon errordummy thread "thread-$RUN"
check "listener-$RUN" listener
check "task-$RUN" task
check "thread-$RUN" uncaught

echo "..    stopping the endpoint (GlitchTip down)"
"${COMPOSE[@]}" stop error-capture >/dev/null
rcon errordummy task "outage-$RUN"
for _ in $(seq 1 30); do
    if "${COMPOSE[@]}" exec -T paper sh -c "grep -rl 'outage-$RUN' $CACHE" >/dev/null 2>&1; then
        break
    fi
    sleep 1
done
if ! "${COMPOSE[@]}" exec -T paper sh -c "grep -rl 'outage-$RUN' $CACHE" >/dev/null 2>&1; then
    echo "FAIL  the event of the outage is not in the disk cache"
    exit 1
fi
echo "ok    outage-$RUN waits in the disk cache"
if grep -q "outage-$RUN" "$CAPTURES" 2>/dev/null; then
    echo "FAIL  outage-$RUN arrived although the endpoint was down"
    exit 1
fi

echo "..    starting the endpoint again"
"${COMPOSE[@]}" start error-capture >/dev/null
check "outage-$RUN" task
echo "PASS"
