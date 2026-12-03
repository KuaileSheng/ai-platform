# ai-learn-prototype 工程入口

本仓是 `ai-learn` 的业务原型仓，只验证交互与产品口径。

## 读取顺序

1. 本文件；
2. `CLAUDE-PROTOTYPE.md`；
3. `specs/` 下的原型契约；
4. 需要时参考框架仓 `C:\IdeaProjects\ai-platform-parent\CLAUDE-PROTOTYPE.md`。

## 边界

- 只做页面、交互、mock、规格和截图；
- 不接真实接口、数据库、模型和密钥；
- 不复制原型代码到生产仓；
- 不修改框架仓或业务仓代码；
- **不替代 PRD**：业务规则、权限、数据口径和验收由业务仓 PRD 负责；
- 原型确认后输出 `specs/`，生产按 PRD + 规格实现。

## 任务类型

统一使用 `prototype` 任务：

```bash
cd C:\IdeaProjects\ai-platform-parent
python scripts/build-ai-context.py --task prototype
```

## 完成标准

- 主流程可点击走通；
- 空、加载、错误、无权限、超时状态齐全；
- `specs/` 与 `screenshots/` 已更新；
- 未决问题记录在 `docs/open-questions.md`；
- 不包含真实密钥和生产接口。

## 版本

- 原型标签：`proto-vX.Y.Z`；
- 每个版本更新 `CHANGELOG.md`；
- 确认后冻结，不随意改动。
