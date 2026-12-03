# AI Platform 任务工作流

## 触发

在 AI Platform 框架仓或接入它的业务仓执行开发任务时使用。

## 步骤

1. 读 `AGENTS.md`；
2. 读 `docs/ai/workspace-state.md`；
3. 运行：

   ```bash
   python scripts/build-ai-context.py --task <task>
   ```

4. 按任务类型读角色文档；
5. 判断是否跨仓：
   - 框架仓：只改通用能力；
   - 业务仓：只改业务实现；
   - 跨仓：逐仓说明、逐仓验证、逐仓提交；
6. 契约变化同步文档、类型、迁移和 CHANGELOG；
7. 跑验证命令；
8. 评审；
9. 用户明确要求时才提交。

## 边界

- 框架不写业务规则；
- 业务仓不复制框架源码；
- 不在未确认时执行发布、推送、部署。

## 验证

- 编译/测试/类型检查通过；
- 文档校验通过：

  ```bash
  python scripts/verify-ai-docs.py
  ```
