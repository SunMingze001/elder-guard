#!/bin/sh
set -eu
umask 077
mkdir -p miniprogram/config/local
# 从公开模板初始化，只在本机保留开发者工具里填写的 AppID。
if [ ! -e miniprogram/project.config.json ]; then
  cp deploy/project.config.example.json miniprogram/project.config.json
fi
if [ ! -e miniprogram/config/local/preview.js ]; then
  echo 'module.exports = {};' > miniprogram/config/local/preview.js
fi
for f in .env .env.test; do
  if [ -e "$f" ]; then
    # 升级时只移除已废弃的共用密码键，保留其他本地配置。
    if grep -q '^DEMO_PASSWORD=' "$f"; then
      sed '/^DEMO_PASSWORD=/d' "$f" > "$f.tmp"
      mv -f "$f.tmp" "$f"
    fi
    if grep -q '=CHANGE_ME' "$f"; then echo "请先替换 $f 中的占位密码"; exit 1; fi
    continue
  fi
  while IFS= read -r line || [ -n "$line" ]; do
    case "$line" in
     *=CHANGE_ME) printf '%s=A1%s\n' "${line%=*}" "$(od -An -N18 -tx1 /dev/urandom | tr -d ' \n')" ;;
     *) printf '%s\n' "$line" ;;
    esac
  done < "$f.example" > "$f"
done
# 模拟器地址只写在被忽略的本地配置中。禁止将任意配置内容拼进 JS。
port=${API_PORT:-$(sed -n 's/^API_PORT=//p' .env | tr -d '\r')}
case "$port" in ''|*[!0-9]*|0*|??????*) echo '请检查 API_PORT'; exit 1 ;; esac
[ "$port" -le 65535 ] || { echo 'API_PORT 超出范围'; exit 1; }
printf 'module.exports = %s;\n' "$port" > miniprogram/config/local/port.js
