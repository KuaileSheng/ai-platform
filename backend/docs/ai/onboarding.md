# 上手路径

## 第一天

1. 读 `README.md` 和 `docs/architecture.md`；
2. 读 `AGENTS.md`；
3. 运行 `python scripts/build-ai-context.py --list-tasks`；
4. 读 `docs/contracts/README.md` 和 `docs/versioning.md`；
5. 查看 `docs/ai/workspace-state.md`，确认当前仓库和任务。

## 按角色

| 角色 | 必读 |
|---|---|
| 后端 | `CLAUDE-BACKEND.md` |
| 前端 | `CLAUDE-FRONTEND.md` |
| AI 能力 | `CLAUDE-AI.md` |
| 评审 | `CLAUDE-REVIEW.md` |
| 发布 | `docs/versioning.md`、`BREAKING-CHANGES.md` |

## 第一个任务建议

从最小垂直切片开始：

```text
知识库 + 对话 + 一个业务工具
```

不要先做多 Agent 或复杂工作流。
