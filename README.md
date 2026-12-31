# 拾页 · 面向考研 408 的智能学习问答系统

**上传一份 PDF，用自己的话提问，点击答案里的编号就能核对原文。** 拾页面向复习数据结构、计算机组成原理、操作系统和计算机网络的学生，支持连续追问、笔记整理和错题重练。

**技术栈**　Java 17 · Spring Boot 3 · Spring Security · MySQL 8 · Vue 3 · Ollama / BGE-M3 · DeepSeek

**核心实现**　用 Java 实现文档切分与向量检索，用 MySQL 保存证据和会话，在 Spring Boot 后端校验大模型返回的引用编号。

[本地体验](#本地体验) · [一次问答怎样完成](#一次问答怎样完成) · [工程实现](#工程实现) · [检索实验](#检索实验) · [运行完整系统](#运行完整系统) · [测试与复现](#测试与复现)

> **学生**　操作系统中死锁的四个必要条件是什么？
>
> **拾页**　互斥、请求并保持、不可剥夺和循环等待。`[2]`
>
> **学生**　那怎么预防它？
>
> **系统处理**　结合上轮对话，把追问改写为“如何预防死锁？”，重新检索所选文档。

![拾页问答示例，左侧为死锁的四个必要条件，右侧展示操作系统学习笔记第 1 页的引用原文与高亮](docs/images/reading-example.png)

*截图来自[免登录教学示例](frontend/src/Example.vue)。`[2]` 是本次检索的候选编号，右侧的“第 1 页 · 片段 2”才是文档中的位置。追问过程见[真实环境联调记录](docs/progress.md)。*

## 本地体验

只想看交互时，安装 Node.js 和 npm 即可。在终端执行以下命令。

```shell
git clone https://github.com/asuka07121/My-graduation-project.git
cd My-graduation-project/frontend
npm ci
npm run dev
```

打开 [本机问答示例](http://127.0.0.1:5173/#/example)，点击回答中的 `[2]`，按 `Esc` 收起原文。示例使用固定教学内容，无需登录、数据库或模型密钥。上传自己的资料和实时提问需要[启动后端](#运行完整系统)。

### 三种学习方式

| 想做什么 | 选择哪个入口 | 后端怎样处理 |
| --- | --- | --- |
| 先弄懂一个概念 | 普通问答 | `POST /api/chat`，结合对话上下文调用 DeepSeek，不读取 PDF |
| 找到教材中相关的段落 | 语义检索 | `POST /api/documents/{id}/search`，在选定资料中按语义相似度返回片段和页码，不调用生成模型 |
| 根据指定教材回答并给出出处 | 资料问答 | `POST /api/documents/{id}/ask`，检索相关片段，生成回答并校验引用编号 |

三个入口分别保留当前页面会话中的草稿和结果。学生还可以收藏回答或片段、整理笔记、生成单选题／多选题／判断题、重练错题，并分别查看首次作答和重练统计。

管理员维护用户、角色、科目和公共资料，查看提问量、热门主题、满意度和待补充知识点。公共资料缺少依据时，系统可将提取到的主题纳入待补充列表。学生也能主动提交缺少的知识点。管理员补充资料并核验引用后，学生可以在历史记录中换用补充资料重新提问。见[主题提取](backend/src/main/java/com/learningqa/service/TopicService.java)和[管理接口](backend/src/main/java/com/learningqa/controller/OperationsController.java)。

## 一次问答怎样完成

拾页采用检索增强生成（RAG）。系统先在用户有权读取的文档中寻找证据，再把问题和编号片段发给生成模型。**文档向量在建库时计算，提问时只需为检索问题计算一次向量。**

```mermaid
flowchart TD
    A["上传文字型 PDF"] --> B["PDFBox 逐页提取与切分"]
    B --> C["本地 BGE-M3 生成片段向量"]
    C --> D[("MySQL 存储片段、页码与向量")]
    E["学生提问"] --> F["检查文档权限，必要时改写追问"]
    F --> G["本地 BGE-M3 生成问题向量"]
    G --> H["Java 计算余弦相似度，选出 Top K"]
    D --> H
    H --> I["DeepSeek 根据编号片段生成回答"]
    I --> J["后端校验编号，保存回答与引用快照"]
    J --> K["Vue 展示答案，点击编号核对原文"]
```

### 建库与检索

1. **保留原文位置。** [PdfTextExtractor](backend/src/main/java/com/learningqa/document/PdfTextExtractor.java) 按页提取文本，[DocumentChunker](backend/src/main/java/com/learningqa/document/DocumentChunker.java) 在页内按 Unicode 码点切分。默认每段最多 240 个码点，相邻片段重叠 40 个，减少定义被截断的情况。
2. **建立索引。** [DocumentEmbeddingService](backend/src/main/java/com/learningqa/service/DocumentEmbeddingService.java) 调用本机 Ollama，将片段转换为 BGE-M3 向量。MySQL 保存模型名、向量维度和向量数据。页面区分上传、切分、向量生成等阶段，失败后可继续建库。
3. **选出候选片段。** [DocumentSearchService](backend/src/main/java/com/learningqa/service/DocumentSearchService.java) 读取指定文档中当前模型对应的向量，在 Java 中逐条计算余弦相似度。默认取前 3 条，分数相同时按页码、片段号排序。缺少当前模型的向量或维度不匹配时提示重新建库。

这个实现适合单份课程资料，便于核对每个候选的分数和顺序。代价是每次检索都要读取并计算该文档的全部向量。若有 `n` 个片段、每个向量 `d` 维，打分需要 `O(n × d)`，完整排序需要 `O(n log n)`。扩大到跨文档检索时，可先测量数据库读取、向量解析和排序的耗时，再评估向量索引。

### 引用为什么能点回原文

以 [RagController](backend/src/main/java/com/learningqa/controller/RagController.java) 的资料问答接口为例。以下是登录后对文档 42 发起首轮提问的请求示意，实际使用时替换文档 ID。

```http
POST /api/documents/42/ask HTTP/1.1
Authorization: Bearer <access-token>
Content-Type: application/json

{"question":"操作系统中死锁的四个必要条件是什么？","topK":3}
```

- [RagService](backend/src/main/java/com/learningqa/service/RagService.java) 只把问题和编号原文用于生成答案。它从发给模型的副本中移除带有“测试问题”等标记的题干，保留原始片段和编号。
- 模型在回答中写出 `[2]`，后端用编号查回真实文档、页码和片段。同一编号出现多次只返回一份原文。若模型引用了不存在的编号，或正常回答缺少引用，接口会报错。资料不足时可返回明确的拒答与空引用列表。
- [前端格式化逻辑](frontend/src/format.js) 按 `citations[].number` 匹配编号，[阅读面板](frontend/src/Reading.vue) 展示原句和上下文。高亮表示回答与原文存在连续相同的文字。**编号校验保证来源可定位，结论是否得到原文支持仍需核对。**
- 追问时把上一轮返回的 `id` 作为 `previousId` 传回。[HistoryService](backend/src/main/java/com/learningqa/service/HistoryService.java) 校验账号、资料和最新轮次，最近 6 轮取有长度限制的问答，再往前最多取 12 轮问题摘要。系统先改写问题，再重新检索。

## 工程实现

| 实际问题 | 实现方式 | 关键代码 |
| --- | --- | --- |
| 用户改了文档 ID，能否读取别人的资料？ | Spring Security 校验 JWT 和接口角色，查询再限定为本人文档或公共文档。校验令牌时比对账号启用状态、角色和授权版本。 | [SecurityConfig](backend/src/main/java/com/learningqa/config/SecurityConfig.java) · [AccessVersion](backend/src/main/java/com/learningqa/service/AccessVersion.java) · [隔离测试](backend/src/test/java/com/learningqa/AccountTest.java) |
| 向量计算很慢，能否避免长期占用数据库行锁？ | 先在事务外调用模型，写入前再锁定文档、核对片段是否变化，最后在事务内批量替换向量。 | [DocumentEmbeddingService](backend/src/main/java/com/learningqa/service/DocumentEmbeddingService.java) |
| 两个标签页同时追问，如何避免对话串线？ | 服务端读取本人会话，保存时加锁复核上一轮 ID。若已有新回答，返回 HTTP 409，提示重新打开对话。 | [HistoryService](backend/src/main/java/com/learningqa/service/HistoryService.java) · [HistoryTest](backend/src/test/java/com/learningqa/service/HistoryTest.java) |
| 原 PDF 删除后，历史回答还能核查吗？ | 保存问答时一并存储文件名、引用文本和页码快照。删除 PDF 会清理原文件、片段和向量，历史快照独立保留。 | [DocumentDeletionService](backend/src/main/java/com/learningqa/service/DocumentDeletionService.java) · [历史页面](frontend/src/History.vue) |
| AI 出题与判分如何分工？ | 校验引文能否在资料中找到，复核时隐藏候选答案。后端按选项集合判分，多选必须全部选对。提交时锁定练习记录，重复提交返回已有结果。 | [QuestionGenerator](backend/src/main/java/com/learningqa/service/QuestionGenerator.java) · [PracticeController](backend/src/main/java/com/learningqa/controller/PracticeController.java) |
| 切换模式后，迟到的回答会覆盖当前页面吗？ | Pinia 为三种模式分别保存草稿、结果和请求状态。响应写回发起请求的模式，并检查登录会话和文档是否仍有效。 | [store.js](frontend/src/store.js) · [Ask.vue](frontend/src/Ask.vue) |

后端使用 Spring Boot 3.5、Spring Security、MyBatis-Plus 和 JdbcTemplate。前端使用 Vue 3、Vue Router、Pinia、Element Plus 和 Vite。数据表及外键见 [MySQL 初始化入口](backend/src/main/resources/db/init-mysql.sql)。

## 检索实验

**加入关键词检索一定更好吗？** 实验将 9 组切分配置分别搭配纯向量排序、BM25 与向量排名融合（RRF），共 18 组对照。下表选取其中 4 组。在同一份自编的 8 页、16 问开发样本上，固定长度切分时，融合排序比纯向量检索多命中 1 题。按标题切分时，融合排序反而少命中 1 题。

| 切分方式 | 排序方式 | 片段数 | 前 5 条命中题数 | MRR@5 |
| --- | --- | ---: | ---: | ---: |
| 固定长度 240/40 | 向量 | 16 | 15/16 | 0.8333 |
| 固定长度 240/40 | BM25 与向量排名融合 | 16 | 16/16 | 0.9375 |
| 标题分段 240/40 | 向量 | 35 | 16/16 | 1.0000 |
| 标题分段 240/40 | BM25 与向量排名融合 | 35 | 15/16 | 0.9375 |

命中要求前 5 个候选中至少有一个片段位于正确页，且完整覆盖标注证据。MRR@5 取首个命中位置的倒数再求平均，未命中记 0。它衡量证据能否排在前面。

样本量小且存在相近问题，以上结果只反映检索表现，不能推算回答正确率。**实际问答仍使用固定 240/40 切分、余弦排序和默认 Top 3。** 融合排序仅用于实验。

[实验数据](backend/src/test/resources/experiment/long.json) · [评测代码](backend/src/test/java/com/learningqa/vector/RetrievalExperimentIT.java) · [完整设计与结果](docs/design.md)

## 运行完整系统

以下命令使用 Windows PowerShell 7。先完成上方的前端安装，保持开发服务器运行，再从仓库根目录打开另一个终端。需要 JDK 17、Maven 3.6.3+、MySQL 8、Ollama。

**1. 初始化空库。** 以下命令仅适用于全新安装。已有数据库请先查看[版本检查、备份与升级步骤](docs/deployment.md)，不要重复执行初始化脚本。

```powershell
mysql.exe -uroot -p -e "CREATE DATABASE learning_qa CHARACTER SET utf8mb4"
mysql.exe -uroot -p --default-character-set=utf8mb4 learning_qa -e "source backend/src/main/resources/db/init-mysql.sql"
```

**2. 准备本地嵌入模型。** 确认 Ollama 服务已运行，默认地址为 `127.0.0.1:11434`。

```powershell
ollama pull bge-m3
ollama list
```

**3. 设置后端环境变量并启动。** 将 `DB_USERNAME` 改为有权访问此库的 MySQL 用户。使用当前终端的环境变量传入凭据，避免把密码写进仓库。

```powershell
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = Read-Host "MySQL password" -MaskInput
$env:APP_STORAGE_DIRECTORY = Join-Path $PWD "data/documents"
$env:DEEPSEEK_API_KEY = Read-Host "DeepSeek API key" -MaskInput
cd backend
mvn spring-boot:run
```

仅体验资料建库和语义检索时可跳过 `DEEPSEEK_API_KEY`。普通问答、资料问答和 AI 出题需要配置密钥，可能产生调用费用。向量化在本机完成，生成环节会按功能向 DeepSeek 发送问题、必要的对话上下文或相关原文片段。请使用允许发送的资料。

**4. 走通一次问答。** 打开[健康检查](http://127.0.0.1:8080/api/health)，再访问[本机首页](http://127.0.0.1:5173/)。注册学生账号并保存恢复码，在个人知识库选择科目，上传能选中文字的 PDF。建库完成后先用语义检索核对原文，再切换到资料问答并点击引用。

首位管理员需要[单独初始化](docs/deployment.md#首位管理员与启动)。默认服务仅监听本机，后端每次启动会重新生成 JWT 签名密钥，重启后需重新登录。扫描图片型 PDF 需先做 OCR。

## 测试与复现

| 验证内容 | 目录 | 命令或步骤 |
| --- | --- | --- |
| Markdown 渲染、引用映射、原句提取 | `frontend` | `npm test` 和 `npm run build` |
| 引用校验、向量计算与切分策略 | `backend` | `mvn "-Dtest=RagTest,VectorMathTest,ChunkStrategiesTest" test` |
| 登录、上传、问答、删除与跨账号隔离 | `frontend` | 按[浏览器回归说明](frontend/README.md#验证)启动独立 H2 测试服务和模拟模型 |
| 复现上表的检索对照实验 | `backend` | 启动 Ollama 并准备 BGE-M3 后，运行下方命令 |

```powershell
mvn "-Dtest=RetrievalExperimentIT" "-Dcorpus=src/test/resources/experiment/long.json" test
```

实验在内存中构建索引，输出写入 `output/experiments/<运行 ID>/`。可查看 `summary.csv` 和逐题前五名结果。

完整后端验证还依赖本机 MySQL 的 `learning_qa` 库和样例 PDF。在已配置数据库环境变量的终端，从仓库根目录执行以下命令。样例生成脚本使用 Windows 宋体。

```powershell
python -m pip install reportlab pypdf
python tools/create_sample_pdf.py
cd backend
mvn verify
```

验证通过后，可在 `backend` 目录运行 `java -jar target/learning-qa-0.0.1-SNAPSHOT.jar`。如果已用 Maven 启动后端，先停止旧进程，避免端口冲突。

## 项目文档

- **演示与调试**　[前端操作说明](frontend/README.md) · [IDEA 断点与 Navicat 演示](docs/demo.md) · [后端入门](docs/lesson-01.md)
- **设计与验收**　[需求与验收标准](docs/requirements.md) · [系统设计](docs/design.md) · [开发与实测记录](docs/progress.md)
- **部署与维护**　[安装、迁移与回退](docs/deployment.md) · [开发交接](docs/handoff.md) · [后端配置](backend/src/main/resources/application.yml)

本科毕业设计课题《基于 Spring Boot 与检索增强生成技术的智能学习问答系统的设计与实现》
