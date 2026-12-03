# AI 任务路由入口

本目录把约束分为「任务路由 + 角色文档 + 运行手册」三层，避免每个任务加载全部文档。

## 使用方式

```bash
python scripts/build-ai-context.py --list-tasks
python scripts/build-ai-context.py --task framework-backend
```

输出到文件：

```bash
python scripts/build-ai-context.py --task framework-backend --output .ai-context/framework-backend.md
```

## 任务类型

| 类型 | 用途 |
|---|---|
| `framework-backend` | 框架 Java 模块、Starter、自动装配 |
| `framework-frontend` | Vue 复用包、页面、SSE 组件 |
| `ai-capability` | 模型网关、Prompt、Tool、RAG、Eval |
| `db-migration` | 框架表、索引、迁移脚本 |
| `business-integration` | 业务仓接入框架、SPI 实现 |
| `prototype` | 业务原型、交互、mock、规格 |
| `release` | 版本、CHANGELOG、标签 |
| `docs` | 架构、ADR、接入文档 |

## 维护规则

- `task-routing.json` 是任务到文档的唯一路由清单；
- 详细规则保留在 `CLAUDE-*.md`、skill 和 `docs/` 中；
- 新增任务或移动文档后运行：

  ```bash
  python scripts/verify-ai-docs.py
  ```

- 上下文生成器只读取路由指定的文件，不自动加载整仓。
