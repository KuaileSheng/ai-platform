# 运行与验证手册

当前仓库处于约束与骨架阶段，代码模块建立后补充具体命令。

## 1. 仓库检查

```bash
git status
git log --oneline --decorate
cat VERSION
```

## 2. 文档校验

```bash
python scripts/verify-ai-docs.py
```

## 2.1 一键验证

```bash
bash scripts/verify.sh
```

## 3. 任务上下文

```bash
python scripts/build-ai-context.py --list-tasks
python scripts/build-ai-context.py --task framework-backend
```

## 4. 后端（模块建立后）

```bash
# 从 Monorepo 根执行
mvn -q -f backend/pom.xml -DskipTests compile
mvn -q -f backend/pom.xml test

# 或者
cd backend
mvn -q test
```

## 5. 前端（包建立后）

```bash
pnpm install
pnpm typecheck
pnpm test
```

## 6. 业务切片（ai-learn 接入后）

```bash
cd ../ai-learn
mvn -q -DskipTests package
java -jar target/ai-learn-0.0.1-SNAPSHOT.jar
```

验收链路：

1. 上传文档；
2. 提问并返回知识引用；
3. 触发业务工具；
4. SSE 流式输出正常。

## 7. 发布

见 `docs/versioning.md`。
