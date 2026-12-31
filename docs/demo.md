# 拾页演示手册 · 从注册断点到错题重练

## 新版走查 · 先用公共库演示

只使用授权样例。在两个浏览器窗口分别以管理员和专用学生登录。先走一轮页面，随后可按下方第 1 节切到 5174 的 IDEA 调试环境。每次只启用当前步骤的断点，不投屏凭据。

| 步骤 | 页面操作 | IDEA 断点与观察 |
| --- | --- | --- |
| 1 | 登录页切换「管理员登录」，用当前管理员密码登录 | AuthController 第 74 行。F8 后只看 result.user().role()，后端从数据库判断实际角色 |
| 2 | 打开「公共知识库」，上传 output/pdf/os-study-notes.pdf，选操作系统。等待 3 个片段就绪 | LearningDocumentService 第 82 行的 shared 为 true。个人资料为 false |
| 3 | 学生窗口从「公共知识库」进入该文档，问“产生死锁的四个必要条件是什么？”，点击「有帮助」 | RagController 第 33、34 行。第一问的 previousId 为空，检索问题就是用户原话 |
| 4 | 继续问“那怎么预防它？”，检查「本轮检索」和引文，切回第 1 轮 | HistoryService 第 54、75 行。先核对上一轮属于谁，再看指代如何被补全。每次追问都以最新一轮为上下文 |
| 5 | 刷新后进「历史记录」，选该对话并继续追问“银行家算法如何判断安全状态？” | 原样例缺少依据，正常拒答没有引用。可选「没帮助」和「资料缺少相关知识」。TopicService 第 70 行只在已有候选向量时比较相似度 |
| 6 | 管理员重新打开数据看板，检查提问量、评价参与率、满意度、热门主题和待解决数 | OperationsController 第 40、85 行。两次评价中一次有帮助，若全站只有这两次评价，满意度为 50% |
| 7 | 在「待补充知识」开始处理银行家算法问题，进公共库上传 output/pdf/银行家算法补充.pdf，同样选择操作系统 | 返回待补充知识，选择新文件，点击「重新检索验证」。OperationsController 第 144、147 行。查看回答和页码，确认有依据后标记解决 |
| 8 | 回到学生窗口重新打开历史中的原问题，点击「用新资料重新提问」并发送 | 旧对话仍然显示当时的拒答，新对话引用补充资料。最后切换普通问答，先让它记住关键词“页表”，再追问“刚才的关键词是什么？” |

用 Navicat 选中 learning_qa。以下只读查询分别核对资料可见范围、每轮引用数量与评价、补库进度。第二条的 demo_408 需要换成当前测试账号。若新资料提取失败或检索仍没有依据，不要标为已解决。

```sql
SELECT shared,course_code,status,COUNT(*) FROM learning_document GROUP BY shared,course_code,status;
SELECT h.id,h.previous_id,h.mode,JSON_LENGTH(h.citations) AS refs,
       e.public_source,e.insufficient,e.rating,e.topic_id
FROM qa_history h JOIN qa_event e ON e.history_id=h.id
WHERE h.user_id=(SELECT id FROM app_user WHERE username='demo_408')
ORDER BY h.id DESC LIMIT 12;
SELECT t.id,t.course_code,t.state,t.solution_document,COUNT(e.history_id) AS occurrences
FROM qa_topic t JOIN qa_event e ON e.topic_id=t.id AND e.insufficient=1
GROUP BY t.id,t.course_code,t.state,t.solution_document;
```

## 原有流程 · 注册断点与个人知识库

**第一步只打一个断点。** IDEA 按 Ctrl+N，输入 AuthController，按 Enter。按 Ctrl+G 跳到第 34 行，在 `var registration = accounts.register(...)` 左侧单击，出现实心红点。若行号随代码变化，以语句为准。无需展开包。

## 1. 让浏览器请求进到 IDEA

