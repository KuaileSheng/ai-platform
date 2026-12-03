# 业务规格

本目录保存 ai-learn 的 PRD 与生产规格。

## 目录

```text
docs/specs/
├─ prd/                  业务需求文档
├─ chat/                 对话规格
├─ knowledge/            知识库规格
├─ tool/                 业务工具规格
└─ acceptance/           验收用例
```

## 当前文档

| 文档 | 状态 |
|---|---|
| `prd/20261203-ai-learn-vertical-slice.md` | 已确认 v0.3 |
| `chat/chat-spec.md` | 已确认 v0.3 |
| `knowledge/knowledge-spec.md` | 已确认 v0.3 |
| `tool/tool-spec.md` | 已确认 v0.3 |
| `acceptance/vertical-slice-acceptance.md` | 已确认 v0.3 |

## 约束

- 原型只作交互参考，不能替代 PRD；
- PRD 覆盖业务规则、权限、数据、异常和验收；
- 规格覆盖接口、字段、状态、错误码和迁移；
- 生产任务必须能追溯到 PRD 和规格；
- 状态从草稿开始，评审后改为已确认。
