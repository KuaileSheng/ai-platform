# AI Platform Parent · Claude Code 入口

本文件只放 Claude Code 的工具侧约定；仓库规则以 `AGENTS.md` 为准。

## 读取顺序

1. `AGENTS.md`：仓库边界、修改规则、版本与测试要求。
2. `README.md`：仓库定位、模块规划与第一切片。
3. `docs/architecture.md`：框架仓与业务仓边界。
4. `docs/versioning.md`：版本号、CHANGELOG、标签规则。

## 仓库边界

- 这是框架仓，只放通用能力。
- 不引入具体业务包名、业务表名、业务工具名。
- 业务实现放在独立业务仓，例如 `ai-learn`。
- 依赖方向只能是业务仓 → 框架仓。

## 修改约定

- 新能力优先做成 Starter、SPI 或可复用包。
- 契约变化必须同步修改文档和 `CHANGELOG.md`。
- 数据库迁移只维护框架自身表。
- 不直接修改业务仓代码，除非任务明确要求。

## 版本发布

每次发布固定动作：

```text
修改 VERSION
→ 更新 CHANGELOG.md
→ 提交
→ 打与 VERSION 一致的 vX.Y.Z 标签
```

## 当前状态

- 版本：见 `VERSION`
- 第一业务切片：`ai-learn`（知识库 + 对话 + 一个业务工具）
- 远程仓库：暂无，当前为本地仓库
