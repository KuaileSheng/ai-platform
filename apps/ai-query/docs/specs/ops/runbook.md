# ai-query 运行手册（M1）

## 1. 环境

- JDK 25
- Maven 3.9+
- PostgreSQL 18
- 本地默认端口 `8081`

## 2. 建库与只读角色

只读角色必须是**非 owner、非 superuser、无 BYPASSRLS**；owner 会绕过 RLS，无法验证行级权限。

```bash
createdb ai_query

psql -d ai_query <<'SQL'
create role ai_query_ro login password 'change-me'
  nosuperuser nocreatedb nocreaterole noinherit;
SQL
```

## 3. 启动应用

首次启动会执行：

- 框架表 `ai_platform.sql`；
- 业务表 `ai-query.sql`；
- 演示库 `demo-mes.sql`（创建表、清空并重建数据）；
- RLS 策略 `rls-demo.sql`。

```bash
export AI_QUERY_DB_URL=jdbc:postgresql://127.0.0.1:5432/ai_query
export AI_QUERY_DB_USERNAME=postgres
export AI_QUERY_DB_PASSWORD=postgres
export AQ_DEMO_DB_URL=jdbc:postgresql://127.0.0.1:5432/ai_query
export AQ_DEMO_DB_USERNAME=ai_query_ro
export AQ_DEMO_DB_PASSWORD=change-me

java -jar apps/ai-query/target/ai-query-0.0.1-SNAPSHOT.jar
```

## 4. 首次授权与目录同步（只需一次）

应用启动创建表后，用元数据库管理员给只读角色授权。演示库的 schema 与表在重启时保留，只清空数据，因此授权只做一次。

```bash
psql -d ai_query <<'SQL'
grant usage on schema demo_mes to ai_query_ro;
grant select on all tables in schema demo_mes to ai_query_ro;
SQL
```

验证只读：

```bash
psql -U ai_query_ro -d ai_query -c "select count(*) from demo_mes.mes_production_record;"
psql -U ai_query_ro -d ai_query -c "delete from demo_mes.mes_production_record;"  # 必须失败
```

然后用管理员登录并同步目录：

```bash
ADMIN=$(curl -s -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | python -c "import sys,json;print(json.load(sys.stdin)['token'])")

curl -s -X POST http://localhost:8081/api/query/catalog/sync \
  -H "X-Auth-Token: $ADMIN" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo"}'
```

预期返回 `{"tables":7,"columns":43}`。表/列注释来自演示库的 `comment on`，同步后可查看：

```bash
curl -s "http://localhost:8081/api/query/catalog?datasourceCode=demo&keyword=%E8%89%AF%E7%8E%87" \
  -H "X-Auth-Token: $ADMIN"
```

## 5. 冒烟测试

```bash
# 健康检查
curl -s http://localhost:8081/api/health

# 登录（原始 SQL 调试接口仅管理员可用）
ADMIN=$(curl -s -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | python -c "import sys,json;print(json.load(sys.stdin)['token'])")

# 手写 SQL（仍走护栏、表白名单、scope、只读执行器和 EXPLAIN 预检）
curl -s -X POST http://localhost:8081/api/query/execute \
  -H "X-Auth-Token: $ADMIN" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo","sql":"select factory_id, sum(output_qty) as output_qty from demo_mes.mes_production_record group by factory_id"}'

# 护栏拒绝写操作
curl -s -X POST http://localhost:8081/api/query/execute \
  -H "X-Auth-Token: $ADMIN" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo","sql":"delete from demo_mes.mes_production_record"}'

# 普通用户不能使用原始 SQL 调试接口（预期 403）
DEMO=$(curl -s -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"demo","password":"demo123"}' | python -c "import sys,json;print(json.load(sys.stdin)['token'])")
curl -s -o /dev/null -w "%{http_code}\n" -X POST http://localhost:8081/api/query/execute \
  -H "X-Auth-Token: $DEMO" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo","sql":"select 1"}'

# 自然语言取数（需要已配置模型；demo 只能看到 F1）
curl -s -X POST http://localhost:8081/api/query/ask \
  -H "X-Auth-Token: $DEMO" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo","question":"昨天各工厂的产量是多少？"}'
```

