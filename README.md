# NoteTrail RAG

### Local note search and answers with traceable sources

**Import text notes, find relevant Chinese or English passages with BM25, and review answers alongside their sources. Keep documents, citation snapshots, and question history across restarts. History shows the latest 50 questions in timestamp order, newest first, with nanosecond precision.**

Answers default to offline extracts from retrieved passages, with no model key required. Configure a compatible endpoint to generate model answers from the same retrieval evidence.

**导入文本笔记，用 BM25 检索相关中英文片段，对照来源查看回答；文档、引用快照和问答历史在重启后仍然保留。历史按实际时间倒序展示最近 50 条问答，保留纳秒精度。**

默认从检索片段生成**本地摘录回答**，无需模型密钥；配置兼容接口后，可基于同一份检索证据调用模型生成回答。

After importing a note, follow its HTTP Location header with `GET /api/documents/{id}` to read its title, chunk count and creation timestamp. A deleted or unknown ID returns 404.

导入笔记后，可使用响应 Location 中的地址 `GET /api/documents/{id}` 查询标题、分块数和创建时间。记录已删除或编号不存在时返回 404。

[Run locally / 本地运行](#运行) · [API](docs/api.md) · [Design / 设计说明](docs/design.md)

Windows 可双击根目录 `start.bat`：自动查找 Java 21+。服务就绪后自动打开浏览器；保持终端窗口打开，按 Ctrl+C 停止服务。再次双击会打开已运行的同名服务。缺少 JAR 时会提示先构建；启动失败保留错误信息。`start.bat -Check` 仅检查启动环境。

![notetrail-rag](docs/images/cartoon-infographic.png)

## 运行

源码构建需要 JDK 21+、Maven 3.8.5+：

```sh
mvn clean package
java -jar target/notetrail-rag.jar
```

打开 **http://127.0.0.1:18082**：

1. 点击“填入示例笔记”，再点击“导入并分块”。
2. 点击“仅查看检索证据”，观察原文、片段位置与 BM25 分数。
3. 点击“生成带出处的回答”，查看模式标签和对应引用。
4. 重启服务后，文档与问答历史仍然保留。

也可运行 PowerShell 的 `bin/start.ps1` 或 Linux/macOS 的 `sh bin/start.sh`。构建产生 `target/notetrail-rag-dist.zip`，解压后通过启动器运行，仅需 JDK 21。

## 核心链路

```mermaid
flowchart LR
  A[TXT / Markdown 正文] --> B[Unicode 分块]
  B --> C[H2 文档与片段]
  Q[问题] --> D[中文/英文分词与 BM25]
  C --> D
  D --> E[Top K 证据]
  E --> F[本地摘录 / 可选模型]
  F --> G[回答 + 引用快照 + 历史]
```

| 能力 | 实现 |
| --- | --- |
| 文档导入 | JSON 文本接口；页面可读取 UTF-8 TXT/Markdown |
| 文档分块 | 500 Unicode 码点，重叠 80，不切断代理对 |
| 检索 | 英文小写词、中文单字与双字；BM25，k1=1.2、b=0.75 |
| 引用 | 文档 ID、标题、片段 ID、位置、原文和分数 |
| 默认回答 | 按 [1]、[2] 摘录检索证据；无命中时说明资料不足 |
| 可选生成 | 兼容 chat/completions 的真实 HTTP 调用 |
| 历史 | 保存回答模式与当时引用快照，跨重启保留 |
| 删除 | 文档和块一起删除，不再参与检索，已有历史快照保留 |

首版面向少量学习笔记。检索时从 H2 读取片段并在进程内计算分数；没有向量数据库、重排序模型、PDF/OCR、后台导入队列、账户或组织隔离。

## API 示例

PowerShell：

```powershell
$base = 'http://127.0.0.1:18082'
$document = Get-Content examples/java-notes.json -Raw -Encoding UTF8
Invoke-RestMethod "$base/api/documents" -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($document))
$question = Get-Content examples/question.json -Raw -Encoding UTF8
Invoke-RestMethod "$base/api/questions" -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($question))
```

见 [API 文档](docs/api.md) 和 `examples/api.http`。单篇正文最多 100000 码点，问题最多 1000 字符，Top K 默认 5，范围 1–10。

## 启用真实模型

通过 shell 或 IDE 设置下列变量后重启：

| 变量 | 说明 |
| --- | --- |
| NOTETRAIL_AI_MODE | local（默认）或 openai |
| NOTETRAIL_AI_BASE_URL | 兼容服务的基础地址，通常以 /v1 结尾 |
| NOTETRAIL_AI_MODEL | 该服务支持的模型名称 |
| NOTETRAIL_AI_API_KEY | 通过环境变量提供的密钥，不写入仓库 |

请求发送到 `BASE_URL/chat/completions`，包含问题和检索证据。完整响应超时 15 秒，最大 256 KiB，不跟随重定向。配置缺失或供应商失败会明确报错，不会悄悄切换成摘录回答。没有检索命中时，不会调用模型。

回答中的 `mode` 为 `EXTRACTIVE` 或 `OPENAI_COMPATIBLE`，页面也明确显示。模型模式下，citations 是提供给模型的证据；它不等于对模型生成内容真实性的保证，重要内容仍需核对原文。

`.env.example` 不会自动加载。默认数据库 `jdbc:h2:file:./data/notetrail;DB_CLOSE_ON_EXIT=FALSE;WRITE_DELAY=0`，可用 `NOTETRAIL_DB_URL` 覆盖。默认监听 `127.0.0.1:18082`，可用 `SERVER_PORT` 调整端口。服务没有认证，保持本地使用。

## 构建与学习

默认文件数据库设置 `WRITE_DELAY=0`，关闭 H2 的提交写入延迟。自定义数据库 URL 时请保留该设置；这不等于对硬件故障或断电作保证。参见 [H2 WRITE_DELAY](https://h2database.com/html/commands.html#set_write_delay)。

```sh
mvn clean package
python scripts/collect_licenses.py --check
```

许可证检查将已记录的全部运行时依赖及其许可证、声明原始字节与构建后的 JAR 对比。Git 保留 `licenses/` 中的原始换行，不进行转换。

The license check compares every recorded runtime dependency and its original license/notice bytes with the built JAR. Git preserves `licenses/` without changing line endings.

构建后可按上文启动服务，运行 `examples/api.http` 或 PowerShell API 示例。

- [设计说明](docs/design.md)
- [学习笔记](docs/learning-notes.md)
- [后端实现说明](docs/backend-report.md)

初始实现由 AI 编程助手协助完成。学习展示可以围绕分块取舍、检索质量、引用溯源和模型异常处理展开。后续适合增加有评测集支撑的 embedding 检索与混合召回，再比较质量与成本；这些尚未实现。

代码使用 [MIT](LICENSE)，运行时依赖保留各自许可，见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## Interface / 界面体验

A local note retrieval and evidence workspace with readable source excerpts, clear operation feedback, keyboard navigation, and desktop and mobile layouts.

本地笔记检索与证据工作台，提供易读的来源片段、明确的操作反馈、键盘导航和桌面及手机布局。

## Search text variants / 字符写法

Search tokenization now normalizes equivalent Unicode representations in both the query and note text. Full-width Latin letters and digits match their ordinary forms, and canonically equivalent accents match. Displayed source text is preserved.

笔记索引与查询使用相同的 Unicode 正规化，全角拉丁字母和数字可以匹配半角写法，等价的重音字符可互相匹配。来源片段保留原文。

## Search within one note / 在单篇笔记中检索

Send a positive integer `documentId` from `GET /api/documents` to `POST /api/search`. Only that note contributes to BM25 statistics and ranking, before `topK` is applied. An unknown ID yields an empty list. Omit the field or send `null` for the entire library.

向 `POST /api/search` 传入从 `GET /api/documents` 获取的正整数 `documentId`。服务仅在该笔记的片段内计算 BM25 并排序，再截取前 `topK` 条。找不到该笔记时返回空列表。省略该字段或传 `null` 可检索全部笔记。

```json
{"query":"java","topK":3,"documentId":2}
```

## Diversify search results / 分散检索来源

Pass `maxPerDocument` (integer 1–10) to `POST /api/search` to limit chunks from any one note. The ranked list is scanned until `topK` results are collected or candidates run out. Scores stay unchanged. Omitting the field or passing `null` preserves the previous ranking.

向 `POST /api/search` 传入整数 `maxPerDocument`（1 至 10），即可限制每篇笔记返回的片段数。服务沿原始排名向后补足 `topK` 条，候选不足时返回实际条数。分数保持不变，省略或传 `null` 沿用原排序。

```json
{"query":"java","topK":3,"maxPerDocument":1}
```

For conjunctive retrieval, send `{"query":"java python","matchAll":true}` to `POST /api/search`. Each returned chunk must contain every distinct query token, including generated Chinese bigrams. The scoped corpus still determines BM25 scores. Omit the flag for any-token matching.

向 `POST /api/search` 发送 `{"query":"java python","matchAll":true}` 可以要求每个片段包含所有不同的查询词，包括中文分词器生成的相邻双字词。评分仍基于原检索范围，省略该参数时匹配任一词即可。
