#!/bin/bash
# 只在无网络、只读挂载的检查容器内运行。报告只显示路径，不回显命中行。
set -euo pipefail
umask 077
tmp=$(mktemp -d)
export GIT_OPTIONAL_LOCKS=0
cd /source
# 取当前工作区的实际配置作为比对样本。临时文件仅在一次性容器内。
{
  for f in .env .env.test; do
    if [[ -f "$f" ]]; then
      sed -nE 's/^(MYSQL_PASSWORD|MYSQL_ROOT_PASSWORD|REDIS_PASSWORD|DEMO_PASSWORD|WX_APP_SECRET|WX_APP_ID|PREVIEW_IP)=(.+)$/\2/p' "$f"
    fi
  done
  if [[ -f miniprogram/config/local/preview.js ]]; then
    sed -nE 's/.*"key"[[:space:]]*:[[:space:]]*"([^"]+)".*/\1/p' miniprogram/config/local/preview.js
  fi
} | tr -d '\r' | sed -E '/^(CHANGE_ME|127\.0\.0\.1|localhost|)$/d' > "$tmp/values"
blocked=0
scan() {
  local root="$1" list="$2" kind="$3" name
  local -a files=()
  while IFS= read -r -d '' name; do
    case "/$name" in
      /.env.example|/.env.test.example) ;;
      */.env|*/.env.*|*/.local/*|*/backups/*|*/release/*|*/target/*|*/.git/*|*/config/local/*|*/project.config.json|*/project.private.config.json|*/node_modules/*|*/.idea/*|*/.vscode/*|*/uploads/*|*/secrets/*|*/*.private.*|*/*.local.*|*/application-prod.*|*/application-local.*)
        printf '发现本地文件 [%s] %s\n' "$kind" "$name"; blocked=1; continue ;;
      # 即使强制暂存，未知类型和导出文件也不会自动放行。
      /.gitignore|/.dockerignore|/.gitattributes|/README.md|/guard.cmd|/guard.sh|/docker-compose.yml) ;;
      /database/schema.sql|/database/data.sql|/database/migrations/[0-9][0-9][0-9].sql) ;;
      /docs/*.md|/deploy/*.sh|/deploy/*.cjs|/deploy/*.yml|/deploy/empty.sql|/deploy/layout.Dockerfile|/deploy/project.config.example.json) ;;
      /server/.dockerignore|/server/Dockerfile|/server/pom.xml|/server/settings.xml|/server/src/*.java|/server/src/main/resources/application.yml|/server/src/main/resources/mapper/*.xml) ;;
      /miniprogram/*.js|/miniprogram/*.json|/miniprogram/*.wxss|/miniprogram/*.wxml|/miniprogram/components/icons/*.svg) ;;
      *) printf '不在交付清单 [%s] %s\n' "$kind" "$name"; blocked=1; continue ;;
    esac
    if [[ -L "$root/$name" ]]; then
      printf '请审核符号链接 %s\n' "$name"; blocked=1
    elif [[ -f "$root/$name" ]]; then
      files+=("$name")
    fi
  done < "$list"
  cd "$root"
  if (( ${#files[@]} > 0 )); then
    # 除实际配置外，再检查微信标识、常见内网地址、本机目录和私钥头。
    local re='wx[0-9a-fA-F]{16}|(^|[^0-9.])(192\.168|10\.[0-9]{1,3}|172\.(1[6-9]|2[0-9]|3[01]))\.[0-9]{1,3}\.[0-9]{1,3}([^0-9.]|$)|(^|[^A-Za-z])[A-Za-z]:[\\/][[:alnum:]]|-----BEGIN [A-Z ]*PRIVATE KEY-----'
    re+='|github_pat_[A-Za-z0-9_]{30,}|gh[pousr]_[a-zA-Z0-9]{30,}|AKIA[A-Z0-9]{16}|sk-[a-zA-Z0-9_-]{24,}|xox[baprs]-[A-Za-z0-9-]{15,}|https?://[^/@[:space:]]+:[^/@[:space:]]+@|/(Users|home)/[a-zA-Z0-9_.-]+/'
    grep -alFf "$tmp/values" -- "${files[@]}" > "$tmp/hits" || test $? -eq 1
    grep -alE "$re" -- "${files[@]}" >> "$tmp/hits" || test $? -eq 1
    # 模板中只允许占位值，SQL 中禁止固定摘要。
    grep -alE '^(MYSQL_PASSWORD|MYSQL_ROOT_PASSWORD|REDIS_PASSWORD|WX_APP_SECRET|DEMO_PASSWORD)=.+' -- "${files[@]}" > "$tmp/envfiles" || test $? -eq 1
    while IFS= read -r name; do
      if grep -aE '^(MYSQL_PASSWORD|MYSQL_ROOT_PASSWORD|REDIS_PASSWORD|WX_APP_SECRET|DEMO_PASSWORD)=.+' -- "$name" | tr -d '\r' | grep -vE '=CHANGE_ME$' >/dev/null; then
        printf '%s\n' "$name" >> "$tmp/hits"
      fi
    done < "$tmp/envfiles"
    for name in "${files[@]}"; do
      if [[ "$name" == *.sql ]] && grep -aqE '[a-fA-F0-9]{32}' -- "$name"; then printf '%s\n' "$name" >> "$tmp/hits"; fi
    done
    if [[ -s "$tmp/hits" ]]; then
      printf '发现疑似隐私内容 [%s]\n' "$kind"; sort -u "$tmp/hits"; blocked=1
    fi
  fi
  printf '%s检查完成，共 %s 个文件\n' "$kind" "${#files[@]}"
  cd /source
}
if [[ $# -eq 1 ]]; then
  find "$1" \( -type f -o -type l \) -printf '%P\0' > "$tmp/archive"
  scan "$1" "$tmp/archive" 源码包
else
  if [[ -e .git ]]; then
    # 已经跟踪的私有文件不会被 .gitignore 自动排除，同时检查索引里的实际版本。
    git -c safe.directory=/source ls-files -z --cached --others --exclude-standard > "$tmp/files"
    git -c safe.directory=/source ls-files --cached -z > "$tmp/staged"
    mkdir "$tmp/index"
    git -c safe.directory=/source checkout-index --all --prefix="$tmp/index/"
    scan "$tmp/index" "$tmp/staged" 完整暂存区
  else
    # 只在容器临时目录创建 Git 索引，不初始化宿主项目。
    git init -q --bare "$tmp/git"
    git --git-dir="$tmp/git" --work-tree=/source ls-files -z --others --exclude-standard > "$tmp/files"
  fi
  scan /source "$tmp/files" 工作区候选
  if [[ "${1:-}" == --export && ! "$blocked" == 1 ]]; then
    # 与 Git 使用同一清单，避免直接打包目录时带入未跟踪的私有文件。
    while IFS= read -r -d '' file; do
      [[ -f "$file" ]] || continue
      cp --parents -- "$file" "$2/"
    done < "$tmp/files"
  fi
fi
if (( blocked )); then echo '请先排除以上文件或移除实际配置。'; exit 1; fi
echo '未命中本项目隐私规则。检查不覆盖历史提交、图片内容或所有第三方密钥。'
