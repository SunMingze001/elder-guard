#!/bin/sh
set -eu
umask 077
case "$BACKUP_ID" in ''|*[!A-Za-z0-9_-]*) echo "备份编号仅允许数字字母下划线横线"; exit 1;; esac
base=/backup/$BACKUP_ID
db(){
 MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -hmysql -uroot -N -B "$MYSQL_DATABASE" "$@"
}
verify(){
 cd "$base"
 sha256sum -c SHA256SUMS
}
case "$1" in
 db-backup)
  # 批次不可覆盖。API 已停写，包含全部业务表与迁移历史。
  mkdir "$base" || { echo "请设置新的 BACKUP_ID"; exit 1; }
  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -hmysql -uroot --single-transaction --set-gtid-purged=OFF --default-character-set=utf8mb4 --routines --triggers --events --no-tablespaces "$MYSQL_DATABASE" > "$base/data.sql"
  db -e 'select count(*) from alert;select count(*) from media_file;select count(*) from sys_user' > "$base/counts"
  ;;
 redis-backup)
  REDISCLI_AUTH="$REDIS_PASSWORD" redis-cli -h redis --rdb "$base/dump.rdb"
  redis-check-rdb "$base/dump.rdb" >/dev/null
  ;;
 media-backup)
  cd "$base"
  tar -cf photos.tar -C /media .
  sha256sum data.sql dump.rdb photos.tar counts > SHA256SUMS
  verify
  ;;
 db-restore)
  verify
  [ "$(db -e 'select count(*) from information_schema.tables where table_schema=database()')" = 0 ] || { echo "拒绝覆盖非空数据库"; exit 1; }
  db < data.sql
  db -e 'update auth_session set revoked_at=utc_timestamp(3);'
  [ "$(db -e 'select count(*) from alert;select count(*) from media_file;select count(*) from sys_user')" = "$(cat counts)" ]
  ;;
 redis-restore)
  verify
  [ -z "$(ls -A /data)" ] || { echo "拒绝覆盖非空缓存卷"; exit 1; }
  cp dump.rdb /data/dump.rdb
  redis-server --dir /data --bind 127.0.0.1 --appendonly no --daemonize yes
  until redis-cli ping | grep -q PONG; do sleep 1; done
  redis-cli config set appendonly yes | grep -q OK
  sleep 1
  until redis-cli info persistence | grep -q 'aof_rewrite_in_progress:0'; do sleep 1; done
  redis-cli info persistence | grep -q 'aof_last_bgrewrite_status:ok'
  redis-cli shutdown save
  chown -R redis:redis /data
  ;;
 media-restore)
  verify
  [ -z "$(ls -A /media)" ] || { echo "拒绝覆盖附件"; exit 1; }
  tar -xf photos.tar -C /media
  chown -R 10001:10001 /media
  ;;
 migrate)
  for f in /migrations/*.sql; do
   [ -f "$f" ] || continue
   n=$(basename "$f" .sql)
   case "$n" in *[!a-zA-Z0-9_-]*) exit 1;; esac
   sum=$(sha256sum "$f" | cut -d' ' -f1)
   old=$(db -e "select checksum from schema_migration where version_no='$n'")
   if [ -n "$old" ]; then [ "$sum" = "$old" ] || exit 1; continue; fi
   db < "$f"
   db -e "insert into schema_migration values ('$n','$sum',utc_timestamp(3))"
  done
  db -e 'select version_no,applied_at from schema_migration'
  ;;
 *) exit 1;;
esac
