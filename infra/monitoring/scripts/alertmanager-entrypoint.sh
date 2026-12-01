#!/bin/sh
# Entrypoint of the alertmanager service (compose.yml and compose.coolify.yml).
#
# Writes the Discord webhook to /tmp/discord-webhook-url (read through webhook_url_file), so the
# secret is in no file of the repository.
#
# Environment: DISCORD_WEBHOOK_URL.
set -eu
umask 077

: "${DISCORD_WEBHOOK_URL:?DISCORD_WEBHOOK_URL is not set}"

printf '%s' "$DISCORD_WEBHOOK_URL" > /tmp/discord-webhook-url

exec /bin/alertmanager \
    --config.file=/etc/alertmanager/alertmanager.yml \
    --storage.path=/alertmanager
