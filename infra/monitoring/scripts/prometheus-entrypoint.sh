#!/bin/sh
# Entrypoint of the prometheus service (compose.yml and compose.coolify.yml).
#
# Prometheus cannot read environment variables in its configuration, so this script writes the
# bearer token to /tmp/metrics-token (read through credentials_file) and renders the template
# /etc/prometheus/prometheus.yml into /tmp/prometheus.yml with the microservice target and the
# network name filled in. No secret ends up in a file of the repository.
#
# Environment: METRICS_TOKEN, MICROSERVICE_TARGET, NETWORK, PROMETHEUS_RETENTION.
set -eu
umask 077

: "${METRICS_TOKEN:?METRICS_TOKEN is not set}"
: "${MICROSERVICE_TARGET:?MICROSERVICE_TARGET is not set}"

printf '%s' "$METRICS_TOKEN" > /tmp/metrics-token
sed -e "s|__SURF_CORE_MICROSERVICE_METRICS_TARGET__|$MICROSERVICE_TARGET|g" \
    -e "s|__SURF_CORE_NETWORK__|${NETWORK:-surf}|g" \
    /etc/prometheus/prometheus.yml > /tmp/prometheus.yml

exec /bin/prometheus \
    --config.file=/tmp/prometheus.yml \
    --storage.tsdb.path=/prometheus \
    "--storage.tsdb.retention.time=${PROMETHEUS_RETENTION:-30d}"
