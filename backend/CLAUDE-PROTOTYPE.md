# 原型仓规范

适用于 `ai-learn-prototype` 及后续业务原型仓。

## 1. 定位

原型仓是 **独立、可丢弃、只验证交互的产品原型**：

- 不作为生产实现；
- 不接真实接口、数据库、模型和密钥；
- 不复制原型代码到生产仓；
- **不替代 PRD**：原型只说明交互，PRD 说明业务规则、权限、数据和验收；
- 原型确认后输出规格，生产按 PRD + 规格实现。

## 2. 技术选型

默认：

| 项 | 约定 |
|---|---|
| 框架 | Vue 3 + Vite |
| 组件 | Ant Design Vue |
| 状态 | Pinia |
| Mock | 本地 mock 模块，必要时 MSW |
| 样式 | 设计 token |

如果产品团队坚持 React，可以保留 React，但必须标记 `design-only`，禁止作为生产代码模板。

## 3. 目录

```text
prototype/
├─ AGENTS.md
├─ CLAUDE.md
├─ CLAUDE-PROTOTYPE.md
├─ README.md
├─ VERSION
├─ CHANGELOG.md
├─ src/
│  ├─ pages/
│  ├─ components/
│  ├─ mock/
│  ├─ router/
│  └─ styles/
├─ specs/
│  ├─ routes.md
│  ├─ pages.md
│  ├─ fields.md
│  ├─ states.md
│  └─ mock-api.md
├─ screenshots/
└─ docs/
   ├─ flows.md
   └─ open-questions.md
```

## 4. 原型契约

每个页面必须沉淀：

- 路由；
- 页面目标；
- 角色与权限；
- 字段与类型；
- 交互动作；
- 状态：空、加载、错误、无权限、超时；
- 校验与提示文案；
- mock 数据；
- 未来依赖的接口。

没有规格的原型视为未完成。

## 5. 工作流

```text
需求 → 原型实现 + mock → 产品评审 → 修改确认
→ 冻结 specs + 截图 → 生产任务 → 原型只读
```

原型确认后：

1. 打标签 `proto-vX.Y.Z`；
2. `specs/` 移交业务仓 `docs/specs/`；
3. 生产任务按 `business-integration` 或 `framework-frontend` 路由执行；
4. 原型仓保留只读，不再作为依赖。

## 6. 评审重点

- 页面与交互是否完整；
- 状态是否齐全；
- 文案和校验是否符合产品口径；
- 手机/窄屏是否可用；
- mock 是否覆盖主要路径；
- 规格是否可直接转生产任务。

## 7. 禁止事项

- 接真实生产接口；
- 保存真实密钥；
- 复制 mock 逻辑到生产；
- 把原型组件发布为框架包；
- 原型与业务仓混提；
- 用原型替代 PRD 或规格；
- 确认后继续大改但不更新规格。

## 8. 版本

- 原型独立版本：`proto-vX.Y.Z`；
- 与框架版本、业务版本不绑定；
- 每个版本更新 `CHANGELOG.md`；
- 生产完成后可归档，不删除历史。
