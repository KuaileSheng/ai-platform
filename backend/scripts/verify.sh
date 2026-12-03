#!/usr/bin/env bash
# AI Platform 本地/CI 基础验证。
set -euo pipefail

cd "$(dirname "$0")/.."

echo "== 文档与任务路由校验 =="
python scripts/verify-ai-docs.py

echo "== Maven 测试 =="
mvn -q test

echo "== 验证通过 =="
