# AI Platform · Claude Code 入口

仓库规则以 `AGENTS.md` 为准。

## 读取顺序

1. `AGENTS.md`；
2. 对应组件的 `AGENTS.md` / `CLAUDE.md`：
   - `backend/`
   - `apps/ai-learn/`
   - `prototype/`
3. 业务 PRD 与规格；
4. 框架契约 `backend/docs/contracts/README.md`。

## 常用命令

```bash
mvn -f pom.xml clean install
cd frontend && pnpm typecheck
cd apps/ai-learn/frontend && pnpm build
bash scripts/build-all.sh
```

## 边界

- 框架能力放 `backend/` 或 `frontend/`；
- 业务实现放 `apps/ai-learn/`；
- 原型只做交互与 mock；
- 不提交密钥；
- 不执行 git 提交、推送、发布，除非用户明确要求。