没有模型 Key 时，可以把 `AI_BASE_URL` 指向本地 mock OpenAI 兼容服务，并设置 `AI_MODEL=mock`、`AI_API_KEY=test`；M3 的端到端验证就是这样做的。

## 6. M1/M2 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/login` | 演示登录 |
| GET | `/api/auth/me` | 当前用户 |
| GET | `/api/health` | 健康检查 |
| POST | `/api/query/execute` | 手写 SQL，完整走护栏、scope、只读执行器、审计 |
| POST | `/api/query/validate` | 只做 SQL 护栏预览，不执行 |
| GET | `/api/query/datasources` | 已配置数据源，不含密码 |
| POST | `/api/query/catalog/sync` | 同步表/列元数据，仅管理员 |
| GET | `/api/query/catalog` | 查看目录，可按 keyword 过滤 |
| POST | `/api/query/link` | Schema Linking，只选表和指标，不生成 SQL |
| POST | `/api/query/ask` | 自然语言取数：链接 → 生成 → 护栏 → 执行 → 自纠错 |
| POST | `/api/query/stream` | 同上，SSE 推送 `session/plan/sql/guard/rows/chart/summary/audit/done` |
| POST | `/api/query/eval/run` | 运行 verified 评测用例，仅管理员 |
| GET | `/api/query/eval/runs/{id}` | 查看评测运行与逐条结果，仅管理员 |

前端：

```bash
cd apps/ai-query/frontend
pnpm install
pnpm dev
# 打开 http://localhost:5176，Vite 默认代理 /api 到 http://127.0.0.1:8081
```

评测：

```bash
curl -s -X POST http://localhost:8081/api/query/eval/run \
  -H "X-Auth-Token: $ADMIN" -H 'Content-Type: application/json' -d '{}'
```

多轮追问时把上一轮响应里的 `sessionId` 原样传回：

```bash
curl -s -X POST http://localhost:8081/api/query/ask \
  -H "X-Auth-Token: $ADMIN" -H 'Content-Type: application/json' \
  -d '{"sessionId":1,"datasourceCode":"demo","question":"按产线看"}'
```

Schema Linking 示例：

```bash
curl -s -X POST http://localhost:8081/api/query/link \
  -H "X-Auth-Token: $TOKEN" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo","question":"本月一厂的良率是多少？"}'
```

## 7. 常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| `SCHEMA_LINK_EMPTY` | 还没有同步目录 | 用管理员调用 `POST /api/query/catalog/sync` |
| 查询返回 0 行 | 用户没有 `aq_user_scope`，或 scope 未映射到工厂 id | 检查 `aq_user_scope` 与 `demo_mes.mes_factory` |
| `SQL_PERMISSION_DENIED` | 只读角色没有表权限 | 执行第 4 节授权 |
| 查询返回 `SQL_EXECUTION_FAILED` | 数据源连不上、密码错、库不存在 | 检查 `AQ_DEMO_DB_*` 环境变量 |
| RLS 不生效 | 查询使用了 owner/superuser 连接 | 必须使用非 owner 只读角色 |
| 重启后数据被重置 | `demo-mes.sql` 每次启动 truncate | 预期行为；schema 和授权保留 |
| 修改了演示表结构但没生效 | `create table if not exists` 不会改旧表 | 手工 drop 对应表或整个 demo_mes schema 后重启 |

## 8. 安全提醒

- 不要把密码写进 `application.yml` 或仓库，使用环境变量；
- 生产环境应使用独立只读副本，不要复用业务主库；
- 审计表只追加，应用账号不应拥有 update/delete 权限；
- MES 库优先暴露视图，避免直接开放基表。
