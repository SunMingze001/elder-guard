#!/bin/sh
set -eu
cd "$(dirname "$0")"
dc(){ docker compose "$@"; }
if [ "$1" = test ]; then dc(){ docker compose -p guardtest --env-file .env.test "$@"; }; fi
if [ "$1" = restore ]; then export API_PORT="${RESTORE_PORT:-18082}"; dc(){ docker compose -p "${RESTORE_PROJECT:-guardrestore}" --env-file .env -f docker-compose.yml -f deploy/restore.yml "$@"; }; fi
case "$1" in
 start|test) docker compose -f deploy/env.yml run --rm envgen;;
esac
case "$1" in
 accounts) dc run --rm --no-deps credentials status ;;
 issue|reissue) dc run --rm --no-deps credentials "$1" "${2:-}" ;;
 start)
  dc config --quiet
  dc build api
  dc stop api
  dc up -d --wait mysql redis
  dc run --rm migrate
  dc run --rm --no-deps credentials setup
  dc up -d --wait
  dc ps
  ;;
 stop)
  dc --profile mobile down
  ;;
 preview)
  if [ -n "${2:-}" ]; then export PREVIEW_IP="$2"; fi
  dc exec -T api java Probe
  dc up --no-deps -d --force-recreate --wait preview
  ;;
 preview-stop)
  dc --profile mobile rm -s -f preview
  dc run --rm --no-deps preview node /preview.cjs --clear
  ;;
 health)
  dc ps
  dc exec -T api java Probe
  ;;
 logs)
  dc logs --tail 120
  ;;
 shell)
  dc exec api sh
  ;;
 init)
  dc up -d --wait mysql redis
  ;;
 migrate)
  dc stop api
  dc run --rm migrate
  dc up -d --wait
  ;;
 test)
  dc build api
  dc stop api
  dc up -d --wait mysql redis
  dc run --rm migrate
  dc run --rm --no-deps credentials fixtures
  dc up -d --wait
  dc run --rm test
  dc run --rm smoke
  dc run --rm ui-test
  ;;
 backup)
  trap 'dc up -d --wait' EXIT
  dc stop api
  dc run --rm db-backup
  dc run --rm redis-backup
  dc run --rm media-backup
  trap - EXIT
  dc up -d --wait
  ;;
 restore)
  dc up -d --wait mysql
  dc run --rm db-restore
  dc run --rm --no-deps migrate
  dc run --rm --no-deps redis-restore
  dc run --rm media-restore
  dc up -d --wait
  dc ps
  ;;
 rebuild)
  dc up -d --build --force-recreate --wait
  ;;
 *) echo "start stop health logs shell init migrate test backup restore rebuild preview preview-stop"; exit 2;;
esac
