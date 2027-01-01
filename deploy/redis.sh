#!/bin/sh
set -eu
case "$REDIS_PASSWORD" in ''|CHANGE_ME|*[!a-zA-Z0-9_-]*) exit 1;; esac
umask 077
printf 'requirepass %s\nappendonly yes\nappendfsync everysec\nsave 60 1\n' "$REDIS_PASSWORD" >/tmp/guard.conf
chown redis:redis /tmp/guard.conf
exec docker-entrypoint.sh redis-server /tmp/guard.conf
