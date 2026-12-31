# 拾页安装、升级与回退

本机 D:\chatgpt\learning-qa 已完成升级，日常使用直接按[交接说明](handoff.md)启动。本页的建库和首次管理员命令供其他环境使用。在项目根目录执行。MySQL 8 需支持 CHECK 约束，实测为 8.0.17。后端使用 JDK 17，前端使用 Node.js 和 npm。

## 空库安装

先创建空库。通过 mysql 客户端从项目根目录执行，脚本内部的 SOURCE 路径相对该目录。不要对现有库运行。

```powershell
mysql.exe -uroot -p -e "CREATE DATABASE learning_qa CHARACTER SET utf8mb4"
mysql.exe -uroot -p --default-character-set=utf8mb4 learning_qa -e "source backend/src/main/resources/db/init-mysql.sql"
```

依次创建文档、片段、向量、账号、历史、学习相关表和科目外键。完成后应有 12 张表和 4 个初始科目。跳过旧库升级。

## 从十表版本升级到多轮问答

如果当前已有 study_course、study_entry 等五张 study_ 表，学习文档还没有 shared 列，且没有 qa_event 和 qa_topic，先按下文备份和恢复验证，再只执行以下脚本。若存在部分新表或字段，先核对迁移进度，避免重复运行。升级期间停止前后端写入，旧版程序不再写入新库。

```powershell
mysql.exe -uroot -p --default-character-set=utf8mb4 learning_qa -e "source backend/src/main/resources/db/dialogue.sql"
mysql.exe -uroot -p learning_qa -e "SELECT COUNT(*),COUNT(DISTINCT thread_key) FROM qa_history; SELECT COUNT(*) FROM qa_event; SELECT COUNT(*),SUM(shared) FROM learning_document"
```

升级时每条历史初始化为单轮对话，问答数、不同对话数和事件数应该相等。旧资料 shared 为 0。请重启服务并刷新页面后重新登录。

## 从旧的五表版本升级

1. 停止写入，保存旧后端、前端、运行配置和 data/documents 文件副本。确认数据库名、连接和剩余磁盘空间。导出文件会含私人内容和密码散列，限制本机访问并排除在版本控制之外。
2. 新建独立备份目录。先在临时空库恢复验证。比较原版五张表的记录数、CHECKSUM TABLE 和资料文件。下例目录和校验库名需未被占用。每条命令成功后再执行下一条。

```powershell
New-Item -ItemType Directory -Path output/upgrade-backup -ErrorAction Stop
Copy-Item -LiteralPath data/documents -Destination output/upgrade-backup/documents -Recurse
mysqldump.exe -uroot -p --single-transaction --set-gtid-purged=OFF --default-character-set=utf8mb4 --result-file=output/upgrade-backup/before.sql learning_qa
mysql.exe -uroot -p -e "CREATE DATABASE shiye_check CHARACTER SET utf8mb4"
mysql.exe -uroot -p --default-character-set=utf8mb4 shiye_check -e "source output/upgrade-backup/before.sql"
mysql.exe -uroot -p learning_qa -e "SHOW TABLES; SHOW COLUMNS FROM app_user; SHOW CREATE TABLE learning_document"
```

3. 预期已有 app_user、learning_document、document_chunk、document_embedding、qa_history。若缺少 recovery_hash，先执行 db/upgrade-account-recovery.sql。若已存在 role_code 或 study_ 开头的表，先核对迁移状态。以下脚本每个库只跑一次。先在校验库试运行，验证通过后再对正式库执行。MySQL DDL 会隐式提交，部分失败时不要从头重跑。

```powershell
mysql.exe -uroot -p --default-character-set=utf8mb4 learning_qa -e "source backend/src/main/resources/db/study.sql"
mysql.exe -uroot -p --default-character-set=utf8mb4 learning_qa -e "source backend/src/main/resources/db/upgrade-course-mysql.sql"
mysql.exe -uroot -p learning_qa -e "SHOW TABLES; SELECT role_code,enabled,COUNT(*) FROM app_user GROUP BY role_code,enabled; SELECT COUNT(*) FROM learning_document d LEFT JOIN study_course c ON d.course_code=c.code WHERE c.id IS NULL"
```

最后一次查询应返回 0。完成这一步后，继续按上面的十表版本步骤执行 dialogue.sql。既有账号默认为启用的学生。旧库把四科写死在 chk_document_course 中，新版以科目外键约束。恢复时必须使用与代码版本匹配的库。

## 首位管理员与启动

本机已初始化首位管理员。其他环境在后端进程中设置 DB_PASSWORD 和 DEEPSEEK_API_KEY，避免将密钥写入源码。可通过 SPRING_DATASOURCE_URL 和 APP_STORAGE_DIRECTORY 指定独立数据库与资料目录。使用 PowerShell 7 时可交互输入。以下命令在完成建库、配置好上述变量并打包后使用。

```powershell
Set-Location backend
mvn "-Dmaven.repo.local=D:/chatgpt/.maven-repository" verify
$env:STUDY_ADMIN_NAME = Read-Host '新管理员用户名'
$env:STUDY_ADMIN_PASSWORD = Read-Host '新密码（8 到 128 个字符）' -MaskInput
try {
  java -jar target/learning-qa-0.0.1-SNAPSHOT.jar --study.bootstrap=true --spring.main.web-application-type=none
} finally {
  Remove-Item Env:STUDY_ADMIN_PASSWORD,Env:STUDY_ADMIN_NAME -ErrorAction SilentlyContinue
}
java -jar target/learning-qa-0.0.1-SNAPSHOT.jar
```

初始化仅在尚无管理员时创建新账号，不会给重名学生提权。管理员登录后在「我的账号」生成恢复码，后续在「用户管理」指定其他管理员。重启时不带初始化参数。启动 Ollama 和前端后，打开[拾页](http://127.0.0.1:5173/)，重新登录并走查[演示手册](demo.md)。

## 回退演练

停止应用，另存当前库和文件。把升级前的 SQL 恢复到**另一个新库**，例如 shiye_rollback。让旧程序通过 SPRING_DATASOURCE_URL 指向该库，APP_STORAGE_DIRECTORY 指向匹配的旧文件副本。在独立端口验证旧账号、资料预览、问答和引用。核对无误后再决定是否切换。保留新版库和文件，备份之后新增的记录无法自动带回旧版。不要直接覆盖现库。

多轮问答升级前的十表备份在 output/full-v2/before.sql，旧版运行包在 output/full-v2/before.jar。

此前五表版本使用的原库导出为 output/full-v1/original.sql，旧包为 output/full-v1/before.jar。升级只修改表结构并初始化科目和新管理员，未对原资料文件执行重建或删除。原库导出已做独立恢复比对，未执行正式服务回退。
