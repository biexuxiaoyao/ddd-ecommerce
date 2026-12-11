# 从本地凭据生成 .env（本文件已在 .gitignore 中，不进版本库）
#
# 凭据优先级（后者覆盖前者的前提是"以实际运行的容器为准"）：
#   PostgreSQL → macOS Keychain: db-postgresql
#   Redis      → db-stack 的 .env（真相来源），失败再退到 Keychain: db-redis
#
# ⚠️ 为什么 Redis 以 db-stack/.env 为准：
#    2026-12-09 实测发现 Keychain 里的 db-redis 与 db-stack 容器实际使用的
#    REDIS_PASSWORD 不一致（长度 14 vs 11），照 Keychain 配置会导致
#    应用能连通 TCP 但认证失败 —— 表现为 /actuator/health DOWN 且缓存永不写入。
#    容器用哪个密码，就应该以哪个文件为准。
#
# 用法：bash docs/labs/docker/init-env.sh

set -euo pipefail

cd "$(dirname "$0")/../../.."          # → ddd-ecommerce/
PROJECT_ROOT="$(cd ../.. && pwd)"      # → ~/Projects/active
DB_STACK_ENV="${PROJECT_ROOT}/scripts/docker-db-stack/.env"

warn() { echo "⚠ $*" >&2; }
fail() { echo "✗ $*" >&2; return 1; }

read_keychain() {
    local service="$1" value
    value="$(security find-generic-password -s "$service" -w 2>/dev/null || true)"
    [ -n "$value" ] || return 1
    printf '%s' "$value"
}

read_env_file() {
    local file="$1" key="$2"
    [ -f "$file" ] || return 1
    sed -n "s/^${key}=//p" "$file" | head -1
}

# ---- PostgreSQL ----
PG_USER="world_engine"
if ! PG_PASSWORD="$(read_keychain db-postgresql)"; then
    fail "未在 Keychain 找到 service=db-postgresql
  添加方式: security add-generic-password -s db-postgresql -a <account> -w <password>"
fi

# ---- Redis：优先 db-stack/.env ----
if REDIS_PASSWORD="$(read_env_file "$DB_STACK_ENV" REDIS_PASSWORD)" && [ -n "$REDIS_PASSWORD" ]; then
    :
elif REDIS_PASSWORD="$(read_keychain db-redis)"; then
    warn "未读到 ${DB_STACK_ENV}，回退到 Keychain db-redis
  若认证失败，请以 db-stack 容器实际使用的密码为准"
else
    fail "既没有 ${DB_STACK_ENV} 的 REDIS_PASSWORD，也没有 Keychain db-redis"
fi

umask 077
cat > .env <<EOF
# 由 docs/labs/docker/init-env.sh 生成，请勿提交
POSTGRES_USER=${PG_USER}
POSTGRES_PASSWORD=${PG_PASSWORD}
REDIS_PASSWORD=${REDIS_PASSWORD}
EOF
chmod 600 .env

echo "✓ 已生成 .env（600 权限）"
echo "  POSTGRES_USER     = ${PG_USER}"
echo "  POSTGRES_PASSWORD = 来自 Keychain db-postgresql"
echo "  REDIS_PASSWORD    = 来自 ${DB_STACK_ENV}"
