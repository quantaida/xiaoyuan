#!/usr/bin/env bash
# 校园综合服务平台 · 明文凭证闸门（Linux / Git Bash）
# 规则：初始口令明文只允许出现在 PRO.md 与 deploy/init.sql 的注释行（-- 开头），以及本闸门脚本自身。
# 扫到任何其它命中即阻断发布（退出码 1）。
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT" || exit 2

echo "[credentials] 仓库根目录：$ROOT"

FAIL=0

# 1) 明文初始口令扫描（白名单：需求文档 PRO.md / tasks.md / checklist.md、init.sql 的 -- 注释行，以及本闸门脚本自身）
HITS="$(grep -rnI -E 'Quantaida@2026|Admin@2026' . \
  --exclude-dir=.git --exclude-dir=node_modules --exclude-dir=target --exclude-dir=dist --exclude-dir=unpackage \
  --exclude='check-credentials.sh' --exclude='check-credentials.ps1' 2>/dev/null || true)"
BAD=""
while IFS= read -r line; do
  [ -z "$line" ] && continue
  file="${line%%:*}"
  content="${line#*:}"
  case "$file" in
    ./PRO.md|PRO.md|./tasks.md|tasks.md|./checklist.md|checklist.md) continue ;;
    ./deploy/init.sql|deploy/init.sql)
      # init.sql 仅允许 -- 注释行出现明文
      case "$(printf '%s' "$content" | sed 's/^[0-9]*://; s/^[[:space:]]*//')" in
        --*) continue ;;
      esac
      ;;
  esac
  BAD="${BAD}${line}"$'\n'
done <<< "$HITS"
if [ -n "$BAD" ]; then
  echo "[credentials] 发现非白名单位置的明文初始口令：" >&2
  printf '%s' "$BAD" >&2
  FAIL=1
fi

# 2) 接口响应/前端/文档中不得出现口令或哈希字段回显（排除后端安全实现与测试）
ECHO_HITS="$(grep -rnI -E '"(password|passwordHash|password_hash)"[[:space:]]*:' frontend portal docs --exclude-dir=node_modules --exclude-dir=dist 2>/dev/null || true)"
if [ -n "$ECHO_HITS" ]; then
  echo "[credentials] 前端/门户/文档中发现疑似口令字段回显：" >&2
  printf '%s\n' "$ECHO_HITS" >&2
  FAIL=1
fi

if [ "$FAIL" -ne 0 ]; then
  echo "[credentials] 闸门未通过，已阻断发布。" >&2
  exit 1
fi
echo "[credentials] 闸门通过：未发现明文凭证回显。"
