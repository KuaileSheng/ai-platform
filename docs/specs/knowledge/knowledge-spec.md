# 知识库规格

## 1. 文档信息

| 项 | 内容 |
|---|---|
| 版本 | v0.1 |
| 状态 | 草稿 |
| 关联 PRD | `docs/specs/prd/20261203-ai-learn-vertical-slice.md` |
| 关联原型 | `ai-learn-prototype/specs/pages.md` |

## 2. 范围

- 文档上传、解析、切段；
- 文档列表、删除、切片查看；
- 关键词检索与引用回查；
- 默认知识库。

不包含：多知识库、文档版本、异步解析、OCR、向量检索。

## 3. 接口

```text
POST   /api/knowledge/upload
GET    /api/knowledge/documents
DELETE /api/knowledge/documents/{id}
GET    /api/knowledge/documents/{id}/chunks
POST   /api/knowledge/search
```

上传：

```text
multipart/form-data
file: 文件
title: 可选标题
```

检索：

```json
{ "query": "新增订单" }
```

## 4. 字段

| 字段 | 类型 | 规则 |
|---|---|---|
| title | string | 为空用文件名；≤255 |
| fileName | string | txt/md/pdf |
| chunkNo | int | 文档内递增 |
| sectionPath | string | 标题路径 |
| content | text | 切片正文 |
| searchText | text | 标题 + 路径 + 正文 |
| searchTokens | text | 中文重叠二元词 |

## 5. 解析规则

- 支持 txt / md / pdf；
- 文件 ≤10MB；
- 正文 ≤50 万字符；
- 切片 ≤2000；
- 优先按 Markdown 标题和“第X章/节”切分；
- 单段 600–1000 字，尽量在换行/句末断开；
- PDF 只支持文字版，扫描件报错。

## 6. 检索规则

```text
tsquery：查询词元 OR 展开
ILIKE：原始查询兜底
排序：ts_rank_cd + id
上限：8 条
```

引用编号：`K{chunkId}`。

## 7. 状态

- `READY`：可检索；
- `PARSING`：原型状态，生产可扩展；
- `FAILED`：解析失败。

当前实现同步解析，上传成功后即为可检索。

## 8. 错误

| 场景 | 提示 |
|---|---|
| 类型不支持 | 仅支持 txt、md、pdf |
| 文件为空/过大 | 文件为空或超过 10MB |
| 编码错误 | 文件不是 UTF-8 编码 |
| PDF 无文字 | 未提取到文字，扫描件暂不支持 |
| 切片过多 | 片段超过 2000 条 |

## 9. 验收映射

| PRD 验收 | 规格实现点 |
|---|---|
| 上传后可检索 | `ai_knowledge_chunk` 入库 + `search` |
| 引用可回查 | `findByIds` |
| 切片可见 | `documents/{id}/chunks` |
