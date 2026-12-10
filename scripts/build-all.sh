#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

echo "== 后端：框架 + 业务 =="
mvn -q -f pom.xml clean install

echo "== 框架前端 =="
(cd frontend && pnpm install --frozen-lockfile && pnpm typecheck)

echo "== 业务前端 =="
(cd apps/ai-learn/frontend && pnpm install --frozen-lockfile && pnpm build)

echo "== 取数前端 =="
(cd apps/ai-query/frontend && pnpm install --frozen-lockfile && pnpm build)

echo "== 全部通过 =="