[本机拾页](http://127.0.0.1:5173/) 可以直接演示。看断点时，必须让前端请求进入 IDEA 调试的进程。当前若有独立 JAR 占用 8080，可以保留它，另开调试环境。

1. 在 IDEA 的 LearningQaApplication 运行配置中临时设置 SERVER_PORT=8081，保留原有数据库和模型环境变量。点绿色小虫 Debug。看到 Tomcat started on port 8081 后再继续。
2. 在前端目录另开一个 PowerShell，运行下方命令并打开 [调试页面](http://127.0.0.1:5174/)。该页连接 8081。演示结束关闭这个前端和 IDEA 调试进程，撤销临时端口。两个后端各自签发令牌，使用独立浏览器窗口，只操作自己的演示账号。

```powershell
Set-Location D:\chatgpt\learning-qa\frontend
$env:LEARNING_QA_BACKEND = 'http://127.0.0.1:8081'
npm.cmd run dev -- --port 5174
```

3. 点注册，选择新的演示用户名。点「注册」后浏览器暂时等待，IDEA 在第 34 行停下。先在 Navicat 选中 learning_qa，执行下方查询。用户名换成本次演示值。这时应还没有记录。

```sql
SET @demo_name = 'demo_408';
SELECT id, username, role_code, enabled, auth_version
FROM app_user WHERE username = @demo_name;
```

4. F7 进入 AccountService.register，关注用户名如何规范化。第 54 行调用 jdbc.update 才真正写入账号。F8 执行，F9 继续，浏览器提示保存恢复码。重跑查询，看到 STUDENT、1、0。公开注册没有角色参数。请勿投屏密码、哈希、恢复码或完整令牌。断点停留太久可能导致浏览器超时，先查询是否已保存，避免重复注册。

## 2. 从登录走到原文引用

一次只启用当前步骤需要的断点。用 Ctrl+N 搜类，Ctrl+G 跳行，F8 看执行前后的变量，F9 放行。

| 页面操作 | IDEA 位置 | 观察点 |
| --- | --- | --- |
| 登录 | AccountService 第 67、80 行 | 先查询账号，再把用户 ID、角色和权限版本放进登录凭据。只看 role 和 version |
| 知识库上传操作系统样例 | Library.vue 的 upload 与 build，后端 LearningDocumentService | 文件、片段和向量分阶段写入。可用 output/pdf/os-study-notes.pdf，预期 3 个片段 |
| 语义检索，输入“死锁的四个必要条件是什么？” | DocumentSearchService.search | 先看相似度排名和原文，指出题干也可能与问题很相似 |
| 资料问答，提出同一个问题 | RagService 第 47、65 行 | 看 hits 和编号片段，再比对回答。点击真实引用编号核对页码、原文。引用编号可以不连续 |
| 问“进程互相等待资源可能是什么现象？”再问“TCP 三次握手是怎样的？” | RagService 和 Reading.vue | 对比有依据的推断和证据不足。切普通问答再问一次，比较是否携带原文 |
| 收藏回答、收藏原文、保存为笔记 | NotebookController 第 69 行 | 查看 kind 和 folderId，编辑笔记后核对随记录保存的引用。可在收藏页新建收藏夹并移动条目 |

下列查询在 Navicat 同一查询窗口执行，换窗口要重新设置 @uid。先在「我的账号」核对自己的数字 ID。

```sql
SET @uid = (SELECT id FROM app_user WHERE username = 'demo_408');
SELECT d.id,d.course_code,d.status,COUNT(DISTINCT c.id) AS chunks,
       COUNT(e.chunk_id) AS embeddings
FROM learning_document d LEFT JOIN document_chunk c ON c.document_id=d.id
LEFT JOIN document_embedding e ON e.chunk_id=c.id
WHERE d.user_id=@uid GROUP BY d.id,d.course_code,d.status;
SELECT id,mode,JSON_LENGTH(citations) AS citation_count
FROM qa_history WHERE user_id=@uid ORDER BY id DESC;
SELECT id,kind,folder_id,CHAR_LENGTH(snapshot) AS saved_chars
FROM study_entry WHERE user_id=@uid ORDER BY id DESC;
```

## 3. 练习、错题和统计

1. 选择「智能练习」，勾选三种题型，基础难度、5 题，第一次留空知识点。只使用可发给 DeepSeek 的样例。第二次可以填“死锁的必要条件”观察语义检索。调用模型可能产生费用。
2. QuestionGenerator 第 57 行选片段，第 155 行匹配引文，第 85 行把通过校验的候选题送去复核。按执行顺序看 sources、literal 和 approved。原文不足时会减题，零题会提示换材料。交卷前浏览器没有标准答案。
3. 故意漏选一道多选题并提交。PracticeController 第 113 行锁定本人的练习记录，第 119 行逐题比较选项集合。漏选、多选、空答均不得分。F9 放行后再刷新 Navicat，事务提交之前其他连接可能还看不到更新。
4. 错题本中核对解析、页码和原文。点击重新练习，答对后手动标记掌握。StatisticsController 第 36 行按 retry 分组。首次 5 题答对 4 题为 80%，重练 1 题答对为 100%。页面按实际提交量计算，两组互不覆盖。

```sql
SELECT retry, requested, total, correct_count, submitted_at
FROM study_attempt WHERE user_id=@uid ORDER BY created_at DESC;
SELECT retry, SUM(correct_count) AS correct, SUM(total) AS answered,
       ROUND(100*SUM(correct_count)/NULLIF(SUM(total),0),1) AS accuracy
FROM study_attempt WHERE user_id=@uid AND submitted_at IS NOT NULL GROUP BY retry;
SELECT course_code,mastered,COUNT(*) AS amount
FROM study_mistake WHERE user_id=@uid GROUP BY course_code,mastered;
```

5. 只删除本次新建的样例资料。打开历史，确认引用原文仍在。再删除那条问答，刷新后核对收藏、笔记、练习结果和错题。资料数和提问次数会减少，已保存的练习分数不变。

## 4. 管理员演示

用另一浏览器配置登录管理员。看全站数据，搜索演示学生，打开个人概况，确认只有汇总值。用新建的测试科目演示改名、停用、重新启用。停用后旧资料仍能检索和练习，新增资料不可选该科目。有关联记录时只能停用。

只对专用测试账号演示停用、启用和角色切换。AdminController 第 92 行更新角色或状态并增加 auth_version。AccessVersion 第 14 行在后续请求校验版本。切回学生窗口刷新会要求重新登录。恢复学生角色和启用状态后再登录。最后退出两个账号。

答辩时可用一句话说明数据设计的取舍。向量检索负责找相关段落，引用让学生核对原文，练习与错题保存当时的证据，管理员只看汇总数字。
