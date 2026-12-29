# 拾页 · 智能学习问答前端

桌面端把回答和引用原文并排显示，手机端点引用编号即可展开原文。页面使用 Vue 3、Pinia、Vue Router、Element Plus 和 Vite。

## 本机启动

双击本目录的 `start.cmd`。它会在浏览器里打开 [拾页](http://127.0.0.1:5173/)，首次缺少依赖时按锁文件安装。保留启动窗口，关闭时可以按 Ctrl+C。只想查看效果时，打开[免登录示例](http://127.0.0.1:5173/#/example)即可。示例为固定的教学内容，不会上传资料或生成历史记录。

也可以在 PowerShell 中手动启动已有环境。

```powershell
Set-Location D:\chatgpt\learning-qa\frontend
npm.cmd run dev
```

- 使用原账号需要本机 MySQL 服务和 IDEA 中的 `LearningQaApplication`。访问 [健康检查](http://127.0.0.1:5173/api/health) 可检查前端能否连到后端。后端重启或登录过期时请重新登录。
- 建库和检索需运行本机 Ollama。双击 `D:\develop\Ollama\Start-Ollama.cmd`，使用已安装的 BGE-M3。
- 普通问答将问题发送至 DeepSeek。资料问答还会发送相关原文片段，可能产生 API 费用。只在后端配置密钥。语义检索可以单独使用。
- Vite 仅监听本机。开发端口为 5173，预览端口为 4173，`/api` 默认转发到 `http://127.0.0.1:8080`。可在启动前通过 `LEARNING_QA_BACKEND` 指定其他可信后端。

## 从资料到回答

1. 进入知识库，在四门课程中选一门，上传不超过 20 MB 的文字型 PDF。上传后由前端依次请求切分和建立向量索引。建库期间保留页面。若失败，按页面提示重试。
2. 点击「检索」查看按相似度排列的片段。点击「提问」对选中资料发起单次问答。Enter 发送，Shift+Enter 换行。普通问答不读取资料。
3. 点击回答中的编号核对页码、片段编号和原文。浅黄色标出与回答连续相同的文字。相似度衡量问题与片段的接近程度。按 Esc 关闭原文。
4. 在历史记录里查看提问时保存的引用。重新建库不会改写这些快照。历史删除前会再次确认。

后端资料列表没有提供可持久化的完整建库状态，因此页面只展示本次操作中收到的进度。刷新后可以通过检索确认。当前接口支持单份资料检索和问答，不提供资料删除或跨资料对话。

## 断点位置

- `src/store.js` 的 `send()` 按模式选择接口，`src/api.js` 处理登录令牌及 401。
- `src/Library.vue` 的 `upload()` 和 `build()` 负责上传、切分和生成向量。
- `src/format.js` 的 `renderAnswer()` 将有效引用编号转成按钮，`src/Reading.vue` 的 `show()` 按 `number` 查找原文。即使只引用了 [2]，列表中只有一个元素也能正确打开。
- `src/Detail.vue` 读取历史详情。历史引用以当时返回的快照为准。

## 验证

在本目录运行 `npm.cmd test` 检查 Markdown 渲染与引用映射，运行 `npm.cmd run build` 编译发布文件。

浏览器测试使用本机 Edge 或 Chrome，支持通过 `BROWSER_PATH` 指定浏览器。需要 JDK 17 和后端 Maven 测试生成的类与依赖清单。若缺少清单，在 `backend` 先运行 `mvn test`。测试用的 `output/pdf/os-study-notes.pdf` 可在项目根目录用 `python tools/create_sample_pdf.py` 生成，需要 reportlab、pypdf 和 Windows 宋体。

1. 在前端目录执行 `npm.cmd run test:fixture`，看到 `Started BrowserCheck` 后保持运行。该服务只监听本机 18081，使用项目的后端类、独立 H2 内存库和模拟模型。测试上传文件位于 `output/fixture-prepare/storage`。
2. 另开一个 PowerShell，在前端目录执行以下命令。仅在确认 18081 是上述测试服务时启用。脚本会在该服务注册两个随机测试账号、上传样例、提问和删除一条测试记录。

```powershell
npm.cmd run build
$env:UI_TEST_ISOLATED = '1'
npm.cmd run test:ui
Remove-Item Env:UI_TEST_ISOLATED
```

3. 在第一个窗口按 Ctrl+C 停止隔离后端。内存数据随进程结束清空。测试结果只验证交互、数据传递和隔离逻辑，真实模型的检索顺序和回答质量需另行评估。
