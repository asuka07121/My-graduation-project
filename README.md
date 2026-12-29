# 408 智能学习问答系统

毕业设计：基于 Spring Boot 与检索增强生成技术的智能学习问答系统的设计与实现。

## 当前进度

**先读[需求、验收标准与项目约定](docs/requirements.md)**，再查看[开发记录](docs/progress.md)和[切分实验方案](docs/design.md)。

后端已包含 PDF 处理、向量化、语义检索、普通问答和引用式 RAG 接口。当前代码范围与实际验收结果分别记录在需求文档第 5 节。早期开发记录中的选型和阶段描述仅供回顾。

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
