# 版本管理

## 版本号

采用语义化版本：`MAJOR.MINOR.PATCH`。

- `MAJOR`：不兼容的框架契约变更；
- `MINOR`：向后兼容的新能力；
- `PATCH`：向后兼容的修复。

## 每个版本的固定动作

1. 修改 `VERSION`；
2. 在 `CHANGELOG.md` 写入本版本内容；
3. 提交代码；
4. 打与 `VERSION` 一致的 Git 标签；
5. 推送标签（未来有远程仓库时）。

## 提交信息

使用 `type(scope): subject` 格式：

```text
feat(ai-core): 增加模型路由降级
fix(ai-web): 修复 SSE 断线重连
docs(adr): 记录框架仓与业务仓边界
chore(release): v0.1.0
```

## 标签规则

- 标签格式：`vX.Y.Z`；
- 标签只增不改，不重打、不删除；
- 每次发布标签必须对应一个 `CHANGELOG.md` 条目。

## 发布检查清单

- [ ] `VERSION` 与标签一致；
- [ ] `CHANGELOG.md` 已更新；
- [ ] 编译、测试、契约检查通过；
- [ ] 升级说明已写入 `CHANGELOG.md`；
- [ ] 业务示例仓已验证新版本可接入。
