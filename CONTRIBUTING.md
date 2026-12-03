# 贡献约定

## 1. 分支

- 稳定分支：`main`；
- 功能分支：`feature/<yyyyMMdd>_<name>`；
- 修复分支：`fix/<yyyyMMdd>_<name>`；
- 发布分支按需创建，发布后合并回 `main` 并打标签。

## 2. 提交

提交信息格式：

```text
type(scope): subject
```

类型：

| 类型 | 用途 |
|---|---|
| `feat` | 新能力 |
| `fix` | 修复 |
| `refactor` | 重构 |
| `test` | 测试 |
| `docs` | 文档 |
| `chore` | 构建、版本、杂项 |

范围示例：

```text
ai-core
ai-web
starter
frontend
repo
release
```

## 3. 提交前检查

- [ ] 只包含本任务文件；
- [ ] 未提交密钥、日志、构建产物；
- [ ] 编译/测试/类型检查通过；
- [ ] 契约变化已同步文档；
- [ ] 破坏性变更已写入 `BREAKING-CHANGES.md`；
- [ ] 版本变化已写入 `CHANGELOG.md`。

## 4. 多仓

- 框架仓与业务仓分开提交；
- 同一次需求涉及多个仓时，逐仓说明、逐仓验证；
- 不把业务仓改动混入框架仓提交。

## 5. 评审

- 先跑确定性检查，再进行人工/LLM 评审；
- 评审按 `CLAUDE-REVIEW.md` 输出；
- `FAIL` 必须返工。

## 6. 发布

见 `docs/versioning.md`。
