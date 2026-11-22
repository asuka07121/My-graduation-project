# 408 智能学习问答系统

毕业设计：基于 Spring Boot 与检索增强生成技术的智能学习问答系统的设计与实现。

## 当前进度

第一课：Spring Boot 后端骨架、服务状态和 408 科目目录。Vue、数据库、登录和 RAG 尚未实现。

环境：Java 17、Maven 3.6.3 或更高。当前后端使用 Spring Boot 3.5.16。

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
