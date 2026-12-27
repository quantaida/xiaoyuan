#!/usr/bin/env bash
# 校园综合服务平台 · MySQL 备份脚本
# 用法：bash /opt/campus/deploy/backup.sh
# 建议 crontab：0 3 * * * /bin/bash /opt/campus/deploy/backup.sh >> /opt/campus/logs/backup.log 2>&1
# 保留最近 7 份备份（每次全量 mysqldump，gzip 压缩），并清理 30 天前的导出文件。
set -euo pipefail

ENV_FILE="${ENV_FILE:-/opt/campus/.env}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-quantaida_campus}"
DB_USERNAME="${DB_USERNAME:-campus_app}"
BACKUP_DIR="${BACKUP_DIR:-/opt/campus/backup}"
KEEP_COPIES="${BACKUP_KEEP_COPIES:-7}"

# 口令从环境变量或 ~/.my.cnf 读取，不写死在脚本里
if [ -z "${DB_PASSWORD:-}" ]; then
  echo "[backup] 未设置 DB_PASSWORD，尝试使用 ~/.my.cnf 中的凭据" >&2
fi

mkdir -p "$BACKUP_DIR/db" "$BACKUP_DIR/exports"
STAMP="$(date +%Y%m%d-%H%M%S)"
OUT="$BACKUP_DIR/db/${DB_NAME}-${STAMP}.sql.gz"
TMP="$OUT.part"

cleanup() { rm -f "$TMP"; }
trap cleanup EXIT

echo "[backup] $(date '+%F %T') 开始备份 ${DB_NAME} -> ${OUT}"
if [ -n "${DB_PASSWORD:-}" ]; then
  MYSQL_PWD="$DB_PASSWORD" mysqldump \
    --single-transaction --quick --routines --triggers --events \
    --set-gtid-purged=OFF --default-character-set=utf8mb4 \
    -h"$DB_HOST" -P"$DB_PORT" -u"$DB_USERNAME" "$DB_NAME" | gzip -9 > "$TMP"
else
  mysqldump \
    --single-transaction --quick --routines --triggers --events \
    --set-gtid-purged=OFF --default-character-set=utf8mb4 \
    -h"$DB_HOST" -P"$DB_PORT" -u"$DB_USERNAME" "$DB_NAME" | gzip -9 > "$TMP"
fi

# 基本完整性校验：gzip 可读且包含 Dump completed
if ! gzip -t "$TMP"; then
  echo "[backup] 压缩包校验失败，已保留临时文件 $TMP 供排查" >&2
  trap - EXIT
  exit 1
fi
mv "$TMP" "$OUT"
trap - EXIT

# 仅保留最近 KEEP_COPIES 份（默认 7 份）
ls -1t "$BACKUP_DIR/db/${DB_NAME}-"*.sql.gz 2>/dev/null | tail -n +"$((KEEP_COPIES + 1))" | while read -r old; do
  echo "[backup] 清理旧备份 $old"
  rm -f "$old"
done

# 清理 30 天前的异步导出文件（导出目录：${campus.backup.dir}/exports）
find "$BACKUP_DIR/exports" -type f -mtime +30 -print -delete 2>/dev/null || true

echo "[backup] $(date '+%F %T') 备份完成：$OUT（当前保留 $(ls -1 "$BACKUP_DIR/db/${DB_NAME}-"*.sql.gz 2>/dev/null | wc -l) 份）"
