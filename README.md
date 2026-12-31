# 408 智能学习问答系统

毕业设计：基于 Spring Boot 与检索增强生成技术的智能学习问答系统的设计与实现。

## 毕业设计版

登录页区分学生与管理员。管理员可维护公共知识库、查看问答趋势、热门问题和满意度，针对缺少依据的问题补充文档并核验引用。学生可以在普通问答和资料问答中连续追问并逐轮评价。详见[新版演示步骤](docs/demo.md)。从十表版本升级需先执行一次 [dialogue.sql](backend/src/main/resources/db/dialogue.sql)。

学生可以从资料问答进入收藏、笔记、智能练习、错题重练和学习统计。管理员登录后进入单独的管理界面，维护账号、角色、科目并查看汇总数据。

**[安装、旧库升级与回退](docs/deployment.md)** · **[IDEA 断点和 Navicat 演示手册](docs/demo.md)**。本机 learning_qa 已升级。换机器或使用其他数据库时，请先按安装文档确认表结构，旧库升级脚本只执行一次。

## 当前进度

[项目交接与下一步](docs/handoff.md)汇总本地版本、启动顺序、已测范围和待验收项。

**先读[需求、验收标准与项目约定](docs/requirements.md)**，再查看[开发记录](docs/progress.md)和[切分实验方案](docs/design.md)。

[拾页前端的启动与操作说明](frontend/README.md)包含登录、知识库、问答和历史记录的使用方法。后端支持个人 PDF 上传与删除、分阶段建库、语义检索、普通问答和带原文引用的资料问答。刷新后可查看建库状态，删除资料后保留历史问答的引用快照。验收范围见需求文档第 2 节，实测结果见开发记录。

环境：Java 17、Maven 3.6.3 或更高。当前后端使用 Spring Boot 3.5.16。

## 账号表升级

已有数据库先用 `SHOW COLUMNS FROM app_user LIKE 'recovery_hash'` 检查。若表已存在且缺少该列，启动新版后端前在 learning_qa 库执行一次 [upgrade-account-recovery.sql](backend/src/main/resources/db/upgrade-account-recovery.sql)。新建账号表的 [accounts.sql](backend/src/main/resources/db/accounts.sql) 已含该列，无需额外升级。已有账号登录后可以在「我的账号」验证当前密码并生成恢复码。

## 启动后端

在 PowerShell 中运行：

```powershell
cd D:\chatgpt\learning-qa\backend
mvn "-Dmaven.repo.local=D:/chatgpt/.maven-repository" spring-boot:run
```

或在 IDEA 中打开 `backend/pom.xml`，使用 JDK 17，运行 `LearningQaApplication`。
命令行将依赖缓存在工作区 `.maven-repository`，IDEA 默认可能使用自己的 Maven 仓库，第一次导入需下载依赖。

浏览器访问：

- http://localhost:8080/api/health
- http://localhost:8080/api/courses

服务默认仅监听本机；端口占用时，先在当前终端执行 `$env:SERVER_PORT = '8081'` 再启动，访问相应端口。Ctrl+C 停止。

## 测试与打包

```powershell
cd D:\chatgpt\learning-qa\backend
mvn "-Dmaven.repo.local=D:/chatgpt/.maven-repository" verify
java -jar target/learning-qa-0.0.1-SNAPSHOT.jar
```

## 阅读顺序

先读 `docs/lesson-01.md`，再看启动类、配置、Controller 和集成测试。
设计与后续范围见 `docs/design.md`。
