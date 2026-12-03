# 框架版本发布

## 触发

准备发布 AI Platform 新版本时使用。

## 步骤

1. 确认本次变更范围；
2. 判断版本级别：
   - 不兼容契约变化 → `MAJOR`
   - 新能力 → `MINOR`
   - 修复 → `PATCH`
3. 修改 `VERSION`；
4. 更新 `CHANGELOG.md`；
5. 有破坏性变更时更新 `BREAKING-CHANGES.md`；
6. 运行验证：

   ```bash
   python scripts/verify-ai-docs.py
   ```

   以及后端/前端测试；
7. 提交；
8. 打与 `VERSION` 一致的标签：

   ```bash
   git tag -a vX.Y.Z -m "release vX.Y.Z"
   ```

9. 推送标签（有远程仓库且用户确认时）。

## 禁止

- 重打或删除已发布标签；
- 跳过破坏性变更记录；
- 未验证直接发布。
