#!/bin/bash
set -euo pipefail
umask 077
export MYSQL_PWD="$MYSQL_PASSWORD"
db() {
  mysql --default-character-set=utf8mb4 -hmysql -u"$MYSQL_USER" -D"$MYSQL_DATABASE" -BN
}
# 仅能操作预置身份。普通注册账号、已改密账号和停用账号均不可覆盖。
accounts=(elder01 family01 worker01 admin01 admin02 family02 worker02 outside1)
issue() {
  local name="$1" action="$2" id="" allowed state secret digest result
  for n in "${!accounts[@]}"; do
    if [[ "${accounts[n]}" == "$name" ]]; then id=$((n+1)); fi
  done
  [[ -n "$id" ]] || { echo '仅限指定的演示账号。' >&2; return 1; }
  state=TEMPORARY
  case "$action" in
    issue) allowed="'PENDING'";;
    reissue) allowed="'TEMPORARY'";;
    fixtures) allowed="'PENDING','TEST'"; state=TEST;;
    *) return 1;;
  esac
  # 原文只在一次性进程中生成，进入数据库客户端前已转换为小写 MD5。
  secret="A1$(openssl rand -hex 12)"
  [[ ${#secret} == 26 ]] || return 1
  digest=$(printf '%s' "$secret" | md5sum)
  digest=${digest%% *}
  result=$(db <<SQL
SET time_zone='+00:00';
START TRANSACTION;
UPDATE sys_user_credential c JOIN sys_user u ON u.id=c.user_id
SET c.password_md5='$digest',c.state='$state'
WHERE u.id=$id AND u.account='$name' AND u.enabled=1 AND c.state IN ($allowed);
SET @ok=ROW_COUNT();
UPDATE sys_user SET failed_count=0,locked_until=NULL,version=version+1 WHERE id=$id AND @ok=1;
UPDATE auth_session SET revoked_at=UTC_TIMESTAMP(3) WHERE user_id=$id AND @ok=1 AND revoked_at IS NULL;
COMMIT;
SELECT @ok;
SQL
)
  [[ "$result" == 1 ]] || { echo "$name 未签发。请检查账号是否已领取、已改密或已停用。" >&2; return 1; }
  if [[ "$action" == fixtures ]]; then
    printf '%s' "$secret" > "/run/guard-tests/$name"
  else
    printf '%s 临时密码（仅本次展示，登录后请立即修改）\n%s\n' "$name" "$secret"
  fi
}
# 仅处理完整且全部未设密的八个预置身份。重启、个别领取及旧库改密都不会重置凭据。
setup_demo() {
  case "$RUN_PROJECT" in
    guardtest|guardqa) echo '隔离测试项目应执行 credentials fixtures。' >&2; return 1 ;;
  esac
  local LC_ALL=C n ids='' pending count secret digest changed
  for n in "${!accounts[@]}"; do
    ids+="${ids:+,}($((n+1)),'${accounts[n]}')"
  done
  # 条件只含脚本内固定的数字和登录名。原始输入不拼接进 SQL、命令行或环境变量。
  pending="(u.id,u.account) IN ($ids) AND u.enabled=1 AND c.state='PENDING' AND c.password_md5 IS NULL"
  count=$(db <<<"SELECT COUNT(*) FROM sys_user_credential c JOIN sys_user u ON u.id=c.user_id WHERE $pending;")
  if [[ "$count" != 8 ]]; then
    if [[ "$count" != 0 ]]; then echo '部分账号仍待领取，请用 accounts 核对。已有账号不会被重置。'; fi
    return 0
  fi
  while true; do
    printf '首次启动，请为 8 个演示账号设置统一密码（10 至 64 位可见 ASCII 字符，需含字母和数字，输入不回显）\n' >&2
    if ! IFS= read -rs secret; then
      printf '\n未收到完整输入，未设置密码。请在交互终端重新运行 start。\n' >&2
      return 1
    fi
    printf '\n' >&2
    secret=${secret%$'\r'}
    if [[ "$secret" =~ ^[[:graph:]]{10,64}$ && "$secret" =~ [A-Za-z] && "$secret" =~ [0-9] ]]; then break; fi
    echo '密码格式不符合要求，请重新输入。' >&2
  done
  digest=$(printf '%s' "$secret" | md5sum)
  unset secret
  digest=${digest%% *}
  [[ "$digest" =~ ^[0-9a-f]{32}$ ]] || return 1
  # 交互等待期间状态可能改变，事务内锁定目标、重新核对，避免部分更新。
  changed=$(db <<SQL
SET time_zone='+00:00';
START TRANSACTION;
SELECT COUNT(*) INTO @eligible FROM sys_user_credential c JOIN sys_user u ON u.id=c.user_id WHERE $pending FOR UPDATE;
UPDATE sys_user_credential c JOIN sys_user u ON u.id=c.user_id
SET c.password_md5='$digest',c.state='ACTIVE',u.failed_count=0,u.locked_until=NULL,u.version=u.version+1
WHERE @eligible=8 AND $pending;
SET @done=ROW_COUNT();
COMMIT;
SELECT @done;
SQL
  )
  # 每个预置身份修改用户与凭据两行。
  [[ "$changed" == 16 ]] || { echo '账号状态发生变化，请重新运行 start 并检查 accounts。' >&2; return 1; }
  echo '8 个演示账号已启用，可直接登录。'
}
case "${1:-}" in
  setup) setup_demo ;;
  issue|reissue) issue "${2:-}" "$1";;
  fixtures)
    case "$RUN_PROJECT" in guardtest|guardqa) ;; *) echo '只允许在隔离测试项目准备凭据。' >&2; exit 1;; esac
    for name in "${accounts[@]}"; do issue "$name" fixtures; done
    echo '隔离测试账号已分别生成随机密码。'
    ;;
  status) db <<'SQL'
SELECT u.account,c.state FROM sys_user u JOIN sys_user_credential c ON u.id=c.user_id WHERE u.id<=8 ORDER BY u.id;
SQL
    ;;
  *) echo '用法: credentials status | setup | issue 预置账号 | reissue 预置账号' >&2; exit 1;;
esac
