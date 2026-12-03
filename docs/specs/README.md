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

## 约束

- 原型只作交互参考，不能替代 PRD；
- PRD 覆盖业务规则、权限、数据、异常和验收；
- 规格覆盖接口、字段、状态、错误码和迁移；
- 生产任务必须能追溯到 PRD 和规格。

## 当前状态

第一个垂直切片的 PRD 与规格待补；现有行为以 `../ai-learn-prototype/specs/` 和当前源码为参考。
