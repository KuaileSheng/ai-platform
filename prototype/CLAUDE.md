# ai-learn-prototype · Claude Code 入口

本文件只放工具侧约定；仓库规则以 `AGENTS.md` 为准。

## 读取顺序

1. `AGENTS.md`；
2. `CLAUDE-PROTOTYPE.md`；
3. `specs/routes.md`、`specs/pages.md`、`specs/states.md`。

## 任务开始前

```bash
cd C:\IdeaProjects\ai-platform-parent
python scripts/build-ai-context.py --task prototype
```

## 规则

- 只改原型，不触生产仓；
- 只使用本地 mock，不发真实请求；
- 不保存 API Key、Token、数据库密码；
- 页面必须补齐空/加载/错误/无权限状态；
- 更新页面时同步 `specs/`；
- 不执行 git 提交、推送、发布，除非用户明确要求。

## 当前页面

- `/chat`：对话、流式输出、引用、工具调用
- `/knowledge`：知识库文档与检索
- `/tools`：业务工具演示
